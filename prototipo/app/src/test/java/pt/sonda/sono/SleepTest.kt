package pt.sonda.sono

import java.time.Duration
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class SleepTest {
    private val start = Instant.parse("2026-12-28T23:00:00Z")
    private val end = start.plusSeconds(8*3600)
    private fun part(from: Long,to: Long,k: Kind) = Segment(start.plusSeconds(60*from),start.plusSeconds(60*to),k)
    private fun summary(vararg s: Segment) = summarise(start,end,s.toList())

    @Test fun noStagesIsNotZeroSleep() {
        val x = summary()
        assertEquals(Duration.ofHours(8),x.duration)
        assertNull(x.asleep)
        assertNotNull(x.issue)
    }
    @Test fun crossingMidnightWithUnsortedStages() {
        val x = summary(part(270,480,Kind.REM),part(0,240,Kind.LIGHT),part(240,270,Kind.AWAKE))
        assertEquals(450L,x.asleep!!.toMinutes())
        assertEquals(30L,x.byKind[Kind.AWAKE]!!.toMinutes())
    }
    @Test fun gapIsNotSleep() {
        assertNull(summary(part(0,5,Kind.DEEP),part(6,480,Kind.LIGHT)).asleep)
    }
    @Test fun overlapsExcludeTotals() {
        assertTrue(summary(part(0,45,Kind.REM),part(40,480,Kind.LIGHT)).byKind.isEmpty())
    }
    @Test fun unknownNotAssumedAwake() {
        assertNull(summary(part(0,480,Kind.UNKNOWN)).asleep)
    }
    @Test fun awakeAndOutOfBedAreExcluded() {
        val x = summary(part(0,20,Kind.IN_BED),part(20,40,Kind.OUT),part(40,480,Kind.ASLEEP))
        assertEquals("7 h 20 min",x.asleep!!.pretty())
    }
    @Test fun incompleteEdges() {
        assertNull(summary(part(1,480,Kind.LIGHT)).asleep)
        assertNull(summary(part(0,479,Kind.LIGHT)).asleep)
    }
    @Test fun duplicatedPhaseIsNotAdded() {
        val first = part(0,480,Kind.DEEP)
        assertNull(summary(first,first).asleep)
    }
    @Test fun separateEpisodesAreSummed() {
        val x = summary(part(0,60,Kind.LIGHT),part(60,300,Kind.DEEP),part(300,480,Kind.LIGHT))
        assertEquals(Duration.ofHours(4),x.byKind[Kind.LIGHT])
        assertEquals(Duration.ofHours(8),x.asleep)
    }
    @Test fun actualTimeAtClockChange() {
        val a = Instant.parse("2026-10-25T00:00:00+01:00")
        val b = Instant.parse("2026-10-25T08:00:00Z")
        assertEquals(9L,summarise(a,b,emptyList()).duration.toHours())
    }
}
