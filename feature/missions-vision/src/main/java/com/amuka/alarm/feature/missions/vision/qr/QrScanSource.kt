package com.amuka.alarm.feature.missions.vision.qr

import kotlinx.coroutines.flow.Flow

/** Emits raw QR payloads as they're detected. Abstracted for testing. */
interface QrScanSource {
    fun scans(): Flow<String>
}
