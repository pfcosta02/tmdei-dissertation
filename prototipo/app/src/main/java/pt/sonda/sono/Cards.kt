package pt.sonda.sono

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormat = DateTimeFormatter.ofPattern("dd/MM  HH:mm")
fun stamp(value: String): String = timeFormat.format(Instant.parse(value).atZone(ZoneId.systemDefault()))

@Composable
fun Panel(dark: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(),color = if (dark) ink else Color.White,
        contentColor = if (dark) Color.White else ink, shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(19.dp),verticalArrangement = Arrangement.spacedBy(10.dp),content = content)
    }
}
@Composable fun Heading(text: String) = Text(text,color = ink,fontWeight = FontWeight.Bold,fontSize = 19.sp)
@Composable fun Hint(text: String) = Text(text,color = slate,fontSize = 14.sp,lineHeight = 20.sp)
@Composable fun HeroButton(text: String, enabled: Boolean, click: () -> Unit) {
    Button(onClick = click, enabled = enabled,modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = mint, contentColor = ink)) {
        Text(text,fontSize = 16.sp,fontWeight = FontWeight.Bold)
    }
}
@Composable
fun AttemptCard(a: JSONObject) {
    Panel {
        val mode = if (a.getString("mode") == "periodic") "Automática" else "Manual"
        Hint(stamp(a.getString("observedAt")) + "   /   " + mode)
        when (a.getString("result")) {
            "ok" -> {
                val n = a.getInt("count")
                Heading(if(n == 1) "1 sessão encontrada" else "$n sessões encontradas")
                Hint("Novas: ${a.getInt("new")}     Atualizadas: ${a.getInt("updated")}")
            }
            "empty" -> {
                Heading("Sem sessões nas últimas 72 h")
                Hint("Confirma se há entradas de sono no Health Connect e se o Mi Fitness pode escrever dados de sono.")
            }
            "permission" -> Heading("Falta permissão para esta leitura")
            "unavailable" -> Heading("Health Connect indisponível")
            else -> { Heading("Erro de leitura"); Hint(a.optString("errorType","Erro desconhecido")) }
        }
    }
}

private fun tone(k: Kind) = when(k) {
    Kind.LIGHT -> Color(0xFF579CDF)
    Kind.DEEP -> Color(0xFF344A96)
    Kind.REM -> Color(0xFF087F73)
    Kind.ASLEEP -> Color(0xFF6583AC)
    Kind.AWAKE,Kind.IN_BED,Kind.OUT -> Color(0xFFD58D3C)
    Kind.UNKNOWN -> Color(0xFF99A2AF)
}

@Composable
fun SessionCard(r: JSONObject) {
    var details by remember(r.getLong("ref")) { mutableStateOf(false) }
    val start = Instant.parse(r.getString("start"))
    val end = Instant.parse(r.getString("end"))
    val duration = Duration.between(start,end)
    val source = r.getString("source")
    val phases = r.getJSONArray("stages")
    val totals = r.getJSONObject("totalsMs")
    Panel {
        Text(stamp(start.toString()) + "   →   " + stamp(end.toString()),fontWeight = FontWeight.SemiBold,color = green)
        Text(duration.pretty(),fontSize = 29.sp,lineHeight = 33.sp,fontWeight = FontWeight.Bold)
        Hint("Duração da sessão")
        HorizontalDivider(color = pale)
        Text("Origem",fontWeight = FontWeight.Bold)
        Text(source)
        Hint(if (r.isNull("model")) "Modelo não indicado pela origem" else "Modelo: ${r.getString("model")}")
        if (r.isNull("asleepMs")) {
            Text("Tempo a dormir por determinar",fontWeight = FontWeight.Bold)
            Hint(r.getString("qualityNote"))
        } else {
            Text("Sono estimado: " + Duration.ofMillis(r.getLong("asleepMs")).pretty(),fontWeight = FontWeight.Bold)
        }
        if (totals.length() > 0) {
            val bars = remember(r) {
                (0 until phases.length()).map {
                    val s = phases.getJSONObject(it)
                    val divisor = duration.toMillis().coerceAtLeast(1).toFloat()
                    val left = Duration.between(start,Instant.parse(s.getString("start"))).toMillis()/divisor
                    val right = Duration.between(start,Instant.parse(s.getString("end"))).toMillis()/divisor
                    Triple(left,right,tone(Kind.valueOf(s.getString("kind"))))
                }
            }
            Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                drawRect(pale)
                for ((left,right,color) in bars) {
                    drawRect(color, Offset(size.width * left,0f), Size(size.width * (right-left),size.height))
                }
            }
            Kind.entries.filter { totals.has(it.name) }.forEach { kind ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(10.dp)) { drawCircle(tone(kind)) }
                    Spacer(Modifier.width(10.dp))
                    Text(kind.label,modifier = Modifier.weight(1f))
                    Text(Duration.ofMillis(totals.getLong(kind.name)).pretty(), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        HorizontalDivider(color = pale)
        Hint("Primeira leitura: ${stamp(r.getString("recordFirstSeenAt"))}     Versão local ${r.getInt("revision")}")
        TextButton(onClick = { details = !details }) { Text(if (details) "Ocultar detalhes" else "Ver detalhes técnicos") }
        if (details) {
            Hint("Última alteração na origem: ${stamp(r.getString("modifiedAt"))}\nVersão observada: ${stamp(r.getString("firstSeenAt"))}\nSegmentos: ${phases.length()}\nIdentificador: ${r.getString("id")}")
            Hint("Intervalo até à primeira leitura desta versão: " +
                Duration.between(end,Instant.parse(r.getString("firstSeenAt"))).pretty() +
                ". Inclui o tempo até à consulta. Uma sessão histórica não mede o atraso da sincronização.")
        }
    }
}
