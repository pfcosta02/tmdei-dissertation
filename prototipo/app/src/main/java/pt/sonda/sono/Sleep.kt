package pt.sonda.sono

import java.time.Duration
import java.time.Instant

// Canonical stage names are independent of Health Connect's integer codes.
enum class Kind(val label: String) {
    LIGHT("Leve"), DEEP("Profundo"), REM("REM"), ASLEEP("Sono sem fase"),
    AWAKE("Acordado"), IN_BED("Acordado na cama"), OUT("Fora da cama"),
    UNKNOWN("Desconhecido")
}

data class Segment(val from: Instant, val to: Instant, val kind: Kind)
data class Summary(val duration: Duration, val asleep: Duration?,
                   val byKind: Map<Kind, Duration>, val issue: String?)

fun summarise(start: Instant, end: Instant, stages: List<Segment>): Summary {
    require(end > start)
    val total = Duration.between(start, end)
    val totals = linkedMapOf<Kind, Duration>()
    var cursor = start
    var gap = false
    for (s in stages.sortedBy { it.from }) {
        if (s.from < cursor || s.to > end || s.to <= s.from)
            return Summary(total, null, emptyMap(), "Fases sobrepostas ou fora da sessão")
        if (cursor != s.from) gap = true
        totals[s.kind] = (totals[s.kind] ?: Duration.ZERO) + Duration.between(s.from, s.to)
        cursor = s.to
    }
    val issue = when {
        stages.isEmpty() -> "A origem não enviou fases"
        gap || cursor != end -> "Fases com intervalos em falta"
        Kind.UNKNOWN in totals -> "Há fases desconhecidas"
        else -> null
    }
    val asleep = if (issue == null)
        listOf(Kind.LIGHT, Kind.DEEP, Kind.REM, Kind.ASLEEP)
            .fold(Duration.ZERO) { duration, kind -> duration + (totals[kind] ?: Duration.ZERO) }
        else null
    return Summary(total, asleep, totals, issue)
}

fun Duration.pretty(): String {
    if (isNegative) return "Relógio inconsistente"
    val min = toMinutes()
    if (min == 0L && !isZero) return "< 1 min"
    if (min < 60) return "$min min"
    return "${min / 60} h ${(min % 60).toString().padStart(2, '0')} min"
}
