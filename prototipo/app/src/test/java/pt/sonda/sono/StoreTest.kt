package pt.sonda.sono

import java.io.ByteArrayOutputStream
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoreTest {
    private fun session(seconds: Int = 0, source: String = "fixture") =
        JSONObject().put("source",source).put("id","sample")
            .put("end","2026-12-28T07:00:0${seconds}Z")
    private fun attempt(n: Int) = JSONObject().put("observedAt","2026-12-28T08:00:0${n}Z")
    private fun runTest(block: LocalStore.() -> Unit) {
        LocalStore(RuntimeEnvironment.getApplication()).use { db ->
            db.clear()
            db.block()
        }
    }
    @Test fun repeatedAndModified() = runTest {
        record(attempt(0),listOf(session()))
        record(attempt(1),listOf(session()))
        record(attempt(2),listOf(session(1)))
        val out = ByteArrayOutputStream()
        export(out)
        val root = JSONObject(out.toString("UTF-8"))
        assertEquals(2,root.getJSONArray("versions").length())
        val history = root.getJSONArray("attempts")
        assertEquals(3,history.length())
        assertEquals(0,history.getJSONObject(1).getInt("new"))
        assertEquals(1,history.getJSONObject(2).getInt("updated"))
        val latest = snapshot().sessions.single()
        assertEquals(2,latest.getInt("revision"))
        assertEquals(attempt(0).getString("observedAt"),latest.getString("recordFirstSeenAt"))
    }
    @Test fun neverReuseOldVersionAfterCorrection() = runTest {
        record(attempt(0),listOf(session()))
        record(attempt(1),listOf(session(1)))
        record(attempt(2),listOf(session()))
        assertEquals(3,snapshot().sessions.single().getInt("revision"))
    }
    @Test fun distinctSourcesRetained() = runTest {
        record(attempt(0),listOf(session(),session(source = "another")))
        assertEquals(2,snapshot().sessions.size)
    }
    @Test fun noStaleResultsAfterFailure() = runTest {
        record(attempt(0),listOf(session()))
        record(attempt(1).put("result","error"),emptyList())
        assertTrue(snapshot().sessions.isEmpty())
        assertEquals(2,snapshot().attempts.size)
    }
    @Test fun eraseRemovesHistoryAndNotes() = runTest {
        record(attempt(0),listOf(session()))
        addEvent("Test")
        assertEquals("Test",snapshot().events.first().getString("description"))
        clear()
        assertEquals(Snapshot(),snapshot())
    }
}
