package com.amuka.alarm.feature.missions.vision.pose

import kotlinx.coroutines.flow.Flow

/** One tracked body point — plain data so the scorer stays unit-testable. */
data class PosePoint(val x: Float, val y: Float, val likelihood: Float)

/** Per-frame pose landmarks keyed by joint name (see [PoseJoints]). */
data class PoseFrame(
    val timestampMs: Long,
    val landmarks: Map<String, PosePoint>,
)

object PoseJoints {
    const val LEFT_SHOULDER = "leftShoulder"
    const val RIGHT_SHOULDER = "rightShoulder"
    const val LEFT_ELBOW = "leftElbow"
    const val RIGHT_ELBOW = "rightElbow"
    const val LEFT_WRIST = "leftWrist"
    const val RIGHT_WRIST = "rightWrist"
    const val LEFT_HIP = "leftHip"
    const val RIGHT_HIP = "rightHip"
    const val LEFT_KNEE = "leftKnee"
    const val RIGHT_KNEE = "rightKnee"
    const val LEFT_ANKLE = "leftAnkle"
    const val RIGHT_ANKLE = "rightAnkle"

    val ARMS = listOf(LEFT_ELBOW, RIGHT_ELBOW, LEFT_WRIST, RIGHT_WRIST)
    val LEGS = listOf(LEFT_KNEE, RIGHT_KNEE, LEFT_ANKLE, RIGHT_ANKLE)
    val TORSO = listOf(LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_HIP, RIGHT_HIP)
    val TRACKED = ARMS + LEGS + TORSO
}

/** Emits per-frame pose landmarks. Abstracted for testing. */
interface PoseScanSource {
    fun poses(): Flow<PoseFrame>
}
