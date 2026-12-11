package com.amuka.alarm.feature.missions.vision.qr

import com.amuka.alarm.feature.missions.Mission
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** UI model published while scanning. */
data class QrUiState(
    /** Wrong code just scanned — show "that's not the registered code". */
    val wrongCode: Boolean = false,
    val attempts: Int = 0,
    /** Set on the final frame before pass — the spot that matched. */
    val matchedLabel: String? = null,
)

/**
 * QR mission (T-0704): scan the user's registered spot code. params:
 *   timeoutSec — give up after this long, default 180
 *   spot       — optional label; when set, only that registration matches
 *
 * Matching is delegated (repo does the salted-hash compare) so the mission
 * stays unit-testable — no Android camera types leak into [run]. Camera or
 * permission problems surface as Unavailable → runner falls back (REQ-046).
 */
class QrMission(
    private val source: QrScanSource,
    private val match: suspend (payload: String, spot: String?) -> String?,
    private val hasPermission: () -> Boolean = { true },
) : Mission {

    override val type = "qr"

    override suspend fun run(ctx: MissionContext): MissionResult = coroutineScope {
        if (!hasPermission()) return@coroutineScope MissionResult.Unavailable("camera_permission")
        val timeoutMs = ctx.params.int("timeoutSec", 180).coerceAtLeast(10) * 1000L
        val spot = ctx.params.str("spot", "").ifBlank { null }

        val scanning = async {
            try {
                withTimeoutOrNull(timeoutMs) {
                    var wrong = 0
                    source.scans().distinctUntilChanged().first { payload ->
                        val label = match(payload, spot)
                        if (label != null) {
                            ctx.reportProgress(1f)
                            ctx.publish(QrUiState(attempts = wrong, matchedLabel = label))
                            true
                        } else {
                            wrong++
                            ctx.publish(QrUiState(wrongCode = true, attempts = wrong))
                            ctx.reportProgress((wrong / 20f).coerceAtMost(0.9f))
                            false
                        }
                    }
                    MissionResult.Passed
                } ?: MissionResult.Failed("qr_timeout")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                MissionResult.Unavailable("camera_fail")
            }
        }
        val bail = async {
            ctx.fallbackRequested.first { it }
            MissionResult.Fallback
        }

        val result = select {
            scanning.onAwait { it }
            bail.onAwait { it }
        }
        scanning.cancel()
        bail.cancel()
        result
    }
}
