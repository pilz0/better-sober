package foo.pilz.bettersober.data.room

import java.time.LocalDate
import java.util.Base64

// Four-digit journal dates are representable in both Android calendars and alarm milliseconds.
private val journalSeconds = 0L..253_402_300_799L

private inline fun <T, K> List<T>.hasUniqueKeys(key: (T) -> K): Boolean {
  val seen = HashSet<K>(size)
  for (item in this) {
    if (!seen.add(key(item))) return false
  }
  return true
}

private inline fun <T> List<T>.hasUniqueNonBlankIds(key: (T) -> String): Boolean {
  val seen = HashSet<String>(size)
  for (item in this) {
    val id = key(item)
    if (id.isBlank() || !seen.add(id)) return false
  }
  return true
}

private fun validBase64(value: String): Boolean =
    value.isNotEmpty() &&
        value.length <= 1_800_000 &&
        runCatching { Base64.getDecoder().decode(value) }.getOrNull()?.isNotEmpty() == true

private fun validRate(rate: Double) = rate.isFinite() && rate >= 0

fun Snapshot.validate() {
  require(version == 1)
  validateUniqueIds()
  require(photos.all { validBase64(it.jpeg) })
  val parents = trackers.associateBy { it.id }
  val images = photos.mapTo(HashSet(photos.size)) { it.id }
  validateTrackers()
  validateEntries(parents, images)
  validateStreaks(parents)
}

private fun Snapshot.validateUniqueIds() {
  require(trackers.hasUniqueNonBlankIds { it.id })
  require(streaks.hasUniqueNonBlankIds { it.id })
  require(reasons.hasUniqueNonBlankIds { it.id })
  require(photos.hasUniqueNonBlankIds { it.id })
  require(reviews.hasUniqueNonBlankIds { it.id })
  require(pledges.hasUniqueNonBlankIds { it.id })
  require(urges.hasUniqueNonBlankIds { it.id })
  require(goals.hasUniqueNonBlankIds { it.id })
  require(symptoms.hasUniqueNonBlankIds { it.id })
  require(answers.hasUniqueNonBlankIds { it.id })
  require(quotes.hasUniqueNonBlankIds { it.id })
  require(reviews.hasUniqueKeys { it.tracker to it.date })
  require(pledges.hasUniqueKeys { it.tracker to it.date })
}

private fun Snapshot.validateTrackers() {
  require(
      trackers.all {
        it.name.isNotBlank() &&
            it.category.isNotBlank() &&
            it.unit.isNotBlank() &&
            it.since in journalSeconds &&
            it.first in 0..it.since &&
            validRate(it.money) &&
            validRate(it.minutes) &&
            validRate(it.calories) &&
            validRate(it.units)
      }
  )
}

private fun Snapshot.validateEntries(parents: Map<String, Tracker>, images: Set<String>) {
  require(streaks.all { it.tracker in parents })
  require(reasons.all { it.tracker in parents && (it.photo.isEmpty() || it.photo in images) })
  require(
      reviews.all {
        it.tracker in parents &&
            it.mood.isNotBlank() &&
            it.difficulty in 1..5 &&
            (it.photo.isEmpty() || it.photo in images)
      }
  )
  require(pledges.all { it.tracker in parents })
  require(
      urges.all {
        it.tracker in parents && it.at in journalSeconds && it.intensity in 1..10 && it.minutes >= 0
      }
  )
  require(
      goals.all {
        it.tracker in parents &&
            it.label.isNotBlank() &&
            (it.kind == "Time" || it.kind == "Savings") &&
            it.target.isFinite() &&
            it.target > 0
      }
  )
  require(symptoms.all { it.tracker in parents && it.phase >= 0 })
  reviews.forEach { LocalDate.parse(it.date) }
  pledges.forEach { LocalDate.parse(it.date) }
}

private fun Snapshot.validateStreaks(parents: Map<String, Tracker>) {
  streaks
      .groupBy { it.tracker }
      .forEach { (id, rows) ->
        val tracker = parents.getValue(id)
        var previous = tracker.first
        rows
            .sortedBy { it.start }
            .forEach {
              require(it.start >= previous && it.end in it.start..tracker.since)
              previous = it.end
            }
      }
}
