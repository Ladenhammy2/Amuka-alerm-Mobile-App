package com.amuka.alarm.feature.missions.vision.face

import androidx.annotation.StringRes
import com.amuka.alarm.feature.missions.vision.R
import kotlin.math.abs
import kotlin.random.Random

/** Per-frame challenge checks (REQ-051/052). Pure logic — unit-tested. */
enum class FaceChallenge(@param:StringRes val labelRes: Int, val motion: Boolean) {
    /** Motion challenge: turn head left or right. */
    HEAD_TURN(R.string.challenge_head_turn, motion = true),
    SMILE(R.string.challenge_smile, motion = false),
    EYES_OPEN(R.string.challenge_eyes_open, motion = false),
}

object FaceChallengeEvaluator {

    const val EYE_OPEN_MIN = 0.7f
    const val SMILE_MIN = 0.7f
    const val HEAD_TURN_DEG = 25f

    /** Dim-light threshold on the 0..255 Y-plane mean (REQ-055). */
    const val TOO_DARK_LUMA = 40
    const val TOO_DARK_FRAMES = 15

    fun qualifies(challenge: FaceChallenge, f: FaceFrame): Boolean =
        f.detected && when (challenge) {
            FaceChallenge.HEAD_TURN -> abs(f.eulerY) >= HEAD_TURN_DEG
            FaceChallenge.SMILE -> f.smiling >= SMILE_MIN
            FaceChallenge.EYES_OPEN ->
                f.leftEyeOpen >= EYE_OPEN_MIN && f.rightEyeOpen >= EYE_OPEN_MIN
        }

    /**
     * Randomized challenge set per ring (REQ-051, AMB-05): shuffled order,
     * [count] distinct challenges, at least one motion challenge guaranteed.
     */
    fun pick(count: Int, random: Random = Random): List<FaceChallenge> {
        val all = FaceChallenge.entries.shuffled(random).toMutableList()
        if (all.take(count).none { it.motion }) {
            val motion = all.first { it.motion }
            all.remove(motion)
            all.add(0, motion)
        }
        return all.take(count.coerceAtLeast(1))
    }
}
