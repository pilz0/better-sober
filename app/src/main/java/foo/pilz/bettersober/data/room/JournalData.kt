package foo.pilz.bettersober.data.room

import androidx.compose.runtime.Immutable
import foo.pilz.bettersober.domain.ClosedStreakSummary
import foo.pilz.bettersober.domain.StreakCalculator
import foo.pilz.bettersober.domain.Window

@Immutable
data class JournalPrimaryIndexes(
    val streaksByTracker: Map<String, List<Streak>> = emptyMap(),
    val closedSummaryByTracker: Map<String, ClosedStreakSummary> = emptyMap(),
    val reasonsByTracker: Map<String, List<Reason>> = emptyMap(),
    val reviewsByTracker: Map<String, List<Review>> = emptyMap(),
    val reviewsByTrackerAndDate: Map<String, Map<String, Review>> = emptyMap(),
    val pledgeDatesByTracker: Map<String, Set<String>> = emptyMap(),
    val urgesByTracker: Map<String, List<Urge>> = emptyMap(),
    val goalsByTracker: Map<String, List<Goal>> = emptyMap(),
)

@Immutable
data class JournalSecondaryIndexes(
    val goalsById: Map<String, Goal> = emptyMap(),
    val checkedSymptomIdsByTracker: Map<String, Set<String>> = emptyMap(),
    val answersById: Map<String, Answer> = emptyMap(),
    val quotesById: Map<String, Quote> = emptyMap(),
    val favoriteQuotes: List<Quote> = emptyList(),
    val customQuotes: List<Quote> = emptyList(),
)

@Immutable
class JournalData
internal constructor(
    val snapshot: Snapshot = Snapshot(),
    private val primary: JournalPrimaryIndexes = JournalPrimaryIndexes(),
    private val secondary: JournalSecondaryIndexes = JournalSecondaryIndexes(),
) {
  val streaksByTracker: Map<String, List<Streak>>
    get() = primary.streaksByTracker

  val closedSummaryByTracker: Map<String, ClosedStreakSummary>
    get() = primary.closedSummaryByTracker

  val reasonsByTracker: Map<String, List<Reason>>
    get() = primary.reasonsByTracker

  val reviewsByTracker: Map<String, List<Review>>
    get() = primary.reviewsByTracker

  val reviewsByTrackerAndDate: Map<String, Map<String, Review>>
    get() = primary.reviewsByTrackerAndDate

  val pledgeDatesByTracker: Map<String, Set<String>>
    get() = primary.pledgeDatesByTracker

  val urgesByTracker: Map<String, List<Urge>>
    get() = primary.urgesByTracker

  val goalsByTracker: Map<String, List<Goal>>
    get() = primary.goalsByTracker

  val goalsById: Map<String, Goal>
    get() = secondary.goalsById

  val checkedSymptomIdsByTracker: Map<String, Set<String>>
    get() = secondary.checkedSymptomIdsByTracker

  val answersById: Map<String, Answer>
    get() = secondary.answersById

  val quotesById: Map<String, Quote>
    get() = secondary.quotesById

  val favoriteQuotes: List<Quote>
    get() = secondary.favoriteQuotes

  val customQuotes: List<Quote>
    get() = secondary.customQuotes

  fun streaksFor(trackerId: String): List<Streak> = primary.streaksByTracker[trackerId].orEmpty()

  fun closedSummaryFor(trackerId: String): ClosedStreakSummary =
      primary.closedSummaryByTracker[trackerId] ?: ClosedStreakSummary()

  fun reasonsFor(trackerId: String): List<Reason> = primary.reasonsByTracker[trackerId].orEmpty()

  fun reviewsFor(trackerId: String): List<Review> = primary.reviewsByTracker[trackerId].orEmpty()

  fun reviewsByDateFor(trackerId: String): Map<String, Review> =
      primary.reviewsByTrackerAndDate[trackerId].orEmpty()

  fun reviewOn(trackerId: String, date: String): Review? =
      primary.reviewsByTrackerAndDate[trackerId]?.get(date)

  fun pledgeDatesFor(trackerId: String): Set<String> =
      primary.pledgeDatesByTracker[trackerId].orEmpty()

  fun hasPledge(trackerId: String, date: String): Boolean =
      primary.pledgeDatesByTracker[trackerId]?.contains(date) == true

  fun urgesFor(trackerId: String): List<Urge> = primary.urgesByTracker[trackerId].orEmpty()

  fun goalsFor(trackerId: String): List<Goal> = primary.goalsByTracker[trackerId].orEmpty()

  fun checkedSymptomIdsFor(trackerId: String): Set<String> =
      secondary.checkedSymptomIdsByTracker[trackerId].orEmpty()

  override fun equals(other: Any?): Boolean =
      this === other || (other is JournalData && snapshot == other.snapshot)

  override fun hashCode(): Int = snapshot.hashCode()

  companion object {
    fun fromSnapshot(snapshot: Snapshot): JournalData =
        update(previous = null, nextSnapshot = snapshot, changedLowercaseTables = ALL_TABLES)

    fun update(
        previous: JournalData?,
        nextSnapshot: Snapshot,
        changedLowercaseTables: Set<String>,
    ): JournalData =
        JournalData(
            snapshot = nextSnapshot,
            primary = buildPrimaryIndexes(previous?.primary, nextSnapshot, changedLowercaseTables),
            secondary =
                buildSecondaryIndexes(previous?.secondary, nextSnapshot, changedLowercaseTables),
        )

    private fun buildPrimaryIndexes(
        prev: JournalPrimaryIndexes?,
        nextSnapshot: Snapshot,
        changed: Set<String>,
    ): JournalPrimaryIndexes {
      val streaksChanged = prev == null || "streak" in changed
      val streaksByTracker =
          if (streaksChanged) nextSnapshot.streaks.groupBy { it.tracker } else prev.streaksByTracker
      val closedSummaryByTracker =
          if (streaksChanged) {
            streaksByTracker.mapValues { (_, rows) ->
              StreakCalculator.summarizeClosed(rows.map { Window(it.start, it.end) })
            }
          } else prev.closedSummaryByTracker
      val reviewsChanged = prev == null || "review" in changed
      val reviewsByTracker =
          if (reviewsChanged) nextSnapshot.reviews.groupBy { it.tracker } else prev.reviewsByTracker
      val reviewsByTrackerAndDate =
          if (reviewsChanged) {
            reviewsByTracker.mapValues { (_, rows) -> rows.associateBy { it.date } }
          } else prev.reviewsByTrackerAndDate
      return JournalPrimaryIndexes(
          streaksByTracker = streaksByTracker,
          closedSummaryByTracker = closedSummaryByTracker,
          reasonsByTracker =
              if (prev == null || "reason" in changed) nextSnapshot.reasons.groupBy { it.tracker }
              else prev.reasonsByTracker,
          reviewsByTracker = reviewsByTracker,
          reviewsByTrackerAndDate = reviewsByTrackerAndDate,
          pledgeDatesByTracker =
              if (prev == null || "pledge" in changed) buildPledgeDates(nextSnapshot.pledges)
              else prev.pledgeDatesByTracker,
          urgesByTracker =
              if (prev == null || "urge" in changed) nextSnapshot.urges.groupBy { it.tracker }
              else prev.urgesByTracker,
          goalsByTracker =
              if (prev == null || "goal" in changed) nextSnapshot.goals.groupBy { it.tracker }
              else prev.goalsByTracker,
      )
    }

    private fun buildSecondaryIndexes(
        prev: JournalSecondaryIndexes?,
        nextSnapshot: Snapshot,
        changed: Set<String>,
    ): JournalSecondaryIndexes {
      val quotesChanged = prev == null || "quote" in changed
      return JournalSecondaryIndexes(
          goalsById =
              if (prev == null || "goal" in changed) nextSnapshot.goals.associateBy { it.id }
              else prev.goalsById,
          checkedSymptomIdsByTracker =
              if (prev == null || "symptom" in changed) buildCheckedSymptoms(nextSnapshot.symptoms)
              else prev.checkedSymptomIdsByTracker,
          answersById =
              if (prev == null || "answer" in changed) nextSnapshot.answers.associateBy { it.id }
              else prev.answersById,
          quotesById =
              if (quotesChanged) nextSnapshot.quotes.associateBy { it.id } else prev.quotesById,
          favoriteQuotes =
              if (quotesChanged) nextSnapshot.quotes.filter { it.favorite }
              else prev.favoriteQuotes,
          customQuotes =
              if (quotesChanged) nextSnapshot.quotes.filter { it.custom } else prev.customQuotes,
      )
    }

    private fun buildPledgeDates(pledges: List<Pledge>): Map<String, Set<String>> {
      if (pledges.isEmpty()) return emptyMap()
      val result = HashMap<String, MutableSet<String>>()
      for (pledge in pledges) {
        result.getOrPut(pledge.tracker) { HashSet() }.add(pledge.date)
      }
      return result
    }

    private fun buildCheckedSymptoms(symptoms: List<Symptom>): Map<String, Set<String>> {
      if (symptoms.isEmpty()) return emptyMap()
      val result = HashMap<String, MutableSet<String>>()
      for (symptom in symptoms) {
        if (symptom.checked) {
          result.getOrPut(symptom.tracker) { HashSet() }.add(symptom.id)
        }
      }
      return result
    }

    internal val ALL_TABLES =
        setOf(
            "tracker",
            "streak",
            "reason",
            "review",
            "pledge",
            "urge",
            "goal",
            "symptom",
            "answer",
            "quote",
        )
  }
}
