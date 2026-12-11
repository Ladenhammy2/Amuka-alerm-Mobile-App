package com.amuka.alarm.feature.missions.vision.qr

import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionParams
import com.amuka.alarm.feature.missions.MissionResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSource(val flow: MutableStateFlow<String>) : QrScanSource {
    override fun scans(): Flow<String> = flow
}

class QrMissionTest {

    private fun match(payload: String, spot: String?): String? =
        if (payload == "sink-qr-123") "bathroom sink" else null

    @Test
    fun `passes when scanned payload matches a registered spot`() = runBlocking {
        val source = FakeSource(MutableStateFlow("sink-qr-123"))
        val mission = QrMission(source, ::match)
        val result = mission.run(MissionContext(MissionParams()))
        assertTrue(result is MissionResult.Passed)
    }

    @Test
    fun `wrong code publishes feedback then correct code passes`() = runBlocking {
        val flow = MutableStateFlow("wrong-code")
        val mission = QrMission(FakeSource(flow), ::match)
        val ctx = MissionContext(MissionParams())
        val job = launch {
            assertTrue(mission.run(ctx) is MissionResult.Passed)
        }
        var spins = 0
        while ((ctx.uiState.value as? QrUiState)?.attempts != 1 && spins++ < 1000) {
            kotlinx.coroutines.yield()
        }
        assertEquals(1, (ctx.uiState.value as QrUiState).attempts)
        flow.value = "sink-qr-123"
        job.join()
        assertEquals(
            "bathroom sink",
            (ctx.uiState.value as QrUiState).matchedLabel,
        )
    }

    @Test
    fun `missing camera permission reports unavailable`() = runBlocking {
        val mission = QrMission(
            FakeSource(MutableStateFlow("sink-qr-123")),
            ::match,
            hasPermission = { false },
        )
        val result = mission.run(MissionContext(MissionParams()))
        assertEquals(MissionResult.Unavailable("camera_permission"), result)
    }

    @Test
    fun `fallback request returns Fallback`() = runBlocking {
        val mission = QrMission(FakeSource(MutableStateFlow("x")), ::match)
        val ctx = MissionContext(MissionParams())
        val job = launch {
            assertEquals(MissionResult.Fallback, mission.run(ctx))
        }
        kotlinx.coroutines.yield()
        ctx.requestFallback()
        job.join()
    }
}
