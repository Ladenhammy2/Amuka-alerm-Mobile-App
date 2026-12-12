package com.amuka.alarm.feature.settings

/**
 * Alarm backup format (T-1102, REQ-114/123). JSON is written/read with a small
 * hand-rolled codec so the file stays unit-testable on the JVM (org.json is an
 * android.jar stub in unit tests). Forward-compatible: unknown keys are skipped
 * and [MIN_VERSION]..[VERSION] are accepted.
 */
object BackupCodec {
    const val VERSION = 1
    const val MIN_VERSION = 1

    /** One alarm + its routine. */
    data class BackupAlarm(
        val hour: Int,
        val minute: Int,
        val daysMask: Int,
        val label: String,
        val toneUri: String?,
        val enabled: Boolean,
        val emergencyOffMinutes: Int,
        val volumeRampSeconds: Int,
        val routineName: String,
        val steps: List<BackupStep>,
    )

    data class BackupStep(val type: String, val paramsJson: String?)

    fun encode(alarms: List<BackupAlarm>): String = buildString {
        append("{\"version\":").append(VERSION).append(",\"alarms\":[")
        alarms.forEachIndexed { i, a ->
            if (i > 0) append(',')
            append('{')
            field("hour", a.hour); append(',')
            field("minute", a.minute); append(',')
            field("daysMask", a.daysMask); append(',')
            field("label", a.label); append(',')
            if (a.toneUri != null) { field("toneUri", a.toneUri); append(',') }
            field("enabled", a.enabled); append(',')
            field("emergencyOffMinutes", a.emergencyOffMinutes); append(',')
            field("volumeRampSeconds", a.volumeRampSeconds); append(',')
            field("routineName", a.routineName); append(',')
            append("\"steps\":[")
            a.steps.forEachIndexed { j, s ->
                if (j > 0) append(',')
                append('{'); field("type", s.type)
                if (s.paramsJson != null) { append(','); field("paramsJson", s.paramsJson) }
                append('}')
            }
            append("]}")
        }
        append("]}")
    }

    fun decode(json: String): List<BackupAlarm> {
        val root = JsonParser.parse(json) as? Map<*, *>
            ?: throw BackupFormatException("root must be a JSON object")
        val version = (root["version"] as? Number)?.toInt()
            ?: throw BackupFormatException("missing version")
        if (version < MIN_VERSION || version > VERSION) {
            throw BackupFormatException("unsupported backup version $version")
        }
        val list = root["alarms"] as? List<*> ?: emptyList<Any>()
        return list.map { item ->
            val m = item as? Map<*, *> ?: throw BackupFormatException("alarm entry must be object")
            BackupAlarm(
                hour = (m["hour"] as? Number)?.toInt() ?: 8,
                minute = (m["minute"] as? Number)?.toInt() ?: 0,
                daysMask = (m["daysMask"] as? Number)?.toInt() ?: 0x7F,
                label = m["label"] as? String ?: "Alarm",
                toneUri = m["toneUri"] as? String,
                enabled = m["enabled"] as? Boolean ?: false,
                emergencyOffMinutes = (m["emergencyOffMinutes"] as? Number)?.toInt() ?: 10,
                volumeRampSeconds = (m["volumeRampSeconds"] as? Number)?.toInt() ?: 30,
                routineName = m["routineName"] as? String ?: "Wake up",
                steps = (m["steps"] as? List<*>)?.mapNotNull { s ->
                    val sm = s as? Map<*, *> ?: return@mapNotNull null
                    val type = sm["type"] as? String ?: return@mapNotNull null
                    BackupStep(type, sm["paramsJson"] as? String)
                } ?: emptyList(),
            )
        }
    }

    class BackupFormatException(message: String) : Exception(message)

    private fun StringBuilder.field(name: String, value: String) {
        append('"').append(name).append("\":\""); escape(value); append('"')
    }
    private fun StringBuilder.field(name: String, value: Int) {
        append('"').append(name).append("\":").append(value)
    }
    private fun StringBuilder.field(name: String, value: Boolean) {
        append('"').append(name).append("\":").append(value)
    }
    private fun StringBuilder.escape(s: String) {
        for (c in s) when (c) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(c)
        }
    }

    /** Minimal recursive-descent JSON parser — objects, arrays, strings, numbers, bools, null. */
    private object JsonParser {
        fun parse(text: String): Any? = Cursor(text).run { value().also { skipWs(); if (!eof) fail("trailing data") } }

        private class Cursor(val s: String) {
            var i = 0
            val eof get() = i >= s.length
            fun fail(msg: String): Nothing = throw BackupFormatException("$msg at offset $i")
            fun skipWs() { while (!eof && s[i].isWhitespace()) i++ }
            fun expect(c: Char) { skipWs(); if (eof || s[i] != c) fail("expected '$c'"); i++ }

            fun value(): Any? {
                skipWs()
                if (eof) fail("unexpected end")
                return when (s[i]) {
                    '{' -> obj()
                    '[' -> arr()
                    '"' -> str()
                    't' -> { lit("true"); true }
                    'f' -> { lit("false"); false }
                    'n' -> { lit("null"); null }
                    else -> num()
                }
            }

            private fun lit(word: String) { if (!s.startsWith(word, i)) fail("bad literal"); i += word.length }

            private fun obj(): Map<String, Any?> {
                expect('{'); val m = LinkedHashMap<String, Any?>(); skipWs()
                if (!eof && s[i] == '}') { i++; return m }
                while (true) {
                    skipWs(); val k = str(); expect(':'); m[k] = value(); skipWs()
                    when {
                        eof -> fail("unterminated object")
                        s[i] == ',' -> i++
                        s[i] == '}' -> { i++; return m }
                        else -> fail("expected ',' or '}'")
                    }
                }
            }

            private fun arr(): List<Any?> {
                expect('['); val l = ArrayList<Any?>(); skipWs()
                if (!eof && s[i] == ']') { i++; return l }
                while (true) {
                    l.add(value()); skipWs()
                    when {
                        eof -> fail("unterminated array")
                        s[i] == ',' -> i++
                        s[i] == ']' -> { i++; return l }
                        else -> fail("expected ',' or ']'")
                    }
                }
            }

            private fun str(): String {
                skipWs(); if (eof || s[i] != '"') fail("expected string"); i++
                val b = StringBuilder()
                while (!eof && s[i] != '"') {
                    if (s[i] == '\\') {
                        i++; if (eof) fail("bad escape")
                        b.append(when (s[i]) { 'n' -> '\n'; 't' -> '\t'; 'r' -> '\r'; 'u' -> { if (i + 4 >= s.length) fail("bad \\u"); val h = s.substring(i + 1, i + 5); i += 4; h.toInt(16).toChar() }; else -> s[i] })
                        i++
                    } else { b.append(s[i]); i++ }
                }
                if (eof) fail("unterminated string"); i++
                return b.toString()
            }

            private fun num(): Number {
                skipWs(); val start = i
                while (!eof && s[i] in "-+0123456789.eE") i++
                if (i == start) fail("expected value")
                val t = s.substring(start, i)
                return t.toLongOrNull() ?: t.toDoubleOrNull() ?: fail("bad number '$t'")
            }
        }
    }
}
