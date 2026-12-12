package com.amuka.alarm.feature.missions.vision.face

import kotlinx.coroutines.flow.Flow

/**
 * One analyzed camera frame's face features — plain data so the mission
 * and evaluator stay unit-testable (no ML Kit types leak out).
 */
data class FaceFrame(
    val detected: Boolean,
    /** Head yaw in degrees; |.| large = head turned left/right. */
    val eulerY: Float = 0f,
    val leftEyeOpen: Float = 0f,
    val rightEyeOpen: Float = 0f,
    val smiling: Float = 0f,
    /** Mean Y-plane luminance 0..255 — low values mean "too dark". */
    val luminance: Int = 255,
    val timestampMs: Long = 0L,
)

/** Emits per-frame face features. Abstracted for testing. */
interface FaceScanSource {
    fun frames(): Flow<FaceFrame>
}
