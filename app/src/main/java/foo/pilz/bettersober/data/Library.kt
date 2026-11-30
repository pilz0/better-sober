package foo.pilz.bettersober.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable data class Preset(val name: String, val category: String)

@Serializable
data class Phase(val day: Int, val title: String, val guide: String, val symptoms: List<String>)

@Serializable data class Timeline(val category: String, val phases: List<Phase>)

@Serializable data class Module(val title: String, val exercises: List<String>)

@Serializable data class Motivation(val pack: String, val text: String)

class Library(context: Context) {
  private val assets = context.assets

  private inline fun <reified T> read(name: String): List<T> =
      assets.open("$name.json").bufferedReader().use { Json.decodeFromString(it.readText()) }

  val presets = read<Preset>("addictions")
  val timelines = read<Timeline>("withdrawal_timelines")
  val workbook = read<Module>("workbook_modules")
  val quotes = read<Motivation>("motivations")
}
