package pt.sonda.sono

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.Instant

typealias SaveEvent = (String, String, JSONObject?) -> Unit

fun LazyListScope.trialItems(n: Night, log: TrialLog, busy: Boolean, scheduled: Boolean,
               navigate: (Int) -> Unit, refresh: () -> Unit, save: SaveEvent) {
    val events = log.forNight(n)
    val latest = events.lastOrNull { it.optString("kind") == "diary" }
    item {
        Panel(dark = true) {
            Text("NOITE ${n.index} DE 14     /     ${n.label()}",color = mint,fontWeight = FontWeight.Bold)
            Text(n.scenario.title, fontSize = 22.sp,fontWeight = FontWeight.Bold)
            Text(if (scheduled) "Consultas agendadas · 30 min previstos"
                else "Verifica as permissões e ativa as consultas em Ensaio.",color = mint)
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = !busy && n.index > 1, onClick = { navigate(n.index-1) }) {
                    Text("Anterior",color = if(n.index>1) mint else slate)
                }
                TextButton(enabled = !busy,onClick = { navigate(Night.current()) }) { Text("Hoje",color = mint) }
                TextButton(enabled = !busy && n.index < 14, onClick = { navigate(n.index+1) }) {
                    Text("Seguinte",color = if(n.index<14) mint else slate)
                }
            }
        }
    }
    item {
        Panel {
            Heading("Antes de dormir")
            Text(n.scenario.evening)
            Heading("Na manhã seguinte")
            Text(n.scenario.morning)
            Hint("Confirma a data acima. Guarda o diário antes de veres o resultado da pulseira.")
            fun mark(kind: String, label: String) = save(kind,label,null)
            if (n.scenario == Scenario.OFFLINE || n.scenario == Scenario.BLUETOOTH) {
                val name = if (n.scenario == Scenario.OFFLINE) "Internet" else "Bluetooth"
                OutlinedButton(enabled = !busy,onClick = { mark("off","Desliguei " + name) }) { Text("Registar • desliguei " + name) }
                OutlinedButton(enabled = !busy,onClick = { mark("on","Reativei " + name) }) { Text("Registar • reativei " + name) }
            }
            Button(enabled = !busy,onClick = { mark("mi_open","Abertura manual do Mi Fitness") }) {
                Text("Registar abertura do Mi Fitness")
            }
            Hint("Estes botões só registam a hora. Abre a aplicação ou muda a ligação tu mesmo.")
            events.filter { it.optString("kind") in listOf("on","off","mi_open") }.takeLast(5).forEach {
                Hint(stamp(it.getString("at")) + " · " + it.getString("description"))
            }
        }
    }
    item(key = "diary-${n.index}") {
        DiaryPanel(n, latest, busy, save)
    }
    item {
        Panel {
            Heading("Sessão principal")
            Hint("Mi Fitness · fim em ${dayFormat.format(n.wake)} · Lisboa. Confirma a noite pelo horário. Exclui as sestas.")
            TextButton(onClick = refresh, enabled = !busy) { Text("Atualizar histórico local") }
            val candidates = remember(log,n) { log.candidates(n) }
            val choice = log.choice(n)
            val selected = candidates.find { it.id == choice }
            if (candidates.isEmpty()) Hint("Ainda sem sessão desta manhã no histórico. Verifica as tentativas em Leituras.")
            candidates.forEachIndexed { index,c ->
                val label = "${index+1} · ${stamp(c.start.toString())} → ${clock(c.end)}"
                OutlinedButton(onClick = {
                    save("selection", "Sessão principal · " + label, JSONObject().put("id",c.id))
                },enabled = !busy && c != selected) {
                    Text(if (c == selected) "Confirmada · " + label else label)
                }
            }
            if (selected != null) {
                TextButton(onClick = { save("selection","Seleção anulada",JSONObject().put("id","")) },enabled = !busy) {
                    Text("Anular seleção")
                }
                for (auto in listOf(true,false)) {
                    val hit = selected.hits.firstOrNull { it.auto == auto }
                    val name = if (auto) "Primeira automática" else "Primeira manual"
                    Text(name,fontWeight = FontWeight.SemiBold)
                    Hint(if (hit == null) "Sem leitura" else stamp(hit.at.toString()) + " · +" + hit.delay())
                }
                Hint("Intervalos desde o fim de cada versão até à leitura. Incluem a espera pela consulta.")
            }
            HorizontalDivider()
            Heading("Disponibilidade em Lisboa")
            val now = Instant.now()
            for (hour in listOf(9,13,18)) {
                val point = log.evaluate(n,selected,hour,now)
                Text(hour.toString().padStart(2,'0') + "h  ·  " + point.code + "  ·  " + point.status,fontWeight = FontWeight.SemiBold)
                if (point.assisted) Hint("Houve abertura registada ou leitura manual anterior. Revê o contexto.")
            }
            Hint("A = automática sem ajuda registada · I = após intervenção · M = só manual · C = sem oportunidade de leitura · F = sessão em falta · R = rever.")
            Hint("A consulta automática indica o modo da Sonda. Confirma também se abriste o Mi Fitness. Atualizar o histórico não consulta o Health Connect.")
        }
    }
}

private val diaryKeys = listOf("bed","asleep","wake","rise")
private val diaryLabels = listOf("Deitei-me","Adormeci (estimativa)","Acordei","Levantei-me")

@Composable
private fun DiaryPanel(n: Night, latest: JSONObject?, busy: Boolean, save: SaveEvent) {
    Panel {
        Heading("Diário · " + n.label())
        Hint("Usa o formato 23:45. Se desconheces uma hora, guarda antes uma nota em Ensaio.")
        val prior = latest?.optJSONObject("fields")
        val times = diaryKeys.mapIndexed { i,k ->
            var value by rememberSaveable(n.index,latest?.optString("at"),k) {
                mutableStateOf(prior?.optString(k) ?: "")
            }
            OutlinedTextField(value, onValueChange = { v ->
                if (v.length <= 5 && v.all { it.isDigit() || it == ':' }) value = v
            }, label = { Text(diaryLabels[i]) }, singleLine = true,modifier = Modifier.fillMaxWidth())
            value
        }
        val changed = times != diaryKeys.map { prior?.optString(it) ?: "" }
        val valid = validDiary(times)
        if (changed && !valid) Hint("Preenche quatro horas válidas, pela ordem dos acontecimentos.")
        Button(enabled = valid && changed && !busy, onClick = {
            val fields = JSONObject()
            diaryKeys.forEachIndexed { i,k -> fields.put(k,times[i]) }
            save("diary","Diário ${n.label()} · " + times.joinToString(" / "),fields)
        }) { Text(if (prior == null) "Guardar diário" else "Guardar correção") }
        if (latest != null) Hint("Guardado em " + stamp(latest.getString("at")))
    }
}
