package pt.sonda.sono

import java.time.*
import java.time.format.DateTimeFormatter
import org.json.JSONObject
import org.json.JSONArray

val trialZone: ZoneId = ZoneId.of("Europe/Lisbon")
val firstNight: LocalDate = LocalDate.of(2026, 12, 29)
const val miSource = "com.xiaomi.wearable"
val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
val dayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")
fun clock(time: Instant) = clockFormat.format(time.atZone(trialZone))

enum class Scenario(val title: String, val evening: String, val morning: String) {
    NORMAL("Utilização habitual", "Mantém a Internet e o Bluetooth ligados. Evita abrir o Mi Fitness.",
        "Até às 09h00, não abras o Mi Fitness nem uses Ler agora. Às 09h05, consulta o histórico. Se faltar a sessão, lê manualmente e repete 30 min depois se necessário. Só abre o Mi Fitness a partir das 11h00."),
    OPEN("Abertura ao acordar", "Mantém a Internet e o Bluetooth ligados.",
        "Ao acordar, regista a abertura e abre logo o Mi Fitness. Deixa a Sonda trabalhar sem leituras manuais até às 11h00 ou até passar uma hora após acordares, se for mais tarde."),
    OFFLINE("Sem Internet", "Mantém o Bluetooth ligado. Desliga Wi-Fi e dados móveis. Regista a mudança.",
        "Sem Internet, consulta o histórico e usa Ler agora. Regista a reposição da Internet. Repete a leitura aos 15 e 30 min. Só depois abre o Mi Fitness."),
    BLUETOOTH("Sem Bluetooth", "Mantém a Internet ligada. Desliga o Bluetooth e regista a mudança.",
        "Usa Ler agora antes de repor o Bluetooth. Regista a reposição e repete aos 5, 15, 30 e 60 min. Só depois abre o Mi Fitness.")
}

data class Night(val index: Int) {
    init { require(index in 1..14) }
    val date: LocalDate = firstNight.plusDays(index - 1L)
    val wake: LocalDate = date.plusDays(1)
    val scenario = when (index) {
        6, 7 -> Scenario.OPEN
        8 -> Scenario.OFFLINE
        9 -> Scenario.BLUETOOTH
        else -> Scenario.NORMAL
    }
    fun cutoff(h: Int): Instant = wake.atTime(h, 0).atZone(trialZone).toInstant()
    fun label() = "${dayFormat.format(date)} → ${dayFormat.format(wake)}"
    companion object {
        fun current(now: ZonedDateTime = ZonedDateTime.now(trialZone)): Int {
            val day = if (now.hour >= 19) now.toLocalDate() else now.toLocalDate().minusDays(1)
            return (day.toEpochDay() - firstNight.toEpochDay() + 1L).toInt().coerceIn(1,14)
        }
    }
}

data class Hit(val at: Instant, val auto: Boolean, val ref: Long, val end: Instant) {
    fun delay(): String {
        val s = Duration.between(end, at).seconds
        return "${s/3600} h ${s/60%60} min ${s%60} s"
    }
}

data class Candidate(val id: String, val start: Instant, val end: Instant, val hits: List<Hit>)
data class Evaluation(val hour: Int, val status: String, val assisted: Boolean, val code: String = "–")
data class TrialLog(val attempts: List<JSONObject> = emptyList(),
                    val versions: List<JSONObject> = emptyList(),
                    val events: List<JSONObject> = emptyList()) {
    // Match by source and record identity. A revision must never move a later
    // observation back in time. Keep every observed version in the raw log.
    fun candidates(night: Night): List<Candidate> {
        val eligible = versions.filter {
            it.optString("source") == miSource && it.optLong("durationMs") > 0 &&
                Instant.parse(it.getString("end")).atZone(trialZone).toLocalDate() == night.wake &&
                Instant.parse(it.getString("start")) < Instant.parse(it.getString("end"))
        }.associateBy { it.getLong("ref") }
        val found = mutableMapOf<String, MutableList<Hit>>()
        for (a in attempts) {
            if (a.optString("result") != "ok") continue
            val refs = a.getJSONArray("versionRefs")
            for (i in 0 until refs.length()) {
                val r = eligible[refs.getLong(i)] ?: continue
                val at = Instant.parse(a.getString("observedAt"))
                val end = Instant.parse(r.getString("end"))
                if (at < end) continue
                found.getOrPut(r.getString("id")) { mutableListOf() }
                    .add(Hit(at, a.getString("mode") == "periodic", refs.getLong(i), end))
            }
        }
        return found.map { (id, hits) ->
            val sorted = hits.sortedBy { it.at }
            val row = eligible.getValue(sorted.last().ref)
            Candidate(id, Instant.parse(row.getString("start")), sorted.last().end, sorted)
        }.sortedBy { it.start }
    }

    fun evaluate(night: Night, c: Candidate?, hour: Int, now: Instant): Evaluation {
        val limit = night.cutoff(hour)
        if (now < limit) return Evaluation(hour, "Por avaliar", false)
        val window = night.cutoff(0)
        val hits = c?.hits.orEmpty().filter { it.at <= limit }
        val firstAuto = hits.firstOrNull { it.auto }
        val autoAttempts = attempts.filter {
            it.optString("mode") == "periodic" &&
                Instant.parse(it.getString("observedAt")) in window..limit
        }
        val before = firstAuto?.at ?: limit
        val opened = events.any {
            it.optString("kind") == "mi_open" && Instant.parse(it.getString("at")) in window..before
        }
        // Even a manual query that returned no session is an intervention.
        val assisted = opened || attempts.any {
            it.optString("mode") == "manual" && Instant.parse(it.getString("observedAt")) in window..before
        }
        val (code, status) = when {
            firstAuto != null -> (if (assisted) "I" else "A") to ("Automática " + clock(firstAuto.at))
            hits.isNotEmpty() -> "M" to "Só manual"
            c != null && c.hits.first().end > limit -> "C" to "Sessão terminou mais tarde"
            autoAttempts.isEmpty() -> "C" to "Sem consulta automática"
            autoAttempts.none { it.optString("result") in listOf("ok", "empty") } -> "R" to "Erro ou falta de acesso"
            c == null -> "R" to "Sem sessão confirmada"
            autoAttempts.none { Instant.parse(it.getString("requestedAt")) >= c.hits.first().end } ->
                "C" to "Sem consulta após o fim"
            autoAttempts.none { Instant.parse(it.getString("requestedAt")) >= c.hits.first().end &&
                it.optString("result") in listOf("ok","empty") } -> "R" to "Falha após o fim"
            else -> "F" to "Sessão não lida a tempo"
        }
        return Evaluation(hour, status, assisted, code)
    }

    fun choice(n: Night): String? = forNight(n).lastOrNull { it.optString("kind") == "selection" }
        ?.optJSONObject("fields")?.optString("id")

    fun report(now: Instant): JSONArray = JSONArray().apply {
        for (index in 1..14) {
            val n = Night(index)
            val chosen = choice(n)
            val c = candidates(n).find { it.id == chosen }
            val points = JSONArray()
            for (hour in listOf(9,13,18)) {
                val p = evaluate(n,c,hour,now)
                points.put(JSONObject().put("hour",hour).put("code",p.code)
                    .put("status",p.status).put("intervention",p.assisted))
            }
            put(JSONObject().put("night",n.date.toString()).put("scenario",n.scenario.name)
                .put("selected",c != null).put("points",points)
                .put("firstPeriodicAt",c?.hits?.firstOrNull { it.auto }?.at?.toString() ?: JSONObject.NULL)
                .put("firstManualAt",c?.hits?.firstOrNull { !it.auto }?.at?.toString() ?: JSONObject.NULL))
        }
    }

    fun forNight(n: Night) = events.filter { it.optString("night") == n.date.toString() }
}

fun validDiary(times: List<String>): Boolean {
    if (times.size != 4 || times.any { !Regex("([01][0-9]|2[0-3]):[0-5][0-9]").matches(it) }) return false
    val minutes = times.map { LocalTime.parse(it).toSecondOfDay()/60 }
    val elapsed = minutes.zipWithNext().sumOf { (a,b) -> (b-a+1440)%1440 }
    return elapsed in 1 until 1440
}
