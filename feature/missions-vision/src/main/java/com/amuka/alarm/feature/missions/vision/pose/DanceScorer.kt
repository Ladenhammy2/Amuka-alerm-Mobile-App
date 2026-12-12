package com.amuka.alarm.feature.missions.vision.pose

import kotlin.math.hypot

/**
 * Dance scoring (REQ-060–064) — pure logic, unit-tested on synthetic frames.
 *
 * Energy: joint displacement per second, normalized by torso length, with
 * the mean displacement vector subtracted first — whole-frame translation
 * (shaking the phone, a playing video) produces equal displacement on every
 * joint and cancels out (REQ-064). A frame counts as active only when
 * residual movement shows in BOTH arms and legs (REQ-064).
 *
 * Full-body gate (REQ-061): every tracked joint must exceed
 * [FULL_BODY_LIKELIHOOD], else the frame feeds NEED_FULL_BODY instead of scoring.
 */
class DanceScorer(
    val energyMin: Float = ENERGY_MIN,
    private val windowMs: Long = 1000L,
    /** Seated variant (T-1402): legs excluded from the gate and limb floor. */
    private val requireLegs: Boolean = true,
) {

    private val requiredJoints =
        if (requireLegs) PoseJoints.TRACKED else PoseJoints.ARMS + PoseJoints.TORSO

    companion object {
        /** Normalized movement-energy floor for an "active" frame (REQ-062). */
        const val ENERGY_MIN = 0.8f
        const val FULL_BODY_LIKELIHOOD = 0.5f

        /** Each limb group must reach this share of [ENERGY_MIN] to count (REQ-064). */
        const val LIMB_SHARE = 0.6f
    }

    data class Tick(
        val energy: Float,
        val armEnergy: Float,
        val legEnergy: Float,
        val fullBody: Boolean,
        val active: Boolean,
        val activeMs: Long,
    )

    private var prev: PoseFrame? = null
    private var residuals = ArrayDeque<Pair<Long, Triple<Float, Float, Float>>>()

    /** Accumulated time classified as active movement. */
    var activeMs: Long = 0
        private set

    fun update(frame: PoseFrame): Tick {
        val prev = prev
        this.prev = frame
        val dtMs = (frame.timestampMs - (prev?.timestampMs ?: frame.timestampMs))
            .coerceIn(0, 2000)
        if (prev == null) {
            return Tick(0f, 0f, 0f, fullBody(frame), false, activeMs)
        }
        if (!fullBody(frame)) {
            residuals.clear() // gating break — don't bank partial-body motion
            return Tick(0f, 0f, 0f, false, false, activeMs)
        }

        val torso = torsoLength(frame)
        if (torso < 1f) return Tick(0f, 0f, 0f, true, false, activeMs)

        // Residual displacement per limb group: each joint's motion minus
        // its own group's mean. Whole-frame translation moves every joint
        // together → per-group residuals cancel (anti-shake, REQ-064); and
        // moving one limb can't leak into another group's energy.
        val disp = requiredJoints.mapNotNull { j ->
            val a = prev.landmarks[j]
            val b = frame.landmarks[j]
            if (a != null && b != null) j to (b.x - a.x to b.y - a.y) else null
        }.toMap()
        if (disp.size < requiredJoints.size) {
            return Tick(0f, 0f, 0f, true, false, activeMs)
        }

        fun groupMean(group: List<String>): Pair<Float, Float> {
            var sx = 0f
            var sy = 0f
            group.forEach { val d = disp.getValue(it); sx += d.first; sy += d.second }
            return sx / group.size to sy / group.size
        }
        val armMean = groupMean(PoseJoints.ARMS)
        val legMean = if (requireLegs) groupMean(PoseJoints.LEGS) else 0f to 0f
        val torsoMean = groupMean(PoseJoints.TORSO)

        fun residual(joint: String, mean: Pair<Float, Float>): Float {
            val (dx, dy) = disp.getValue(joint)
            return hypot(dx - mean.first, dy - mean.second) / torso
        }

        val arm = PoseJoints.ARMS.sumOf { residual(it, armMean).toDouble() }.toFloat()
        val leg = if (requireLegs) {
            PoseJoints.LEGS.sumOf { residual(it, legMean).toDouble() }.toFloat()
        } else {
            0f
        }
        val torsoE = PoseJoints.TORSO.sumOf { residual(it, torsoMean).toDouble() }.toFloat()

        residuals.addLast(frame.timestampMs to Triple(arm, leg, torsoE))
        while (residuals.isNotEmpty() &&
            frame.timestampMs - residuals.first().first > windowMs
        ) {
            residuals.removeFirst()
        }

        val spanMs = (frame.timestampMs - (residuals.firstOrNull()?.first ?: frame.timestampMs))
            .coerceAtLeast(1)
        val scale = 1000f / spanMs
        var armE = 0f
        var legE = 0f
        var torsoSum = 0f
        residuals.forEach { (_, r) -> armE += r.first; legE += r.second; torsoSum += r.third }
        armE *= scale; legE *= scale; torsoSum *= scale
        val energy = armE + legE + torsoSum

        val limbFloor = energyMin * LIMB_SHARE
        // Rate estimate is only meaningful once the rolling 1s window is
        // full — earlier, scale > 1 inflates residuals and double-counts.
        val saturated = spanMs >= windowMs
        val active = saturated && energy >= energyMin && armE >= limbFloor &&
            (!requireLegs || legE >= limbFloor)
        if (active) activeMs += dtMs
        return Tick(energy, armE, legE, true, active, activeMs)
    }

    private fun fullBody(frame: PoseFrame): Boolean =
        requiredJoints.all { (frame.landmarks[it]?.likelihood ?: 0f) > FULL_BODY_LIKELIHOOD }

    private fun torsoLength(frame: PoseFrame): Float {
        val l = frame.landmarks
        val shoulder = midpoint(l[PoseJoints.LEFT_SHOULDER], l[PoseJoints.RIGHT_SHOULDER])
        val hip = midpoint(l[PoseJoints.LEFT_HIP], l[PoseJoints.RIGHT_HIP])
        return hypot(shoulder.first - hip.first, shoulder.second - hip.second)
    }

    private fun midpoint(a: PosePoint?, b: PosePoint?): Pair<Float, Float> =
        ((a?.x ?: 0f) + (b?.x ?: 0f)) / 2f to ((a?.y ?: 0f) + (b?.y ?: 0f)) / 2f
}
