package pt.sonda.sono

import java.time.*
import org.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrialTest {
    private val n = Night(1)
    private fun row(ref: Int = 1, source: String = miSource, id: String = "r") =
        JSONObject().put("source",source).put("id",id).put("ref",ref)
            .put("start",n.cutoff(1).toString()).put("end",n.cutoff(8).toString())
            .put("durationMs",25200000L)
    private fun read(time: Instant, auto: Boolean = true, ref: Int = 1) =
        JSONObject().put("requestedAt",time.toString()).put("observedAt",time.toString())
            .put("result","ok").put("mode",if(auto) "periodic" else "manual")
            .put("versionRefs",JSONArray(listOf(ref)))
    private fun TrialLog.atNine() = evaluate(n,candidates(n).single(),9,n.cutoff(18))
    @Test fun calendar() {
        assertEquals("2027-01-12",Night(14).wake.toString())
        assertEquals(10,(1..14).count { Night(it).scenario == Scenario.NORMAL })
        assertEquals(8,Night.current(n.cutoff(1).plus(Duration.ofDays(7)).atZone(trialZone)))
        assertEquals(2,Night.current(n.cutoff(19).atZone(trialZone)))
    }
    @Test fun midnightAndInvalidClocks() {
        assertTrue(validDiary(listOf("23:55","00:05","07:00","07:40")))
        assertFalse(validDiary(listOf("23:55","00:05","07:00","06:40")))
        assertFalse(validDiary(listOf("24:00","00:05","07:00","07:40")))
    }
    @Test fun exactCutoffAndFuture() {
        val log = TrialLog(listOf(read(n.cutoff(9))),listOf(row()))
        assertTrue(log.atNine().status.startsWith("Automática"))
        assertEquals("Por avaliar",log.evaluate(n,null,9,n.cutoff(8)).status)
    }
    @Test fun manualThenLateAutomatic() {
        val log = TrialLog(listOf(read(n.cutoff(8).plusSeconds(120),false),read(n.cutoff(9).plusNanos(1))),listOf(row()))
        assertEquals("Só manual",log.atNine().status)
        val later = log.evaluate(n,log.candidates(n).single(),13,n.cutoff(13))
        assertTrue(later.status.startsWith("Automática"))
        assertTrue(later.assisted)
    }
    @Test fun wrongSourcePreviousDayAndOtherRecords() {
        val old = row(3).put("end",n.cutoff(8).minusSeconds(86400).toString()).put("start",n.cutoff(1).minusSeconds(86400).toString())
        val log = TrialLog(listOf(read(n.cutoff(9),ref=2),read(n.cutoff(9),ref=3),read(n.cutoff(10))),
            listOf(row(),row(2,"another"),old))
        assertEquals("Sessão não lida a tempo",log.atNine().status)
    }
    @Test fun noBackgroundCheckIsNotAnEmptySession() {
        val log = TrialLog(listOf(read(n.cutoff(10))),listOf(row()))
        assertEquals("Sem consulta automática",log.atNine().status)
        val failure = read(n.cutoff(9)).put("result","permission")
        assertEquals("Erro ou falta de acesso",log.copy(attempts=log.attempts+failure).atNine().status)
    }
    @Test fun revisionAndSeparateNap() {
        val log = TrialLog(listOf(read(n.cutoff(9)),read(n.cutoff(10),ref=2),read(n.cutoff(16),ref=3)),
            listOf(row(),row(2),row(3,id="nap")))
        assertEquals(listOf(2,1),log.candidates(n).map { it.hits.size })
        assertTrue(log.evaluate(n,log.candidates(n).first(),9,n.cutoff(10)).status.startsWith("Automática"))
    }
    @Test fun interventionRecorded() {
        val log = TrialLog(listOf(read(n.cutoff(9))),listOf(row()),
            listOf(JSONObject().put("kind","mi_open").put("at",n.cutoff(8).toString())))
        assertTrue(log.atNine().assisted)
    }
    @Test fun laterOpeningCannotChangeEarlierObservation() {
        val log = TrialLog(listOf(read(n.cutoff(9))),listOf(row()), listOf(
            JSONObject().put("kind","mi_open").put("at",n.cutoff(11).toString()),
            JSONObject().put("kind","selection").put("night",n.date.toString())
                .put("fields",JSONObject().put("id","r"))))
        val report = log.report(n.cutoff(14)).getJSONObject(0)
        val points = report.getJSONArray("points")
        assertTrue(report.getBoolean("selected"))
        assertEquals("A",points.getJSONObject(0).getString("code"))
        assertEquals("A",points.getJSONObject(1).getString("code"))
        assertEquals("–",points.getJSONObject(2).getString("code"))
        assertTrue(report.isNull("firstManualAt"))
    }
    @Test fun evenEmptyManualBeforeAutomaticIsFlagged() {
        val early = read(n.cutoff(8),false).put("result","empty").put("versionRefs",JSONArray())
        val log = TrialLog(listOf(early,read(n.cutoff(9))),listOf(row()))
        assertEquals("I",log.atNine().code)
    }
    @Test fun originalDatabaseAndFullHistory() {
        val ctx = RuntimeEnvironment.getApplication()
        LocalStore(ctx).use { db ->
            db.clear()
            db.record(read(n.cutoff(9)), listOf(row()))
            db.writableDatabase.execSQL("INSERT INTO events(body) VALUES(?)",
                arrayOf("""{"at":"2026-12-29T01:00:00Z","description":"old"}"""))
        }
        LocalStore(ctx).use { db ->
            repeat(101) { db.record(read(n.cutoff(11).plusSeconds(it.toLong())),emptyList()) }
            db.addEvent("new","diary",n,JSONObject().put("bed","23:55"))
            val s = db.snapshot()
            assertEquals(100,s.attempts.size)
            assertTrue(s.trial.atNine().status.startsWith("Automática"))
            val out = ByteArrayOutputStream()
            db.export(out)
            val payload = JSONObject(out.toString("UTF-8"))
            assertEquals("0.2.0",payload.getString("appVersion"))
            assertEquals(102,payload.getJSONArray("attempts").length())
            assertEquals("old",payload.getJSONArray("events").getJSONObject(0).getString("description"))
            assertEquals(1,s.trial.forNight(n).size)
            assertEquals(14,payload.getJSONObject("plan").getJSONArray("scenarios").length())
            db.clear()
            assertEquals(Snapshot(),db.snapshot())
        }
    }
}
