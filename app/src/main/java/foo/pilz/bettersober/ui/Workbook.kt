package foo.pilz.bettersober.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import foo.pilz.bettersober.data.room.Answer
import foo.pilz.bettersober.data.room.Quote
import java.time.LocalDate

@Composable
fun Workbook(j: Journal, showMotivation: Boolean) {
  Heading("Workbook")
  var section by rememberText(if (showMotivation) "Motivation" else "Exercises")
  Choice("View", section, listOf("Exercises", "Motivation")) { section = it }
  if (section == "Motivation") MotivationShelf(j)
  else {
    var title by rememberText(j.library.workbook.first().title)
    Choice("Module", title, j.library.workbook.map { it.title }) { title = it }
    val module = j.library.workbook.first { it.title == title }
    module.exercises.forEachIndexed { i, prompt ->
      key(prompt) {
        val id = "$title/$i"
        val saved = j.data.answers.find { it.id == id }
        var response by rememberText(saved?.response.orEmpty())
        Panel {
          Subhead(prompt)
          Field("Your response", response, { response = it })
          Action("Save response", response != saved?.response.orEmpty()) {
            j.change(done = { j.message("Response saved") }) {
              j.db.workbook().save(Answer(id, prompt, response))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MotivationShelf(j: Journal) {
  val quotes = j.library.quotes
  Panel {
    Subhead("Daily motivation")
    Text(quotes[Math.floorMod(LocalDate.now().toEpochDay(), quotes.size)].text)
  }
  var pack by rememberText(quotes.first().pack)
  Choice("Pack", pack, quotes.map { it.pack }.distinct() + listOf("Favorites", "Personal")) {
    pack = it
  }
  var custom by rememberText()
  if (pack == "Personal") {
    Field("Personal quote", custom, { custom = it })
    Action("Save quote", custom.isNotBlank()) {
      j.change(done = { custom = "" }) {
        j.db
            .motivation()
            .save(
                Quote(
                    text = custom.trim(),
                    favorite = false,
                    custom = true,
                )
            )
      }
    }
  }
  val rows =
      when (pack) {
        "Personal" -> j.data.quotes.filter { it.custom }
        "Favorites" -> j.data.quotes.filter { it.favorite }
        else ->
            quotes
                .filter { it.pack == pack }
                .map { q ->
                  j.data.quotes.firstOrNull { it.id == q.text }
                      ?: Quote(q.text, q.text, false, false)
                }
      }
  rows.forEach { quote ->
    Panel {
      Text(quote.text)
      Action(if (quote.favorite) "★ Favorited" else "☆ Favorite") {
        j.change { j.db.motivation().save(quote.copy(favorite = !quote.favorite)) }
      }
    }
  }
}
