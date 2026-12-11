package com.amuka.alarm.feature.missions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MissionParamsTest {

    @Test
    fun `parses flat json scalars`() {
        val p = MissionParams.parse("""{"problems":3,"difficulty":"hard","hard":true,"x":null}""")
        assertEquals(3, p.int("problems", 0))
        assertEquals("hard", p.str("difficulty", ""))
        assertEquals(true, p.values["hard"])
        assertNull(p.values["x"])
    }

    @Test
    fun `blank or null yields empty params`() {
        assertEquals(5, MissionParams.parse(null).int("a", 5))
        assertEquals(5, MissionParams.parse("").int("a", 5))
        assertEquals(5, MissionParams.parse("{}").int("a", 5))
    }

    @Test
    fun `defaults apply for missing keys`() {
        val p = MissionParams.parse("""{"steps":40}""")
        assertEquals(40, p.int("steps", 30))
        assertEquals(300, p.int("timeoutSec", 300))
    }
}
