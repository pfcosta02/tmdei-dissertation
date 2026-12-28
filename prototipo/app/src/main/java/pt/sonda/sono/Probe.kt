package pt.sonda.sono

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord as Session
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.work.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

val sleepPermission = HealthPermission.getReadPermission(Session::class)
const val backgroundPermission = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
const val periodMinutes = 30L
data class Access(val status: Int = -1, val canRead: Boolean = false,
                  val supported: Boolean = false, val background: Boolean = false)

suspend fun access(ctx: Context): Access {
    val status = HealthConnectClient.getSdkStatus(ctx)
    if (status != HealthConnectClient.SDK_AVAILABLE) return Access(status)
    val client = HealthConnectClient.getOrCreate(ctx)
    val permissions = client.permissionController.getGrantedPermissions()
    val supported = client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
        HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    return Access(status, sleepPermission in permissions, supported, supported && backgroundPermission in permissions)
}

private fun kind(code: Int) = when (code) {
    Session.STAGE_TYPE_SLEEPING -> Kind.ASLEEP
    Session.STAGE_TYPE_LIGHT -> Kind.LIGHT
    Session.STAGE_TYPE_DEEP -> Kind.DEEP
    Session.STAGE_TYPE_REM -> Kind.REM
    Session.STAGE_TYPE_AWAKE -> Kind.AWAKE
    Session.STAGE_TYPE_AWAKE_IN_BED -> Kind.IN_BED
    Session.STAGE_TYPE_OUT_OF_BED -> Kind.OUT
    else -> Kind.UNKNOWN
}

private fun Session.toRow(): JSONObject {
    val ordered = stages.sortedBy { it.startTime }
    val summary = summarise(startTime, endTime, ordered.map { Segment(it.startTime, it.endTime, kind(it.stage)) })
    val parts = JSONArray()
    ordered.forEach {
        parts.put(JSONObject().put("start",it.startTime.toString()).put("end",it.endTime.toString())
            .put("kind",kind(it.stage).name).put("code",it.stage))
    }
    return JSONObject().apply {
        put("source",metadata.dataOrigin.packageName)
        put("id",metadata.id)
        put("modifiedAt",metadata.lastModifiedTime.toString())
        put("clientVersion",metadata.clientRecordVersion)
        put("recordingMethod",metadata.recordingMethod)
        put("model",metadata.device?.model ?: JSONObject.NULL)
        put("manufacturer",metadata.device?.manufacturer ?: JSONObject.NULL)
        put("start",startTime.toString()); put("end",endTime.toString())
        put("startOffset",startZoneOffset?.toString() ?: JSONObject.NULL)
        put("endOffset",endZoneOffset?.toString() ?: JSONObject.NULL)
        put("durationMs",summary.duration.toMillis())
        put("asleepMs",summary.asleep?.toMillis() ?: JSONObject.NULL)
        put("qualityNote",summary.issue ?: JSONObject.NULL)
        put("stages",parts)
        put("totalsMs",JSONObject().apply { summary.byKind.forEach { (k,d) -> put(k.name,d.toMillis()) } })
    }
}

object Probe {
    private const val name = "sleep-probe-periodic"
    private val lock = Mutex()
    private fun prefs(c: Context) = c.getSharedPreferences("schedule", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("enabled",false)
    suspend fun <T> store(c: Context, task: (LocalStore) -> T): T = withContext(Dispatchers.IO) {
        lock.withLock { LocalStore(c).use(task) }
    }
    suspend fun schedule(c: Context, enable: Boolean) = withContext(Dispatchers.IO) {
        lock.withLock {
            val wm = WorkManager.getInstance(c)
            if (enable) {
                val request = PeriodicWorkRequestBuilder<SleepWorker>(periodMinutes, TimeUnit.MINUTES)
                    .setInitialDelay(periodMinutes,TimeUnit.MINUTES).build()
                wm.enqueueUniquePeriodicWork(name,ExistingPeriodicWorkPolicy.UPDATE,request).result.get()
            } else wm.cancelUniqueWork(name).result.get()
            check(prefs(c).edit().putBoolean("enabled",enable).commit())
        }
    }

    suspend fun scan(c: Context, auto: Boolean) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (auto && !enabled(c)) return@withLock
            val end = Instant.now()
            val start = end.minus(Duration.ofHours(72))
            val log = JSONObject().put("requestedAt",end.toString()).put("windowStart",start.toString())
                .put("mode",if(auto) "periodic" else "manual").put("zone",ZoneId.systemDefault().id)
                .put("intervalMinutes",if(auto) periodMinutes else JSONObject.NULL)
            var rows = emptyList<JSONObject>()
            val result = try {
                val a = access(c)
                log.put("sleepPermission",a.canRead).put("backgroundPermission",a.background)
                when {
                    a.status != HealthConnectClient.SDK_AVAILABLE -> "unavailable"
                    !a.canRead || (auto && !a.background) -> "permission"
                    else -> {
                        val client = HealthConnectClient.getOrCreate(c)
                        val records = mutableListOf<Session>()
                        var token: String? = null
                        do {
                            val page = client.readRecords(ReadRecordsRequest<Session>(
                                timeRangeFilter = TimeRangeFilter.between(start,end), pageToken = token))
                            records.addAll(page.records)
                            token = page.pageToken
                        } while (token != null)
                        rows = records.distinctBy { it.metadata.dataOrigin.packageName to it.metadata.id }
                            .sortedByDescending { it.endTime }.map { it.toRow() }
                        if (rows.isEmpty()) "empty" else "ok"
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: SecurityException) { "permission" }
            catch (e: Exception) { log.put("errorType",e.javaClass.simpleName); "error" }
            log.put("observedAt",Instant.now().toString()).put("result",result)
            LocalStore(c).use { it.record(log,rows) }
        }
    }
}

class SleepWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx,params) {
    override suspend fun doWork(): Result = try {
        Probe.scan(applicationContext,true)
        Result.success()
    } catch (e: CancellationException) { throw e }
    catch (e: Exception) { Result.retry() }
}
