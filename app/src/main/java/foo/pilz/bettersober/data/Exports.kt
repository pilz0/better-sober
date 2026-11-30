package foo.pilz.bettersober.data

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import foo.pilz.bettersober.data.room.Snapshot
import foo.pilz.bettersober.domain.DAY
import foo.pilz.bettersober.domain.SavingsCalculator
import java.io.OutputStream
import java.time.Instant
import java.util.Locale

object Exports {
  private fun rows(data: Snapshot) = sequence {
    yield(listOf("Tracker", "Record", "Date or time", "Details"))
    for (t in data.trackers) {
      yield(listOf(t.name, "Current streak", Instant.ofEpochSecond(t.since).toString(), t.category))
      data.streaks
          .filter { it.tracker == t.id }
          .forEach {
            yield(
                listOf(
                    t.name,
                    "Closed streak",
                    Instant.ofEpochSecond(it.start).toString(),
                    Instant.ofEpochSecond(it.end).toString(),
                )
            )
          }
      data.pledges
          .filter { it.tracker == t.id }
          .forEach { yield(listOf(t.name, "Pledge", it.date, "")) }
      data.reviews
          .filter { it.tracker == t.id }
          .forEach {
            yield(
                listOf(
                    t.name,
                    "Review",
                    it.date,
                    listOf(it.difficulty, it.mood, it.triggers, it.activities, it.notes)
                        .joinToString(" / "),
                )
            )
          }
      data.urges
          .filter { it.tracker == t.id }
          .forEach {
            yield(
                listOf(
                    t.name,
                    "Urge",
                    Instant.ofEpochSecond(it.at).toString(),
                    listOf(
                            it.intensity,
                            it.minutes,
                            it.triggers,
                            it.emotion,
                            it.tactic,
                            if (it.resisted) "Resisted" else "Slipped",
                        )
                        .joinToString(" / "),
                )
            )
          }
    }
  }

  fun csv(data: Snapshot, output: OutputStream) {
    output.bufferedWriter(Charsets.UTF_8).use { writer ->
      for (row in rows(data)) {
        writer.write(
            row.joinToString(",") {
              val cell =
                  if (it.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$it" else it
              "\"" + cell.replace("\"", "\"\"") + "\""
            }
        )
        writer.write("\r\n")
      }
    }
  }

  fun pdf(data: Snapshot, output: OutputStream) {
    val now = Instant.now().epochSecond
    val lines =
        buildList {
              add("Better Sober   /   Progress report")
              add(Instant.ofEpochSecond(now).toString())
              for (t in data.trackers) {
                val age = (now - t.since).coerceAtLeast(0)
                add(t.name)
                add(
                    String.format(
                        Locale.getDefault(),
                        "%d days   |   %.2f saved   |   %d check-ins",
                        age / DAY,
                        SavingsCalculator.amount(t.money, age),
                        data.reviews.count { it.tracker == t.id },
                    )
                )
              }
            }
            .flatMap { it.replace('\n', ' ').chunked(64) }
    val doc = PdfDocument()
    try {
      val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13f }
      lines.chunked(34).forEachIndexed { index, pageLines ->
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
        pageLines.forEachIndexed { i, line -> page.canvas.drawText(line, 40f, 52f + i * 21, paint) }
        doc.finishPage(page)
      }
      doc.writeTo(output)
    } finally {
      doc.close()
    }
  }
}
