package foo.pilz.bettersober.data

import android.content.Context
import android.content.res.AssetManager
import androidx.compose.runtime.Immutable
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

@Immutable @Serializable data class Preset(val name: String, val category: String)

@Immutable
@Serializable
data class Phase(val day: Int, val title: String, val guide: String, val symptoms: List<String>)

@Immutable @Serializable data class Timeline(val category: String, val phases: List<Phase>)

@Immutable @Serializable data class Module(val title: String, val exercises: List<String>)

@Immutable @Serializable data class Motivation(val pack: String, val text: String)

private class CachedAsset<T>(private val loader: (AssetManager) -> T) {
  @Volatile private var value: T? = null

  fun get(assets: AssetManager): T =
      value ?: synchronized(this) { value ?: loader(assets).also { value = it } }
}

private object AssetCatalog {
  @OptIn(ExperimentalSerializationApi::class)
  private inline fun <reified T> read(assets: AssetManager, name: String): List<T> =
      assets.open("$name.json").use { Json.decodeFromStream(it) }

  private val presetsCache = CachedAsset { read<Preset>(it, "addictions") }
  private val presetNamesCache = CachedAsset { assets -> presets(assets).map { it.name } }
  private val presetCategoryByNameCache = CachedAsset { assets ->
    presets(assets).associate { it.name to it.category }
  }

  private val timelinesCache = CachedAsset { read<Timeline>(it, "withdrawal_timelines") }
  private val timelineCategoriesCache = CachedAsset { assets ->
    timelines(assets).map { it.category }
  }
  private val phasesByCategoryCache = CachedAsset { assets ->
    timelines(assets).associate { it.category to it.phases }
  }

  private val workbookCache = CachedAsset { read<Module>(it, "workbook_modules") }
  private val workbookTitlesCache = CachedAsset { assets -> workbook(assets).map { it.title } }
  private val modulesByTitleCache = CachedAsset { assets ->
    workbook(assets).associateBy { it.title }
  }

  private val quotesCache = CachedAsset { read<Motivation>(it, "motivations") }
  private val quotePackOptionsCache = CachedAsset { assets ->
    quotes(assets).map { it.pack }.distinct() + listOf("Favorites", "Personal")
  }
  private val quotesByPackCache = CachedAsset { assets -> quotes(assets).groupBy { it.pack } }

  fun presets(assets: AssetManager) = presetsCache.get(assets)

  fun presetNames(assets: AssetManager) = presetNamesCache.get(assets)

  fun presetCategoryByName(assets: AssetManager) = presetCategoryByNameCache.get(assets)

  fun timelines(assets: AssetManager) = timelinesCache.get(assets)

  fun timelineCategories(assets: AssetManager) = timelineCategoriesCache.get(assets)

  fun phasesByCategory(assets: AssetManager) = phasesByCategoryCache.get(assets)

  fun workbook(assets: AssetManager) = workbookCache.get(assets)

  fun workbookTitles(assets: AssetManager) = workbookTitlesCache.get(assets)

  fun modulesByTitle(assets: AssetManager) = modulesByTitleCache.get(assets)

  fun quotes(assets: AssetManager) = quotesCache.get(assets)

  fun quotePackOptions(assets: AssetManager) = quotePackOptionsCache.get(assets)

  fun quotesByPack(assets: AssetManager) = quotesByPackCache.get(assets)
}

@Immutable
class Library(context: Context) {
  private val assets: AssetManager = (context.applicationContext ?: context).assets

  val presets: List<Preset>
    get() = AssetCatalog.presets(assets)

  val presetNames: List<String>
    get() = AssetCatalog.presetNames(assets)

  val presetCategoryByName: Map<String, String>
    get() = AssetCatalog.presetCategoryByName(assets)

  val timelines: List<Timeline>
    get() = AssetCatalog.timelines(assets)

  val timelineCategories: List<String>
    get() = AssetCatalog.timelineCategories(assets)

  val phasesByCategory: Map<String, List<Phase>>
    get() = AssetCatalog.phasesByCategory(assets)

  val workbook: List<Module>
    get() = AssetCatalog.workbook(assets)

  val workbookTitles: List<String>
    get() = AssetCatalog.workbookTitles(assets)

  val modulesByTitle: Map<String, Module>
    get() = AssetCatalog.modulesByTitle(assets)

  val quotes: List<Motivation>
    get() = AssetCatalog.quotes(assets)

  val quotePackOptions: List<String>
    get() = AssetCatalog.quotePackOptions(assets)

  val quotesByPack: Map<String, List<Motivation>>
    get() = AssetCatalog.quotesByPack(assets)

  fun warmUp() {
    presetNames
    presetCategoryByName
    timelineCategories
    phasesByCategory
    workbookTitles
    modulesByTitle
    quotePackOptions
    quotesByPack
  }
}
