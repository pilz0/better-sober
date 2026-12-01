package foo.pilz.bettersober.data.room

import java.time.LocalDate

// Four-digit journal dates are representable in both Android calendars and alarm milliseconds.
private val journalSeconds = 0L..253_402_300_799L

private inline fun <T, K> List<T>.hasUniqueKeys(key: (T) -> K): Boolean {
  val seen = HashSet<K>(size)
  for (item in this) {
    if (!seen.add(key(item))) return false
  }
  return true
}

private fun validRate(rate: Double) = rate.isFinite() && rate >= 0

fun Snapshot.validate() {
  require(version == 1)
  require(trackers.hasUniqueKeys { it.id })
  require(streaks.hasUniqueKeys { it.id })
  require(reasons.hasUniqueKeys { it.id })
  require(photos.hasUniqueKeys { it.id })
  require(reviews.hasUniqueKeys { it.id })
  require(pledges.hasUniqueKeys { it.id })
  require(urges.hasUniqueKeys { it.id })
  require(goals.hasUniqueKeys { it.id })
  require(symptoms.hasUniqueKeys { it.id })
  require(answers.hasUniqueKeys { it.id })
  require(quotes.hasUniqueKeys { it.id })
  require(reviews.hasUniqueKeys { it.tracker to it.date })
  require(pledges.hasUniqueKeys { it.tracker to it.date })
  require(photos.all { it.id.isNotBlank() && it.jpeg.length <= 1_800_000 })
  val parents = trackers.associateBy { it.id }
  val images = photos.mapTo(HashSet(photos.size)) { it.id }
  require(
      trackers.all {
        it.name.isNotBlank() &&
            it.since in journalSeconds &&
            it.first in 0..it.since &&
            validRate(it.money) &&
            validRate(it.minutes) &&
            validRate(it.calories) &&
            validRate(it.units)
      }
  )
  require(streaks.all { it.tracker in parents })
  require(reasons.all { it.tracker in parents })
  require(urges.all { it.tracker in parents })
  require(reviews.all { it.tracker in parents })
  require(pledges.all { it.tracker in parents })
  require(goals.all { it.tracker in parents })
  require(symptoms.all { it.tracker in parents })
  require(reasons.all { it.photo.isEmpty() || it.photo in images })
  require(reviews.all { it.difficulty in 1..5 && (it.photo.isEmpty() || it.photo in images) })
  reviews.forEach { LocalDate.parse(it.date) }
  pledges.forEach { LocalDate.parse(it.date) }
  require(urges.all { it.at in journalSeconds && it.intensity in 1..10 && it.minutes >= 0 })
  require(
      goals.all {
        (it.kind == "Time" || it.kind == "Savings") && it.target.isFinite() && it.target > 0
      }
  )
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
