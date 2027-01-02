package fr.f4dvk.rd55sstv

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.f4dvk.rd55sstv.link.LinkState
import fr.f4dvk.rd55sstv.link.PanelVfo
import fr.f4dvk.rd55sstv.link.RadioPanel
import fr.f4dvk.rd55sstv.link.RadioStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import fr.f4dvk.rd55sstv.link.AudioBridge

// les couleurs de l'écran du poste
private val ScrBg get() = Pal.card2
private val ScrRow get() = Pal.card
private val ScrCyan get() = Pal.acc
private val ScrAmber get() = Pal.warn
private val ScrGreen get() = Pal.ok
private val ScrMagenta get() = Pal.mag
private val ScrViolet get() = Pal.mag
private val ScrLabel get() = Pal.dim
private val ScrDim get() = Pal.faint
private val ScrLine get() = Pal.line
private val ScrRed get() = Pal.bad

/**
 * Le patch SSB du SI4732 (USB / LSB du récepteur HF). Il appartient
 * à Silicon Labs : l'appli le prend dans le firmware Radtel d'origine que
 * l'utilisateur choisit, et l'envoie au poste, qui le garde en mémoire.
 */
@Composable
private fun SsbCard(model: MainViewModel, connected: Boolean, ssb: Int) {
    val step by model.ssbStep.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.installSsb(uri)
    }
    Column(Modifier.widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(Pal.card).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L("Récepteur HF : patch SSB"), color = Pal.txt, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        val (txt, col) = when (ssb) {
            1 -> L("Installé dans le poste : l'USB et la LSB marchent, les mises à jour du firmware le gardent.") to ScrGreen
            2 -> L("Dans le firmware seulement : sa copie dans la mémoire du poste a échoué.") to ScrAmber
            0 -> L("Absent : pas d'USB ni de LSB (l'AM et la FM marchent sans lui).") to ScrAmber
            else -> L("Le firmware du poste est trop ancien pour l'installer par Bluetooth.") to ScrLabel
        }
        Text(txt, color = col, fontSize = 13.sp)
        when (val s = step) {
            is Step.Sending -> {
                LinearProgressIndicator(progress = { s.done.toFloat() / s.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().height(6.dp))
                Text(L("Envoi : %d %%").format(s.done * 100L / s.total.coerceAtLeast(1)),
                    color = Pal.txt, fontSize = 13.sp)
            }
            Step.Searching, Step.Connecting -> LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp))
            is Step.Done -> Text(s.message, color = ScrGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            is Step.Failed -> Text(s.message, color = Pal.bad, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Step.Idle -> {}
        }
        if (step.busy) {
            OutlinedButton(onClick = model::cancelSsb, modifier = Modifier.fillMaxWidth()) { Text(L("Annuler")) }
        } else {
            Button(onClick = { model.dismissSsb(); pick.launch(arrayOf("*/*")) },
                enabled = connected && ssb in 0..2, modifier = Modifier.fillMaxWidth()) {
                Text(if (ssb == 1) L("Réinstaller depuis le firmware d'origine…") else L("Installer depuis le firmware d'origine…"))
            }
        }
        Text(L("Choisissez le fichier de mise à jour Radtel d'origine de votre poste ") +
            L("(.binX ou .BTF). ") +
            L("Le patch appartient à Silicon Labs : l'appli ne le fournit pas, elle le prend dans votre fichier."),
            color = ScrLabel, fontSize = 12.sp)
    }
}

private fun step(hz: Long): String = when {
    hz <= 0L -> "-"
    hz % 1000L == 0L -> "${hz / 1000}K"
    else -> "%.2fK".format(hz / 1000.0).replace(".50K", ".5K")
}

/**
 * Onglet Écran : la copie de l'écran principal du poste. Sur ces postes, ses
 * trois VFO (trame PANEL) ; sur le RD-55, le VFO en service (état du POLL).
 * Un appui sur un autre VFO le met en service, sur la fréquence du VFO en
 * service ouvre le pavé numérique, sur son mode la liste des modes.
 */
/**
 * Alternat et son par le téléphone (postes qui le savent, RM-08). « Son » fait jouer au téléphone
 * ce que le poste reçoit, envoyé sur la liaison de données ; un appui sur la
 * tuile passe le poste en émission avec le micro du téléphone, le suivant
 * revient en réception (coupure d'office après 6 minutes).
 */
/** Durée la plus longue d'une émission lancée par la tuile. */
private const val PTT_MAX_MS = 6 * 60_000L

@Composable
private fun PttTile(model: MainViewModel, enabled: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var audio by remember { mutableStateOf(false) }
    var down by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val bridge = remember { AudioBridge() }
    // la voix du micro : une file courte, vidée dans l'ordre vers le poste
    val voice = remember { kotlinx.coroutines.channels.Channel<ByteArray>(6) }
    var sent by remember { mutableStateOf(0) }
    var lost by remember { mutableStateOf(0) }
    var keyed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { for (b in voice) { if (model.messages.voice(b)) sent++ else lost++ } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) note = L("Micro du téléphone refusé : l'émission garde le micro du poste.")
    }
    DisposableEffect(Unit) {
        bridge.onVoice = { if (voice.trySend(it).isFailure) lost++ }
        model.messages.onAudio = { bridge.feed(it) }
        onDispose { model.messages.onAudio = null; bridge.transmit(false); bridge.stop(); scope.launch { model.messages.ptt(false, false) } }
    }
    // alternat tenu : une trame toutes les 400 ms, relâché : une trame d'arrêt
    // la même trame demande au poste le son reçu : répétée tant qu'il est écouté
    // garde-fou : pas d'émission oubliée, ni tenue une fois la liaison perdue
    var cut by remember { mutableStateOf(false) }
    LaunchedEffect(down) { if (down) { cut = false; delay(PTT_MAX_MS); cut = true; down = false } }
    LaunchedEffect(enabled) { if (!enabled) down = false }
    LaunchedEffect(Unit) {
        if (ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) ask.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(down, audio) {
        // le micro du téléphone dès qu'il est permis, que l'écoute soit ouverte ou non
        val mic = ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        // bilan de l'émission précédente : blocs de voix (40 ms) partis et perdus
        if (down) { sent = 0; lost = 0; keyed = true }
        else if (keyed) {
            keyed = false
            note = if (cut) L("Émission coupée d'office après 6 minutes.")
                   else if (!mic) L("Micro du téléphone refusé : émission par le micro du poste.")
                   else if (sent + lost > 0) L("Voix : {} blocs envoyés, {} perdus", sent, lost)
                   else L("Voix : aucun bloc (micro du téléphone muet)")
        }
        bridge.transmit(down && mic)
        model.messages.ptt(down, audio, mic)
        while (down || audio) { delay(if (down) 400 else 1500); model.messages.ptt(down, audio, mic) }
    }
    Row(Modifier.widthIn(max = 380.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            if (audio) { bridge.stop(); audio = false; note = "" }
            else {
                note = bridge.start(ctx) ?: ""; audio = bridge.running
            }
        }) { Text(if (audio) L("Son : oui") else L("Son : non"), fontSize = 13.sp) }
        Box(Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(10.dp))
            .background(if (!enabled) ScrLine else if (down) ScrRed else Pal.badBg)
            .pointerInput(enabled) {
                // un appui passe en émission, le suivant revient en réception
                if (enabled) detectTapGestures(onTap = { down = !down })
            }, contentAlignment = Alignment.Center) {
            Text(if (down) L("ÉMISSION — appui : fin") else "PTT", color = Pal.txt, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (note.isNotEmpty()) Text(note, color = ScrAmber, fontSize = 12.sp)
}

@Composable
fun RadioScreen(model: MainViewModel) {
    val ui by model.messages.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val connected = ui.link == LinkState.Connected
    val now = System.currentTimeMillis()
    val st = ui.status
    val fresh = connected && st.at != 0L && now - st.at < 4_000

    DisposableEffect(Unit) {
        model.messages.watchPanel(true)
        onDispose { model.messages.watchPanel(false) }
    }

    // le poste décrit son écran ; sinon un seul VFO, tiré de l'état du poste
    val hasPanel = connected && ui.panel.vfo.size == 3 && now - ui.panel.at < 4_000
    // un poste à deux VFO laisse le troisième emplacement de la trame vide
    // un VFO que le poste n'affiche pas (deux VFO à l'écran) : retiré, ou
    // gardé en retrait quand il veille l'APRS -- jamais le VFO en service
    val panel: RadioPanel = if (hasPanel) ui.panel.copy(vfo = ui.panel.vfo.take(st.vfoCount)
        .filterIndexed { i, v -> !v.hidden || v.aprs || i == ui.panel.active }) else RadioPanel(
        active = 0, status = 1, rssi = st.rssi,
        vfo = listOf(PanelVfo(rxHz = st.freqHz,
            mode = when { st.rxMode == 0xFF -> 3; st.modulation == 2 -> 1; st.modulation == 1 -> 2; else -> 0 },
            wide = !st.narrow)))
    // un décodeur gardé sur le VFO n'est pas un écran de décodeur : le poste reste sur ses VFO
    val inDecoder = fresh && st.rxMode == 0xFF && st.kind != 0xFF && !st.vfoDecOn

    var pad by remember { mutableStateOf(false) }
    var modes by remember { mutableStateOf(false) }
    var mem by remember { mutableStateOf(false) }
    var setWhat by remember { mutableStateOf(-1) }     // réglage ouvert : 0 squelch, 1 pas, 2 puissance

    // le poste est sur son écran satellites : c'est lui qu'on montre
    val satOn = connected && ui.sat.at != 0L && now - ui.sat.at < 5_000
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (satOn) SatPanel(ui.sat)
        else Column(Modifier.widthIn(max = 380.dp).fillMaxWidth().aspectRatio(0.75f)
            .clip(RoundedCornerShape(10.dp)).background(ScrBg)
            .border(1.dp, ScrLine, RoundedCornerShape(10.dp)).padding(6.dp)) {
            // barre d'état : VFO en service, réception / émission, batterie
            Row(Modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(ScrCyan, RoundedCornerShape(3.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text(if (hasPanel) "VFO ${"ABC"[panel.active]}" else st.modelName,
                        color = Pal.onAcc, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                val (txt, col) = when {
                    !fresh -> "---" to ScrDim
                    st.sstvTx || panel.status == 2 -> "TX" to ScrRed
                    inDecoder -> RadioStatus.kindName(st.kind) to ScrMagenta
                    hasPanel && panel.status == 0 -> "STBY" to ScrLabel
                    else -> "RX" to ScrGreen
                }
                Text(txt, color = col, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (hasPanel && st.hasVbat) Text("%.1fV  %d%%".format(panel.vbat / 1000.0, panel.charge),
                    color = Pal.txt, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(4.dp))
            panel.vfo.forEachIndexed { i, v ->
                val act = i == panel.active
                // en retrait : il n'est pas sur l'écran du poste, il veille l'APRS
                val ghost = v.hidden && !act
                Column(Modifier.fillMaxWidth().weight(if (ghost) 0.45f else 1f).padding(vertical = 2.dp)
                    .alpha(if (ghost) 0.45f else 1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (act) ScrRow else ScrBg)
                    .border(1.dp, if (act) ScrCyan else ScrLine, RoundedCornerShape(6.dp))
                    .clickable(enabled = connected && hasPanel && !act && !ghost) {
                        scope.launch { model.messages.vfoSel(i) }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasPanel) {
                            Box(Modifier.background(if (act) ScrCyan else ScrBg, RoundedCornerShape(3.dp))
                                .border(1.dp, if (act) ScrCyan else ScrDim, RoundedCornerShape(3.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text("${"ABC"[i]}", color = if (act) Pal.onAcc else ScrDim,
                                    fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        // la fréquence : un appui (VFO en service) ouvre le pavé
                        val f = v.rxHz
                        Row(Modifier.clickable(enabled = connected && act) { pad = true },
                            verticalAlignment = Alignment.Bottom) {
                            Text(if (f == 0L) "---.---" else "%d.%03d".format(f / 1_000_000, (f % 1_000_000) / 1_000),
                                color = if (act) Pal.txt else ScrLabel,
                                fontSize = if (act) 36.sp else if (ghost) 22.sp else 30.sp, fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace)
                            Text("%02d".format((f % 1_000) / 10), color = if (act) ScrViolet else ScrDim,
                                fontSize = 18.sp, fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(start = 2.dp, bottom = 5.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        if (v.scanning) Box(Modifier.background(ScrAmber, RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)) {
                            Text(if (ui.panel.scanN > 0) "SCAN ${ui.panel.scanAt}/${ui.panel.scanN}" else "SCAN",
                                color = Pal.onAcc, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (v.aprs) Box(Modifier.background(ScrMagenta, RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)) {
                            Text("APRS", color = Pal.onAcc, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    // mode et largeur (un appui ouvre la liste), décalage, canal
                    if (!ghost) Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val mode = when (v.mode) {
                            1 -> "AM"; 2 -> "DISC"
                            3 -> if (st.vfoDecOn && act) RadioStatus.kindName(st.kind) else "DEC"
                            else -> "FM" }
                        Text("$mode ${if (v.wide) "25K" else "12.5K"}",
                            color = if (act) ScrAmber else ScrLabel, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(enabled = connected && act) { modes = true })
                        if (v.txOffHz != 0) Text("%+.3f".format(v.txOffHz / 1_000_000.0),
                            color = ScrLabel, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                        if (hasPanel) Text(if (v.memory) "M${v.chan} ${v.name}" else "VFO",
                            color = if (act) ScrCyan else ScrLabel, fontSize = 13.sp, maxLines = 1,
                            modifier = Modifier.clickable(enabled = connected && act && st.vfoDec >= 0) { mem = true })
                    }
                    if (act) {
                        if (hasPanel) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            // un appui ouvre le réglage (un cran à la fois, comme aux touches du poste)
                            val setOk = connected && st.model != 5
                            Text("STEP ${step(panel.stepHz)}", color = ScrLabel, fontSize = 12.sp,
                                modifier = Modifier.clickable(enabled = setOk) { setWhat = 1 })
                            Text("SQL ${panel.sql}", color = ScrLabel, fontSize = 12.sp,
                                modifier = Modifier.clickable(enabled = setOk) { setWhat = 0 })
                            Text("PWR ${v.power}", color = ScrLabel, fontSize = 12.sp,
                                modifier = Modifier.clickable(enabled = setOk) { setWhat = 2 })
                            if (panel.dual) Text("2 RX", color = ScrMagenta, fontSize = 12.sp)
                        }
                    }
                    // S-mètre sous le VFO qui reçoit (double veille), sinon sous le VFO en service
                    val rxHere = if (hasPanel && panel.status == 1 && panel.rxVfo in panel.vfo.indices) i == panel.rxVfo else act
                    if (rxHere) {
                        // S-mètre : rien squelch fermé, comme sur le poste
                        val open = fresh && (!hasPanel || panel.status != 0)
                        val rssi = if (hasPanel) panel.rssi else st.rssi
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            var lit = 0
                            if (open) for (k in 0 until 22) {
                                val thr = if (k < 18) -141 + 3 * k else -83 + 10 * (k - 18)
                                if (rssi >= thr) lit = k + 1
                            }
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                for (k in 0 until 22) Box(Modifier.weight(1f).height(8.dp).background(
                                    if (k < lit) (if (k < 12) ScrGreen else if (k < 18) ScrAmber else ScrRed) else ScrLine))
                            }
                            Text(if (open) "  $rssi dBm" else "", color = ScrGreen, fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace, modifier = Modifier.width(84.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (inDecoder) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(L("Le poste est en mode {}.", RadioStatus.kindName(st.kind)), color = Pal.txt, fontSize = 13.sp)
                OutlinedButton(onClick = { scope.launch { model.messages.setMode(0xFF) } }) { Text(L("Retour FM")) }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (st.model == 4 || st.model == 5) {
            PttTile(model, connected && fresh && !inDecoder)
            Spacer(Modifier.height(8.dp))
        }
        Text(when {
            !connected -> L("Connectez la liaison (bouton en haut).")
            satOn -> L("Écran satellites du poste. Le suivi se commande sur le poste.")
            hasPanel -> L("Appui sur un VFO : le mettre en service. Sur sa fréquence : la changer. Sur son mode : le choisir.")
            else -> L("Appui sur la fréquence : la changer. Sur le mode : le choisir.")
        }, color = ScrLabel, fontSize = 12.sp)
        // le patch SSB du récepteur HF
        if (st.isMultiRx) {
            Spacer(Modifier.height(14.dp))
            if (st.model != 5) SsbCard(model, connected, st.ssb)   // HA2 : pas de récepteur HF, pas de patch
        }
    }

    if (pad) FreqPad(onDismiss = { pad = false }, onApply = { hz ->
        pad = false
        scope.launch { model.messages.setMode(st.tuneKind, hz) }
    })
    if (mem) {
        // VFO ou mémoire pour le VFO en service, et le canal mémoire
        val onMem = ui.panel.vfo.getOrNull(ui.panel.active)?.memory == true
        val onChan = ui.panel.vfo.getOrNull(ui.panel.active)?.chan ?: 0
        LaunchedEffect(Unit) { if (ui.channels.count < 0) model.messages.refreshChannels() }
        AlertDialog(
            onDismissRequest = { mem = false },
            containerColor = Pal.card,
            title = { Text(L("VFO {} : VFO ou mémoire", "ABC"[ui.panel.active.coerceIn(0, 2)]), color = Pal.txt, fontSize = 17.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { mem = false; scope.launch { model.messages.chSel(RadioStatus.TO_VFO) } },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (!onMem) Pal.okBg else Pal.prim)) { Text("VFO") }
                        Button(onClick = { mem = false; scope.launch { model.messages.chSel(RadioStatus.TO_MEM) } },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (onMem) Pal.okBg else Pal.prim)) { Text(L("Mémoire")) }
                    }
                    // le balayage des canaux cochés, sur ce VFO (jamais celui de l'APRS)
                    val meVfo = ui.panel.active
                    val scanHere = ui.panel.scanVfo == meVfo
                    val marked = ui.channels.items.values.count { it.scan }
                    val isAprsVfo = ui.panel.vfo.getOrNull(meVfo)?.aprs == true
                    if (st.model != 5) Button(onClick = { mem = false; scope.launch { model.messages.scan(!scanHere, meVfo) } },
                        enabled = scanHere || (!isAprsVfo && marked > 0),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (scanHere) Pal.bad else Pal.acc2)) {
                        Text(when {
                            scanHere -> L("Arrêter le scan")
                            isAprsVfo -> L("Scan : pas sur le VFO de l'APRS")
                            marked == 0 -> L("Scan : aucun canal coché")
                            else -> L("Scan des {} canaux cochés", marked)
                        })
                    }
                    val list = ui.channels.items.values.sortedBy { it.pos }
                    Text(when {
                            list.isNotEmpty() -> L("Canaux mémoire")
                            ui.channels.loading || ui.channels.count != 0 -> L("Lecture des canaux du poste…")
                            else -> L("Aucun canal mémoire dans le poste.")
                        }, color = ScrLabel, fontSize = 12.sp)
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 340.dp)) {
                        items(list.size) { i ->
                            val c = list[i]
                            val here = onMem && onChan == c.pos + 1
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                                .background(if (here) Pal.okBg.copy(alpha = 0.35f) else Color.Transparent)
                                .clickable { mem = false; scope.launch { model.messages.chSel(c.pos) } }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("%3d".format(c.pos + 1), color = ScrLabel, fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace)
                                Text((if (c.scan) "● " else "") + c.name.ifEmpty { "—" }, color = Pal.txt, fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1,
                                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                                Text("%.4f".format(c.rxHz / 1_000_000.0), color = Pal.acc, fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            },
            confirmButton = { OutlinedButton(onClick = { mem = false }) { Text(L("Fermer")) } })
    }
    if (setWhat >= 0) {
        val what = setWhat
        val value = when (what) {
            0 -> "${panel.sql}"
            1 -> step(panel.stepHz)
            else -> "${panel.vfo.getOrNull(panel.active)?.power ?: '?'}"
        }
        AlertDialog(
            onDismissRequest = { setWhat = -1 },
            containerColor = Pal.card,
            title = { Text(when (what) { 0 -> "Squelch"; 1 -> L("Pas de fréquence"); else -> L("Puissance d'émission") },
                color = Pal.txt, fontSize = 17.sp) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { scope.launch { model.messages.vfoSet(what, false) } },
                            enabled = connected) { Text("−", fontSize = 22.sp) }
                        Text(value, color = ScrAmber, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        OutlinedButton(onClick = { scope.launch { model.messages.vfoSet(what, true) } },
                            enabled = connected) { Text("+", fontSize = 22.sp) }
                    }
                    Text(L("La valeur affichée est celle du poste. Si elle ne bouge pas, le firmware du poste est trop ancien pour ce réglage."),
                        color = ScrLabel, fontSize = 11.sp)
                }
            },
            confirmButton = { OutlinedButton(onClick = { setWhat = -1 }) { Text(L("Fermer")) } })
    }
    if (modes) AlertDialog(
        onDismissRequest = { modes = false },
        containerColor = Pal.card,
        title = { Text(L("Mode du poste"), color = Pal.txt, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(L("FM large (25 kHz)") to 0x00, L("FM étroite (12,5 kHz)") to 0x10,
                       L("DISC large") to 0x01, L("DISC étroit") to 0x11, "AM" to 0x02).forEach { (name, rx) ->
                    val cur = !inDecoder && st.rxMode != 0xFF && st.rxMode == rx
                    Button(onClick = { modes = false; scope.launch { model.messages.setMode(0xFF, 0, rx) } },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (cur) Pal.okBg else Pal.prim)) { Text(name) }
                }
                // le décodeur gardé sur ce VFO : le poste reste sur ses VFO (l'écran
                // d'un décodeur se choisit dans le volet Décodage)
                val vfo = panel.active
                if (st.vfoDec >= 0 && st.twoVfo && hasPanel && vfo in 0..1) {
                    Text(L("Décodeur sur le VFO {}", "AB"[vfo]), color = ScrLabel, fontSize = 12.sp)
                    val curIdx = if (st.vfoDecVfo == vfo) st.vfoDecIdx else -1
                    (listOf(L("Aucun")) + (if (st.model == 5) RadioStatus.VFO_DECODERS.take(1) else RadioStatus.VFO_DECODERS)).chunked(4).forEachIndexed { row, names ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            names.forEachIndexed { j, name ->
                                val idx = row * 4 + j - 1
                                val cur = idx == curIdx
                                OutlinedButton(onClick = {
                                        modes = false
                                        // « Aucun » ne touche pas au décodeur gardé par l'autre VFO
                                        if (idx >= 0 || curIdx >= 0) scope.launch {
                                            model.messages.vfoDec(RadioStatus.vfoDecValue(vfo, idx)) }
                                    },
                                    modifier = Modifier.weight(1f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        if (cur) 2.dp else 1.dp, if (cur) Pal.ok else Pal.line),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp)) {
                                    Text(name, fontSize = 11.sp, maxLines = 1,
                                        color = if (cur) Pal.ok else Pal.txt)
                                }
                            }
                        }
                    }
                    Text(L("Les trames s'affichent ici et dans Décodage. L'écran d'un décodeur : volet Décodage."),
                        color = ScrLabel, fontSize = 11.sp)
                } else if (st.vfoDec >= 0) {
                    Text(if (st.twoVfo) L("Décodeur sur VFO : VFO A ou B seulement.")
                         else L("Décodeur sur un VFO : mettre le poste en deux VFO (Display → 2 VFO). ") +
                              L("L'écran d'un décodeur : volet Décodage."),
                        color = ScrLabel, fontSize = 12.sp)
                } else Text(L("Décodeurs"), color = ScrLabel, fontSize = 12.sp)
                if (st.vfoDec < 0) RadioStatus.SWITCHABLE.chunked(4).forEachIndexed { row, names ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        names.forEachIndexed { j, name ->
                            val k = row * 4 + j
                            OutlinedButton(onClick = { modes = false; scope.launch { model.messages.setMode(k) } },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp)) {
                                Text(name, fontSize = 11.sp, maxLines = 1,
                                    color = if (inDecoder && st.kind == k) ScrGreen else Pal.txt)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { OutlinedButton(onClick = { modes = false }) { Text(L("Fermer")) } })
}


/** Une couleur du poste (RGB565) dans le thème : le blanc suit le texte, le reste s'assombrit sur fond clair. */
private fun c565(v: Int): Color {
    val r = ((v shr 11) and 31) * 255 / 31; val g = ((v shr 5) and 63) * 255 / 63; val b = (v and 31) * 255 / 31
    if (r > 200 && g > 200 && b > 200) return Pal.txt
    if (r in 120..180 && g in 120..180 && b in 120..180) return Pal.dim
    val k = if (Pal.light) 0.55f else 1f
    return Color((r * k).toInt(), (g * k).toInt(), (b * k).toInt())
}

/** L'écran satellites du poste : la liste des passages, ou le satellite suivi sur la carte du ciel. */
@Composable
private fun SatPanel(s: fr.f4dvk.rd55sstv.link.SatScr) {
    Column(Modifier.widthIn(max = 380.dp).fillMaxWidth()
        .clip(RoundedCornerShape(10.dp)).background(ScrBg)
        .border(1.dp, ScrLine, RoundedCornerShape(10.dp)).padding(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.background(ScrCyan, RoundedCornerShape(3.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text("SAT", color = Pal.onAcc, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text(s.title, color = Pal.txt, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.weight(1f))
            Text(s.clock, color = ScrLabel, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
        }
        if (s.status.isNotEmpty()) Text(radioText(s.status), color = c565(s.statusColor), fontSize = 13.sp,
            maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(6.dp))
        if (s.view == 0) {
            if (s.rows.isEmpty()) Text("…", color = ScrLabel, fontSize = 13.sp)
            s.rows.take(s.nrows).forEachIndexed { i, r ->
                val on = i == s.sel
                Row(Modifier.fillMaxWidth().padding(vertical = 1.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (on) ScrCyan.copy(alpha = 0.16f) else Color.Transparent)
                    .padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.name, color = if (on) Pal.txt else ScrLabel, fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1.2f))
                    Text(radioText(r.whenTxt), color = c565(r.color), fontSize = 14.sp, fontFamily = FontFamily.Monospace,
                        maxLines = 1, modifier = Modifier.weight(1f))
                    Text(r.info, color = ScrLabel, fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                }
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            // la carte du ciel : nord en haut, horizon au bord, zénith au centre
            val grid = ScrLine; val track = ScrCyan; val lab = ScrLabel
            val okC = ScrGreen; val warnC = ScrAmber; val badC = ScrRed; val satC = ScrMagenta; val edge = Pal.txt
            val west = if (Lang.en) "W" else "O"
            androidx.compose.foundation.Canvas(Modifier.weight(1f).aspectRatio(1f)) {
                val c = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2)
                val rad = size.minDimension / 2 - 14.dp.toPx()
                fun at(az: Int, el: Int): androidx.compose.ui.geometry.Offset {
                    val d = rad * (90 - el.coerceIn(0, 90)) / 90f
                    val a = Math.toRadians(az.toDouble())
                    return androidx.compose.ui.geometry.Offset(c.x + d * Math.sin(a).toFloat(), c.y - d * Math.cos(a).toFloat())
                }
                val st = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
                for (k in 1..3) drawCircle(if (k == 3) lab else grid, rad * k / 3f, c, style = st)
                drawLine(grid, androidx.compose.ui.geometry.Offset(c.x - rad, c.y), androidx.compose.ui.geometry.Offset(c.x + rad, c.y), 1.dp.toPx())
                drawLine(grid, androidx.compose.ui.geometry.Offset(c.x, c.y - rad), androidx.compose.ui.geometry.Offset(c.x, c.y + rad), 1.dp.toPx())
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(255, (lab.red * 255).toInt(), (lab.green * 255).toInt(), (lab.blue * 255).toInt())
                    textSize = 11.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true }
                drawContext.canvas.nativeCanvas.apply {
                    drawText("N", c.x, c.y - rad - 3.dp.toPx(), paint)
                    drawText("S", c.x, c.y + rad + 12.dp.toPx(), paint)
                    drawText("E", c.x + rad + 8.dp.toPx(), c.y + 4.dp.toPx(), paint)
                    drawText(west, c.x - rad - 8.dp.toPx(), c.y + 4.dp.toPx(), paint)
                }
                val pts = s.pts.take(s.npts)
                for (i in 1 until pts.size)
                    drawLine(track, at(pts[i - 1].first, pts[i - 1].second), at(pts[i].first, pts[i].second), 2.dp.toPx())
                pts.firstOrNull()?.let { drawCircle(okC, 4.dp.toPx(), at(it.first, it.second)) }
                pts.lastOrNull()?.let { if (pts.size > 1) drawCircle(badC, 4.dp.toPx(), at(it.first, it.second)) }
                s.heard.take(s.nheard).forEach { h ->
                    drawCircle(if (h.lv <= 12) okC else if (h.lv <= 18) warnC else badC, 3.dp.toPx(), at(h.az, h.el)) }
                if (s.up) {
                    drawCircle(edge, 7.dp.toPx(), at(s.az, s.el))
                    drawCircle(satC, 5.dp.toPx(), at(s.az, s.el))
                }
            }
            // le niveau du récepteur : la lecture S, les segments du bas vers le haut, les dBm
            Column(Modifier.width(58.dp).fillMaxHeight().padding(start = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val live = s.rx >= 2
                Text(s.sRead, color = if (s.rx == 3) ScrRed else if (live) ScrGreen else ScrLabel,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (k in 21 downTo 0) Box(Modifier.weight(1f).width(26.dp).background(when {
                        k < s.lit && s.rx == 1 -> ScrDim
                        k < s.lit -> if (k < 12) ScrGreen else if (k < 18) ScrAmber else ScrRed
                        k == s.peak - 1 -> ScrLabel
                        else -> ScrLine }))
                }
                Text(s.dbm, color = ScrLabel, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
            }
        }
        Spacer(Modifier.height(6.dp))
        s.lines.forEachIndexed { i, l ->
            if (l.isNotEmpty()) Text(radioText(l), color = c565(s.lineColors.getOrElse(i) { 0xFFFF }),
                fontSize = if (s.lineBig and (1 shl i) != 0) 20.sp else 14.sp,
                fontWeight = if (s.lineBig and (1 shl i) != 0) FontWeight.Bold else FontWeight.Normal,
                fontFamily = FontFamily.Monospace, maxLines = 1)
        }
    }
}
