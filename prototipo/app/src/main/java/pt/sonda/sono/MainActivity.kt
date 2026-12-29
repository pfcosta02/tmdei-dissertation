package pt.sonda.sono

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.HealthConnectClient as HC
import androidx.health.connect.client.PermissionController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import org.json.JSONObject

val ink = Color(0xFF152C49)
val green = Color(0xFF006961)
val slate = Color(0xFF50647B)
val pale = Color(0xFFF3F6F9)
val mint = Color(0xFF99E4D6)
val scheme = lightColorScheme(primary = green, background = pale, surface = Color.White,
    onSurface = ink, onBackground = ink, secondary = slate)
const val policy = "A Sonda do Sono lê apenas sessões e fases de sono no Health Connect, de todas as origens autorizadas. Guarda no telemóvel os horários, identificadores, origem, dados do dispositivo disponíveis, revisões, consultas, diário, cenários e notas do ensaio. A leitura automática é opcional.\n\nNão escreve no Health Connect e não envia dados para um servidor. O ficheiro JSON contém dados pessoais em texto simples. Escolhe uma pasta privada, sem sincronização externa.\n\nEm Ensaio podes parar as consultas e apagar os dados locais. Os ficheiros exportados ficam no destino escolhido e devem ser eliminados separadamente. Gere as permissões no Health Connect."

class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = scheme) {
                LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item { Heading("Privacidade") }
                    item { Text(policy) }
                    item { Button(onClick = { finish() }) { Text("Fechar") } }
                }
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private var resumeCount by mutableIntStateOf(0)
    override fun onResume() { super.onResume(); resumeCount++ }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { MaterialTheme(colorScheme = scheme) { ProbeApp(resumeCount) } }
    }
}

@Composable
fun ProbeApp(resumeCount: Int) {
    val context = LocalContext.current
    val ctx = context.applicationContext
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(Access()) }
    var data by remember { mutableStateOf(Snapshot()) }
    var active by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var night by rememberSaveable { mutableIntStateOf(Night.current()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    suspend fun refresh() {
        state = try { access(ctx) } catch (e: CancellationException) { throw e }
        catch (_: Exception) { Access(status = HC.SDK_UNAVAILABLE) }
        active = Probe.enabled(ctx)
        data = Probe.store(ctx) { it.snapshot() }
    }
    fun perform(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        scope.launch {
            try { block(); refresh() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = "Não foi possível concluir. Verifica as permissões e o armazenamento. (${e.javaClass.simpleName})" }
            finally { busy = false }
        }
    }
    LaunchedEffect(resumeCount) { if (!busy) perform {} }
    val request = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        scope.launch {
            try {
                refresh()
                if (backgroundPermission in granted && state.canRead && state.background) {
                    Probe.schedule(ctx,true)
                    active = true
                }
                if (granted.isEmpty()) message = "Permissão não concedida. Podes alterá-la no Health Connect."
            } catch (e: Exception) { message = "Confirma as permissões no Health Connect." }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                Probe.store(ctx) { db -> checkNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use { db.export(it) } }
                message = "Ficheiro JSON guardado."
            } catch (e: Exception) { message = "Não foi possível guardar o ficheiro. Escolhe uma pasta local." }
        }
    }
    fun open(intent: Intent) {
        try { context.startActivity(intent) }
        catch (e: Exception) { message = "Procura Health Connect nas definições do Android." }
    }
    fun read() = perform { Probe.scan(ctx,false) }
    fun event(text: String, kind: String = "note") = perform {
        Probe.store(ctx) { it.addEvent(text, kind) }
        note = ""
        message = "Registo guardado."
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Apagar o ensaio local?") },
        text = { Text("As consultas automáticas serão desligadas e os registos desta aplicação apagados. O Health Connect e os ficheiros exportados ficam intactos.") },
        confirmButton = { TextButton(onClick = {
            confirm = false
            perform { Probe.schedule(ctx,false); Probe.store(ctx) { it.clear() }; note = ""; message = "Dados locais apagados." }
        }) { Text("Apagar",color = Color(0xFF9C302C)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } }
    )
    Surface(color = pale, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().imePadding().widthIn(max = 680.dp).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Sonda do Sono",fontSize = 23.sp,fontWeight = FontWeight.Bold,color = ink,modifier = Modifier.weight(1f))
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Text("v" + BuildConfig.VERSION_NAME,fontSize = 12.sp,color = green,fontWeight = FontWeight.Bold)
            }
            TabRow(selectedTabIndex = tab, containerColor = pale) {
                listOf("Sono","Leituras","Ensaio","Plano").forEachIndexed { index,title ->
                    Tab(tab == index,onClick = { tab = index; message = "" },
                        text = { Text(title,fontSize = 13.sp,fontWeight = FontWeight.SemiBold) },
                        selectedContentColor = green, unselectedContentColor = slate)
                }
            }
            if (message.isNotBlank()) Text(message,color = green,modifier = Modifier.padding(16.dp))
            key(tab) {
                LazyColumn(Modifier.fillMaxSize(),contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when(tab) {
                        0 -> {
                            item {
                                Panel(dark = true) {
                                    Text("HEALTH CONNECT",fontSize = 12.sp,color = mint,letterSpacing = 1.5.sp)
                                    val title = when(state.status) {
                                        -1 -> "A verificar acesso…"
                                        HC.SDK_AVAILABLE -> if(state.canRead) "Leitura autorizada" else "Ligar ao sono"
                                        HC.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> "Atualização necessária"
                                        else -> "Serviço indisponível"
                                    }
                                    Text(title,fontSize = 24.sp,fontWeight = FontWeight.Bold)
                                    if (state.status == HC.SDK_AVAILABLE) {
                                        if (state.canRead) {
                                            Text("Últimas 72 horas, incluindo sestas. Consulta todas as origens autorizadas.")
                                            Text("Uma leitura manual pode influenciar o ensaio. Consulta o Plano antes de a fazer.",color = mint,fontSize = 13.sp)
                                            HeroButton("Ler agora",!busy) { read() }
                                        } else {
                                            Text("Permite a leitura do sono para verificar o que o Mi Fitness sincronizou. Os dados ficam neste telemóvel.")
                                            HeroButton("Autorizar leitura do sono",!busy) { request.launch(setOf(sleepPermission)) }
                                        }
                                    } else if (state.status != -1) {
                                        Text("Verifica se o Health Connect está instalado e atualizado.")
                                        HeroButton("Ver na Play Store", true) { open(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata"))) }
                                    }
                                }
                            }
                            if (data.attempts.isEmpty()) item {
                                Panel {
                                    Heading("Primeira verificação")
                                    Text("1. Autoriza o sono e toca em Ler agora.\n\n2. Verifica o pacote de origem e as fases recebidas.\n\n3. Se a noite faltar, regista a abertura do Mi Fitness em Ensaio, sincroniza e repete a leitura.")
                                }
                            } else {
                                item { AttemptCard(data.attempts.first()) }
                                itemsIndexed(data.sessions) { _, row -> SessionCard(row) }
                            }
                            item { TextButton(onClick = { open(Intent(HC.ACTION_HEALTH_CONNECT_SETTINGS)) }) { Text("Abrir Health Connect") } }
                        }
                        1 -> {
                            item {
                                Heading("Histórico das consultas")
                                Hint("Mostram-se as últimas 100 tentativas. O JSON inclui todo o histórico e as versões das sessões.")
                                TextButton(onClick = { perform {} }, enabled = !busy) { Text("Atualizar histórico") }
                            }
                            if (data.attempts.isEmpty()) item { Hint("Ainda não há leituras. Começa no separador Sono.") }
                            itemsIndexed(data.attempts) { _, r -> AttemptCard(r) }
                        }
                        3 -> {
                            val selected = Night(night)
                            trialItems(selected, data.trial, busy, active && state.background && state.canRead,
                                navigate = { night = it; message = "" },
                                refresh = { perform {} },
                                save = { kind, label, fields ->
                                    perform {
                                        Probe.store(ctx) { it.addEvent(label,kind,selected,fields) }
                                        message = "Registo guardado · " + selected.label()
                                    }
                                })
                        }
                        else -> {
                            item {
                                Panel {
                                    Heading("Consulta automática")
                                    Text(when {
                                        active && !state.background -> "Agendada, mas sem acesso em segundo plano."
                                        active -> "Ativa. Intervalo previsto de 30 minutos. O Android pode adiar a execução."
                                        !state.canRead -> "Autoriza primeiro a leitura no separador Sono."
                                        !state.supported -> "Este dispositivo não permite leituras em segundo plano. Usa a consulta manual."
                                        else -> "Opcional. A primeira consulta está prevista para daqui a 30 minutos. O Android pode adiá-la."
                                    })
                                    if (active || (state.canRead && state.supported)) {
                                        Button(enabled = !busy,onClick = {
                                            if (!active && !state.background) request.launch(setOf(backgroundPermission))
                                            else perform { Probe.schedule(ctx,!active) }
                                        }) { Text(if (active) "Parar consultas" else "Ativar consultas") }
                                    }
                                }
                            }
                            item {
                                Panel {
                                    Heading("Diário do ensaio")
                                    Hint("Anota a data da noite, horas de deitar, adormecer, acordar e levantar, ou uma falha provocada.")
                                    OutlinedTextField(note,{ if(it.length <= 500) note = it },label = { Text("Nota da noite ou do ensaio") },minLines = 2,modifier = Modifier.fillMaxWidth())
                                    Button(enabled = !busy && note.isNotBlank(),onClick = { event(note.trim()) }) { Text("Guardar nota") }
                                    OutlinedButton(enabled = !busy && note.isBlank(),onClick = { event("Abertura manual do Mi Fitness", "mi_open") }) { Text("Registar abertura do Mi Fitness") }
                                }
                            }
                            item {
                                Panel {
                                    Heading("Dados locais")
                                    Hint("O JSON inclui dados de saúde e notas em texto simples. Escolhe uma pasta privada.")
                                    Button(onClick = { export.launch("sono-${LocalDate.now()}.json") },enabled = !busy) { Text("Exportar JSON") }
                                    TextButton(onClick = { open(Intent(context,PrivacyActivity::class.java)) }) { Text("Privacidade e permissões") }
                                    TextButton(enabled = !busy,onClick = { confirm = true }) { Text("Apagar dados locais",color = Color(0xFF9C302C)) }
                                }
                            }
                            if (data.events.isNotEmpty()) item { Heading("Registos recentes") }
                            itemsIndexed(data.events) { _, r -> Panel { Hint(stamp(r.getString("at"))); Text(r.getString("description")) } }
                        }
                    }
                }
            }
        }
    }
}
