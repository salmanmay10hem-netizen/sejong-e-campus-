package kr.ecampus.agent.data.ai

import kr.ecampus.agent.data.model.FlashcardEntity
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class FsrsRating {
    AGAIN, // Swipe Left = Review Soon
    GOOD   // Swipe Right = Got It
}

/**
 * Lightweight FSRS (Free Spaced Repetition Scheduler) updater for active-recall flashcards.
 */
object FsrsScheduler {
    fun review(card: FlashcardEntity, rating: FsrsRating, nowMs: Long = System.currentTimeMillis()): FlashcardEntity {
        val oldS = max(0.4, card.fsrsStability)
        val oldD = card.fsrsDifficulty.coerceIn(1.0, 10.0)

        return when (rating) {
            FsrsRating.AGAIN -> {
                val newD = min(10.0, oldD + 0.8)
                val newS = max(0.3, oldS * 0.45)
                // Re-queue in 10 minutes
                card.copy(
                    fsrsStability = newS,
                    fsrsDifficulty = newD,
                    nextReviewEpochMs = nowMs + TimeUnit.MINUTES.toMillis(10),
                    reps = card.reps + 1
                )
            }
            FsrsRating.GOOD -> {
                val newD = max(1.0, oldD - 0.25)
                val gain = (11.0 - newD) * 0.28
                val newS = (oldS * (1.0 + gain * (card.reps + 1).toDouble().pow(-0.15))).coerceIn(1.0, 180.0)
                val days = newS.coerceAtLeast(1.0).toLong()
                card.copy(
                    fsrsStability = newS,
                    fsrsDifficulty = newD,
                    nextReviewEpochMs = nowMs + TimeUnit.DAYS.toMillis(days),
                    reps = card.reps + 1
                )
            }
        }
    }
}
