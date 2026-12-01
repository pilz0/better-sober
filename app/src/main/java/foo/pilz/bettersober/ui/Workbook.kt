package foo.pilz.bettersober.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import foo.pilz.bettersober.data.room.Answer
import foo.pilz.bettersober.data.room.Quote
import java.time.LocalDate

@Composable
fun Workbook(j: Journal, showMotivation: Boolean) {
  var section by rememberText(if (showMotivation) "Motivation" else "Exercises")
  var title by rememberText(j.library.workbookTitles.first())
  val quotes = j.library.quotes
  var pack by rememberText(quotes.first().pack)
  val module = j.library.modulesByTitle.getValue(title)
  val dailyQuote =
      remember(quotes) { quotes[Math.floorMod(LocalDate.now().toEpochDay(), quotes.size)].text }
  val quotesById = j.journalData.quotesById
  val customQuotes = j.journalData.customQuotes
  val favoriteQuotes = j.journalData.favoriteQuotes
  val quoteRows =
      remember(pack, quotesById, customQuotes, favoriteQuotes, j.library) {
        when (pack) {
          "Personal" -> customQuotes
          "Favorites" -> favoriteQuotes
          else ->
              j.library.quotesByPack[pack].orEmpty().map { q ->
                quotesById[q.text] ?: Quote(q.text, q.text, false, false)
              }
        }
      }

  ScreenLazyColumn {
    item(key = "heading") { Heading("Workbook") }
    item(key = "section_choice") {
      Choice("View", section, listOf("Exercises", "Motivation")) { section = it }
    }
    if (section == "Motivation") {
      item(key = "daily_motivation") {
        Panel {
          Subhead("Daily motivation")
          Text(dailyQuote)
        }
      }
      item(key = "pack_choice") {
        Choice("Pack", pack, j.library.quotePackOptions) { pack = it }
      }
      if (pack == "Personal") {
        item(key = "personal_quote_input") { PersonalQuoteInput(j) }
      }
      items(quoteRows, key = { it.id }) { quote ->
        Panel {
          Text(quote.text)
          Action(if (quote.favorite) "★ Favorited" else "☆ Favorite") {
            j.change { j.db.motivation().save(quote.copy(favorite = !quote.favorite)) }
          }
        }
      }
    } else {
      item(key = "module_choice") {
        Choice("Module", title, j.library.workbookTitles) { title = it }
      }
      itemsIndexed(module.exercises, key = { i, _ -> "$title/$i" }) { i, prompt ->
        ExercisePanel(j, "$title/$i", prompt)
      }
    }
  }
}

@Composable
private fun ExercisePanel(j: Journal, id: String, prompt: String) {
  val saved = j.journalData.answersById[id]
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

@Composable
private fun PersonalQuoteInput(j: Journal) {
  var custom by rememberText()
  Field("Personal quote", custom, { custom = it })
  Action("Save quote", custom.isNotBlank()) {
    j.change(done = { custom = "" }) {
      j.db.motivation().save(Quote(text = custom.trim(), favorite = false, custom = true))
    }
  }
}
