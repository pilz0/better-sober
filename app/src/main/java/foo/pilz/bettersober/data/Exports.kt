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
    val streaksByTracker = data.streaks.groupBy { it.tracker }
    val pledgesByTracker = data.pledges.groupBy { it.tracker }
    val reviewsByTracker = data.reviews.groupBy { it.tracker }
    val urgesByTracker = data.urges.groupBy { it.tracker }
    yield(listOf("Tracker", "Record", "Date or time", "Details"))
    for (t in data.trackers) {
      yield(listOf(t.name, "Current streak", Instant.ofEpochSecond(t.since).toString(), t.category))
      streaksByTracker[t.id].orEmpty().forEach {
        yield(
            listOf(
                t.name,
                "Closed streak",
                Instant.ofEpochSecond(it.start).toString(),
                Instant.ofEpochSecond(it.end).toString(),
            )
        )
      }
      pledgesByTracker[t.id].orEmpty().forEach {
        yield(listOf(t.name, "Pledge", it.date, ""))
      }
      reviewsByTracker[t.id].orEmpty().forEach {
        yield(
            listOf(
                t.name,
                "Review",
                it.date,
                "${it.difficulty} / ${it.mood} / ${it.triggers} / ${it.activities} / ${it.notes}",
            )
        )
      }
      urgesByTracker[t.id].orEmpty().forEach {
        yield(
            listOf(
                t.name,
                "Urge",
                Instant.ofEpochSecond(it.at).toString(),
                "${it.intensity} / ${it.minutes} / ${it.triggers} / ${it.emotion} / ${it.tactic} / " +
                    if (it.resisted) "Resisted" else "Slipped",
            )
        )
      }
    }
  }

  private fun normalizeCsvInput(raw: String): String =
      raw.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ')

  private fun needsFormulaPrefix(normalized: String): Boolean {
    if (normalized.startsWith('\t')) return true
    for (ch in normalized) {
      if (ch > ' ') {
        return ch == '=' || ch == '+' || ch == '-' || ch == '@' || ch == '|'
      }
    }
    return false
  }

  private fun writeCsvCell(writer: Appendable, raw: String) {
    val normalized = normalizeCsvInput(raw)
    writer.append('"')
    if (needsFormulaPrefix(normalized)) writer.append('\'')
    for (ch in normalized) {
      if (ch == '"') writer.append("\"\"") else writer.append(ch)
    }
    writer.append('"')
  }

  internal fun csvCell(raw: String): String =
      StringBuilder(raw.length + 4).also { writeCsvCell(it, raw) }.toString()

  fun csv(data: Snapshot, output: OutputStream) {
    output.bufferedWriter(Charsets.UTF_8).use { writer ->
      for (row in rows(data)) {
        row.forEachIndexed { index, cell ->
          if (index > 0) writer.append(',')
          writeCsvCell(writer, cell)
        }
        writer.write("\r\n")
      }
    }
  }

  fun pdf(data: Snapshot, output: OutputStream) {
    val now = Instant.now().epochSecond
    val reviewCounts = data.reviews.groupingBy { it.tracker }.eachCount()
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
                        reviewCounts[t.id] ?: 0,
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
