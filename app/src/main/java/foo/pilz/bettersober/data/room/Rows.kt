package foo.pilz.bettersober.data.room

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
@Entity
data class Tracker(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: String,
    val first: Long,
    val since: Long,
    val money: Double = 0.0,
    val minutes: Double = 0.0,
    val calories: Double = 0.0,
    val units: Double = 0.0,
    val unit: String = "units",
)

@Serializable
@Entity(indices = [Index(value = ["tracker"], name = "index_Streak_tracker")])
data class Streak(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tracker: String,
    val start: Long,
    val end: Long,
)

@Serializable
@Entity(
    indices =
        [
            Index(value = ["tracker"], name = "index_Reason_tracker"),
            Index(value = ["photo"], name = "index_Reason_photo"),
        ]
)
data class Reason(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tracker: String,
    val text: String,
    val photo: String = "",
)

@Serializable
@Entity
data class Photo(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val jpeg: String,
)

@Serializable
@Entity(
    indices =
        [
            Index(value = ["tracker", "date"], name = "index_Review_tracker_date"),
            Index(value = ["photo"], name = "index_Review_photo"),
        ]
)
data class Review(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tracker: String,
    val date: String,
    val difficulty: Int,
    val mood: String,
    val triggers: String,
    val activities: String,
    val notes: String,
    val photo: String = "",
)

@Serializable
@Entity(indices = [Index(value = ["tracker", "date"], name = "index_Pledge_tracker_date")])
data class Pledge(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tracker: String,
    val date: String,
)

@Serializable
@Entity(indices = [Index(value = ["tracker", "at"], name = "index_Urge_tracker_at")])
data class Urge(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tracker: String,
    val at: Long,
    val intensity: Int,
    val minutes: Int,
    val triggers: String,
    val emotion: String,
    val tactic: String,
    val resisted: Boolean,
)

@Serializable
@Entity(indices = [Index(value = ["tracker"], name = "index_Goal_tracker")])
data class Goal(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tracker: String,
    val kind: String,
    val target: Double,
    val label: String,
    val note: String = "",
)

@Serializable
@Entity(indices = [Index(value = ["tracker"], name = "index_Symptom_tracker")])
data class Symptom(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tracker: String,
    val phase: Int,
    val name: String,
    val checked: Boolean,
)

@Serializable
@Entity
data class Answer(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val exercise: String,
    val response: String,
)

@Serializable
@Entity
data class Quote(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val text: String,
    val favorite: Boolean,
    val custom: Boolean,
)

@Immutable
@Serializable
data class Snapshot(
    val version: Int = 1,
    val trackers: List<Tracker> = emptyList(),
    val streaks: List<Streak> = emptyList(),
    val reasons: List<Reason> = emptyList(),
    val photos: List<Photo> = emptyList(),
    val reviews: List<Review> = emptyList(),
    val pledges: List<Pledge> = emptyList(),
    val urges: List<Urge> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val symptoms: List<Symptom> = emptyList(),
    val answers: List<Answer> = emptyList(),
    val quotes: List<Quote> = emptyList(),
)
