package pt.sonda.sono

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId

data class Snapshot(val attempts: List<JSONObject> = emptyList(),
                    val sessions: List<JSONObject> = emptyList(),
                    val events: List<JSONObject> = emptyList(),
                    val trial: TrialLog = TrialLog())

// Each successful observation links to the versions seen then, including unchanged ones.
// Failed or empty reads do not delete earlier observations.
class LocalStore(ctx: Context) : SQLiteOpenHelper(ctx, "observations.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE versions (seq INTEGER PRIMARY KEY, source TEXT, uid TEXT, body TEXT, firstSeen TEXT, revision INTEGER)")
        db.execSQL("CREATE INDEX record_id ON versions(source,uid,seq)")
        db.execSQL("CREATE TABLE attempts (seq INTEGER PRIMARY KEY, body TEXT)")
        db.execSQL("CREATE TABLE events (seq INTEGER PRIMARY KEY, body TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Unknown database version")

    private fun version(row: JSONObject, seen: String): Pair<Long,Int> {
        val db = writableDatabase
        val source = row.getString("source")
        val uid = row.getString("id")
        val body = row.toString()
        var revision = 1
        db.rawQuery("SELECT seq,body,revision FROM versions WHERE source=? AND uid=? ORDER BY seq DESC LIMIT 1",
            arrayOf(source, uid)).use {
            if (it.moveToFirst()) {
                if (body == it.getString(1)) return it.getLong(0) to 0
                revision = it.getInt(2) + 1
            }
        }
        val seq = db.compileStatement("INSERT INTO versions(source,uid,body,firstSeen,revision) VALUES(?,?,?,?,?)").use {
            it.bindString(1, source); it.bindString(2, uid); it.bindString(3, body)
            it.bindString(4, seen); it.bindLong(5, revision.toLong()); it.executeInsert()
        }
        return seq to revision
    }

    private fun transaction(block: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            block(db)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun record(attempt: JSONObject, rows: List<JSONObject>) = transaction { db ->
        val refs = JSONArray()
        var fresh = 0
        var changed = 0
        for (row in rows) {
            val (key, rev) = version(row, attempt.getString("observedAt"))
            refs.put(key)
            if (rev == 1) fresh++ else if (rev > 1) changed++
        }
        attempt.put("versionRefs",refs).put("new",fresh).put("updated",changed).put("count",rows.size)
        db.execSQL("INSERT INTO attempts(body) VALUES(?)", arrayOf(attempt.toString()))
    }

    fun addEvent(description: String, kind: String = "note", night: Night? = null,
                 fields: JSONObject? = null) {
        val item = JSONObject().put("at",Instant.now().toString()).put("description",description)
            .put("zone",ZoneId.systemDefault().id)
        item.put("kind",kind)
        if (night != null) item.put("night",night.date.toString()).put("scenario",night.scenario.name)
        if (fields != null) item.put("fields",fields)
        writableDatabase.execSQL("INSERT INTO events(body) VALUES(?)",arrayOf(item.toString()))
    }
    fun clear() = transaction { db ->
        for (table in listOf("versions","attempts","events")) db.delete(table,null,null)
    }

    private fun rows(sql: String): List<JSONObject> = readableDatabase.rawQuery(sql,null).use { c ->
        buildList {
            while (c.moveToNext()) {
                val row = JSONObject(c.getString(0))
                if (c.columnCount > 1) row.put("ref",c.getLong(1)).put("firstSeenAt",c.getString(2))
                    .put("revision",c.getInt(3)).put("recordFirstSeenAt",c.getString(4))
                add(row)
            }
        }
    }

    private val versions = """SELECT v.body,v.seq,v.firstSeen,v.revision,
        (SELECT x.firstSeen FROM versions x WHERE x.uid=v.uid AND x.source=v.source ORDER BY x.seq LIMIT 1)
        FROM versions v"""

    fun snapshot(): Snapshot {
        val history = rows("SELECT body FROM attempts ORDER BY seq")
        val attempts = history.takeLast(100).asReversed()
        val refs = attempts.firstOrNull()?.getJSONArray("versionRefs")
        val sessions = if (refs == null || refs.length()==0) emptyList() else {
            val ids = (0 until refs.length()).joinToString(",") { refs.getLong(it).toString() }
            rows("$versions WHERE v.seq IN ($ids)").sortedByDescending { Instant.parse(it.getString("end")) }
        }
        val events = rows("SELECT body FROM events ORDER BY seq")
        return Snapshot(attempts, sessions, events.takeLast(50).asReversed(),
            TrialLog(history, rows("$versions ORDER BY v.seq"), events))
    }
    fun export(out: OutputStream) {
        val now = Instant.now()
        val log = TrialLog(rows("SELECT body FROM attempts ORDER BY seq"),
            rows("$versions ORDER BY v.seq"),rows("SELECT body FROM events ORDER BY seq"))
        val payload = JSONObject().put("schema",1).put("appVersion",BuildConfig.VERSION_NAME)
            .put("plan", JSONObject().put("firstNight",firstNight.toString()).put("zone",trialZone.id)
                .put("cutoffs",JSONArray(listOf(9,13,18))).put("source",miSource)
                .put("scenarios",JSONArray((1..14).map { Night(it).scenario.name })))
            .put("androidApi",Build.VERSION.SDK_INT).put("phone",Build.MODEL)
            .put("exportedAt",now.toString()).put("nightlyReport",log.report(now))
            .put("attempts",JSONArray(log.attempts))
            .put("versions",JSONArray(log.versions))
            .put("events",JSONArray(log.events))
        out.bufferedWriter().use { it.write(payload.toString(2)) }
    }
}
