package com.amuka.alarm.feature.missions

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Terminal outcome of one mission step. */
sealed interface MissionResult {
    data object Passed : MissionResult
    data class Failed(val reason: String) : MissionResult

    /** User tapped "I can't do this now" — runner routes to the backup task. */
    data object Fallback : MissionResult

    /** Mission can't run at all (no sensor/camera, model fail, permission gone). */
    data class Unavailable(val reason: String) : MissionResult
}

/** Flat typed bag for routine_step.paramsJson ({"k":v,...} flat JSON). */
class MissionParams(val values: Map<String, Any?> = emptyMap()) {
    fun int(key: String, default: Int): Int = (values[key] as? Number)?.toInt() ?: default
    fun str(key: String, default: String): String = values[key] as? String ?: default

    companion object {
        /** Minimal flat-JSON parser: string/number/bool/null scalars only. */
        fun parse(json: String?): MissionParams {
            if (json.isNullOrBlank()) return MissionParams()
            val body = json.trim().removePrefix("{").removeSuffix("}")
            if (body.isBlank()) return MissionParams()
            val out = LinkedHashMap<String, Any?>()
            for (entry in splitTopLevel(body)) {
                val colon = entry.indexOf(':')
                if (colon < 0) continue
                val key = entry.substring(0, colon).trim().trim('"')
                out[key] = parseScalar(entry.substring(colon + 1).trim())
            }
            return MissionParams(out)
        }

        private fun splitTopLevel(body: String): List<String> {
            val parts = mutableListOf<String>()
            var depth = 0
            var inString = false
            var start = 0
            body.forEachIndexed { i, c ->
                when {
                    c == '"' && (i == 0 || body[i - 1] != '\\') -> inString = !inString
                    inString -> Unit
                    c == '{' || c == '[' -> depth++
                    c == '}' || c == ']' -> depth--
                    c == ',' && depth == 0 -> {
                        parts += body.substring(start, i)
                        start = i + 1
                    }
                }
            }
            parts += body.substring(start)
            return parts
        }

        private fun parseScalar(raw: String): Any? = when {
            raw == "null" -> null
            raw == "true" -> true
            raw == "false" -> false
            raw.startsWith('"') && raw.endsWith('"') -> raw.substring(1, raw.length - 1)
            raw.contains('.') -> raw.toDoubleOrNull()
            else -> raw.toLongOrNull()
        }
    }
}

/**
 * Per-step execution context handed to a Mission. UI submits user input via
 * [submit]; the mission awaits it with [awaitInput]. Progress is 0..1.
 */
class MissionContext(val params: MissionParams) {
    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress

    /** Mission-specific UI model (e.g. the current math problem). */
    private val _uiState = MutableStateFlow<Any?>(null)
    val uiState: StateFlow<Any?> = _uiState

    /** Set when the user taps "I can't do this now" — flow-based missions race on it. */
    private val _fallbackRequested = MutableStateFlow(false)
    val fallbackRequested: StateFlow<Boolean> = _fallbackRequested

    private val inputs = Channel<String>(Channel.BUFFERED)

    fun reportProgress(value: Float) {
        _progress.value = value.coerceIn(0f, 1f)
    }

    fun publish(state: Any?) {
        _uiState.value = state
    }

    fun submit(input: String) {
        inputs.trySend(input)
    }

    /**
     * "I can't do this now" — sets [fallbackRequested] for flow-based missions
     * and posts [FALLBACK_INPUT] so awaitInput-based missions wake up too.
     */
    fun requestFallback() {
        _fallbackRequested.value = true
        inputs.trySend(FALLBACK_INPUT)
    }

    suspend fun awaitInput(): String = inputs.receive()

    companion object {
        /** Sentinel submitted by [requestFallback]; missions return MissionResult.Fallback. */
        const val FALLBACK_INPUT = "__amuka_fallback__"
    }
}

/**
 * One mission step in a wake-up routine (math, steps, face, dance, qr…).
 * [run] suspends until the mission passes or fails.
 */
interface Mission {
    /** Matches routine_step.type, e.g. "math", "steps". */
    val type: String

    suspend fun run(ctx: MissionContext): MissionResult
}
