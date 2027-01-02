package fr.f4dvk.rd55sstv

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.f4dvk.rd55sstv.link.DecEntry
import fr.f4dvk.rd55sstv.link.place
import fr.f4dvk.rd55sstv.link.geoFrom
import fr.f4dvk.rd55sstv.link.acarsMessage
import fr.f4dvk.rd55sstv.link.LinkState
import fr.f4dvk.rd55sstv.link.RadioStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Navy get() = Pal.bg
private val Panel get() = Pal.card
private val Blue get() = Pal.prim
private val Orange get() = Pal.acc2
private val Dim get() = Pal.dim

/** Couleurs des lignes declog (DL_* de declog.h), thème HUD du poste. */
private fun lineColor(c: Int): Color = decLineColor(c)

internal fun decLineColor(c: Int): Color = when (c) {
    1 -> Pal.txt            // TITLE
    2 -> Orange                 // POS
    3 -> Pal.acc      // INFO
    4 -> Pal.bad      // WARN
    5 -> Dim                    // DIM
    6 -> Pal.acc      // ALT
    7 -> Pal.ok      // MOVE
    8 -> Pal.warn      // METEO
    9 -> Pal.mag      // TIME
    else -> Pal.txt   // TEXT
}

/**
 * Bandeau d'état du poste : fréquence en cours, RSSI avec petit S-mètre,
 * mode actif. Grisé quand l'état n'est plus frais (liaison chargée ou
 * coupée) — le poste n'envoie l'état que lorsque rien d'autre n'attend.
 */
@Composable
fun StatusStrip(status: RadioStatus, connected: Boolean,
                onSetFreq: ((Long) -> Unit)? = null) {
    val stale = !connected || status.at == 0L ||
        System.currentTimeMillis() - status.at > 3_000
    val fg = if (stale) Dim else Pal.txt
    var pad by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(horizontalAlignment = Alignment.End) {
            // même écriture que l'écran du poste, sans l'unité (elle rognait le
            // niveau en dBm sur un téléphone étroit) : 144.800 (point, kHz sur
            // trois chiffres, les centièmes de kHz seulement s'ils existent) ;
            // un appui ouvre le pavé numérique pour retuner le poste
            val mhz = status.freqHz / 1_000_000
            val khz = (status.freqHz % 1_000_000) / 1_000
            val hz = status.freqHz % 1_000
            Text(
                when {
                    status.at == 0L -> "---.---"
                    hz == 0L -> "%d.%03d".format(mhz, khz)
                    else -> "%d.%03d%02d".format(mhz, khz, hz / 10)
                },
                color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false,
                modifier = Modifier.clickable(enabled = connected && onSetFreq != null) {
                    pad = true
                })
            Text(
                when {
                    status.at == 0L -> ""
                    status.sstvTx -> "TX SSTV ${status.sstvPct}%"
                    status.rxMode != 0xFF -> {           // canal FM : FM/DISC W/N, AM
                        val m = when (status.modulation) {
                            1 -> if (status.narrow) "DISC N" else "DISC W"
                            2 -> "AM"
                            else -> if (status.narrow) "FM N" else "FM W"
                        }
                        // décodeur d'arrière-plan (APRS en FM) : ajouté à côté
                        if (status.decoderOn && status.kind != 0xFF)
                            "$m · ${RadioStatus.kindName(status.kind)}" else m
                    }
                    else -> RadioStatus.kindName(status.kind)
                },
                color = if (status.sstvTx && !stale) Orange else Dim, fontSize = 10.sp)
        }
        if (status.at != 0L) Column(horizontalAlignment = Alignment.Start) {
            Text("${status.rssi} dBm", color = fg, fontSize = 11.sp,
                fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
            // petit S-mètre : -127 dBm -> vide, -50 dBm -> plein (8 barres)
            val bars = (((status.rssi + 127) * 8) / 77).coerceIn(0, 8)
            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                for (i in 0 until 8) Box(Modifier.width(4.dp).height((4 + i).dp)
                    .background(if (i < bars && !stale)
                        (if (i < 5) Pal.ok else Orange)
                    else Panel, RoundedCornerShape(1.dp)))
            }
        }
    }
    if (pad && onSetFreq != null) FreqPad(
        onDismiss = { pad = false },
        onApply = { hz -> pad = false; onSetFreq(hz) })
}

/**
 * Pavé numérique de saisie de fréquence (appui sur la fréquence du bandeau) :
 * chiffres, point, effacement — comme l'entrée « # » du poste. La nouvelle
 * fréquence s'applique au mode en cours (FM ou décodeur).
 */
@Composable
internal fun FreqPad(onDismiss: () -> Unit, onApply: (Long) -> Unit) {
    var s by remember { mutableStateOf("") }
    val mhz = s.toDoubleOrNull()
    val ok = mhz != null && mhz in 18.0..1300.0
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text(L("Nouvelle fréquence"), color = Pal.txt, fontSize = 17.sp) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()) {
                Text(if (s.isEmpty()) "–.– MHz" else "$s MHz",
                    color = when { s.isEmpty() -> Dim; ok -> Pal.txt; else -> Orange },
                    fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace)
                Spacer(Modifier.height(12.dp))
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"),
                       listOf("7", "8", "9"), listOf(".", "0", "⌫")).forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        r.forEach { k ->
                            OutlinedButton(onClick = {
                                    when (k) {
                                        "⌫" -> if (s.isNotEmpty()) s = s.dropLast(1)
                                        "." -> if (s.isNotEmpty() && !s.contains('.')) s += "."
                                        else -> if (s.length < 10) s += k
                                    }
                                },
                                modifier = Modifier.width(72.dp)) {
                                Text(k, fontSize = 20.sp, color = Pal.txt)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(Math.round(mhz!! * 1_000_000)) }, enabled = ok,
                colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text(L("Régler")) }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text(L("Annuler")) } })
}

/** Chips : le réglage en cours du poste ressort en vert (comme « Connecté »). */
@Composable
private fun chipGreen() = androidx.compose.material3.FilterChipDefaults.filterChipColors(
    selectedContainerColor = Pal.okBg,
    selectedLabelColor = Pal.txt)

/**
 * Télécommande des décodeurs : choisir le mode bascule le POSTE (son écran
 * suit), la liste reflète ce qu'il décode. Tout le décodage reste dans le
 * RD-55 ; l'appli n'affiche que ses résultats (miroir declog).
 */
@Composable
fun DecodeScreen(model: MainViewModel) {
    val ui by model.messages.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val connected = ui.link == LinkState.Connected
    val fmt = remember { java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE) }

    // un décodeur ouvert : son écran, disposé comme celui du poste
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(-1) }
    if (open >= 0) {
        DecoderPage(model, open, fmt) { open = -1 }
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(8.dp))

        // ---- les décodeurs, en tuiles comme le menu du poste ----
        val run = runningKind(ui.status, connected)
        RadioStatus.SWITCHABLE.indices.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    val on = run == k
                    val n = ui.decoded.count { it.kind == k }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (on) DEC_TINT[k].copy(alpha = 0.30f) else Panel)
                            .border(if (on) 2.dp else 1.dp, if (on) DEC_TINT[k] else Pal.line,
                                RoundedCornerShape(10.dp))
                            .clickable { open = k }.padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(26.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                            .background(DEC_TINT[k]))
                        Spacer(Modifier.height(6.dp))
                        Text(RadioStatus.KINDS[k], color = Pal.txt, fontSize = 13.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(if (on) L("en marche") else if (n > 0) L("{} trame(s)", n) else "—",
                            color = if (on) Pal.ok else Dim, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        Text(L("Toucher un décodeur ouvre son écran : mise en marche, fréquence, dernière trame."),
            color = Dim, fontSize = 12.sp)
        if (ui.note.isNotEmpty())
            Text(ui.note, color = Pal.bad, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))

        // ---- VFO du poste : fréquence et réception, comme sur sa façade ----
        var freqText by remember { androidx.compose.runtime.mutableStateOf("") }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(Panel).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = freqText, onValueChange = { freqText = it },
                    label = { Text(L("Fréquence (MHz)"), fontSize = 12.sp) },
                    placeholder = { Text("144.800") },
                    singleLine = true, enabled = connected,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    modifier = Modifier.weight(1f))
                Button(onClick = {
                        val mhz = freqText.trim().replace(',', '.').toDoubleOrNull()
                        if (mhz != null && mhz in 18.0..1300.0) scope.launch {
                            // la fréquence s'applique au mode en cours (décodeur
                            // ou FM) ; le poste retient et commute son écran
                            model.messages.setMode(ui.status.tuneKind,
                                Math.round(mhz * 1_000_000))
                        }
                    },
                    enabled = connected && freqText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
                    Text(L("Régler"))
                }
            }
            // réception du canal FM : modulation et largeur (valable aussi
            // pendant l'APRS d'arrière-plan, qui tourne en FM) ; le réglage
            // en cours est en vert, comme sur le poste
            val fm = ui.status.rxMode != 0xFF
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("FM", "DISC", "AM").forEachIndexed { m, name ->
                    FilterChip(selected = fm && ui.status.modulation == m,
                        onClick = { scope.launch {
                            model.messages.setMode(0xFF, 0,
                                m or (if (ui.status.narrow) 0x10 else 0)) } },
                        enabled = connected, colors = chipGreen(),
                        label = { Text(name, maxLines = 1) })
                }
                Spacer(Modifier.weight(1f))
                FilterChip(selected = fm && !ui.status.narrow,
                    onClick = { scope.launch { model.messages.setMode(0xFF, 0,
                        ui.status.modulation) } },
                    enabled = connected, colors = chipGreen(),
                    label = { Text("W", maxLines = 1) })
                FilterChip(selected = fm && ui.status.narrow,
                    onClick = { scope.launch { model.messages.setMode(0xFF, 0,
                        ui.status.modulation or 0x10) } },
                    enabled = connected, colors = chipGreen(),
                    label = { Text("N", maxLines = 1) })
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(L("%d trame(s)").format(ui.decoded.size), color = Dim, fontSize = 12.sp,
                modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { model.messages.clearDecoded() },
                enabled = ui.decoded.isNotEmpty()) { Text(L("Effacer")) }
        }
        if (ui.decoded.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (connected) L("En attente de trames décodées…")
                     else L("Connectez la liaison (bouton en haut)."),
                    color = Dim, fontSize = 14.sp)
            }
        } else LazyColumn(Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ui.decoded, key = { System.identityHashCode(it) }) { e ->
                DecCard(e, fmt)
            }
        }
    }
}

/** La couleur de chaque décodeur, celle de son bandeau sur le poste. */
private val DEC_TINT = listOf(
    Color(0xFFFF7043), Color(0xFF5BD68A), Color(0xFFFFC14D), Color(0xFF4FC3F7),
    Color(0xFFB388FF), Color(0xFF64B5F6), Color(0xFF26C6DA), Color(0xFFF06292))

/** Les fréquences habituelles de chaque décodeur (Hz) : des points de départ. */
private val DEC_FREQS = listOf(
    listOf(406_025_000L, 406_028_000L, 406_031_000L, 406_037_000L, 406_040_000L),   // SARSAT
    listOf(144_800_000L, 145_825_000L),                                             // APRS (Europe, ISS)
    listOf(439_987_500L, 466_025_000L, 466_050_000L, 466_075_000L),                 // POCSAG
    listOf(401_000_000L, 402_000_000L, 403_000_000L, 404_000_000L, 405_000_000L),                 // SONDE
    listOf(144_500_000L, 145_800_000L),                                             // SSTV
    listOf(433_920_000L),                                                           // ISM
    listOf(161_975_000L, 162_025_000L),                                             // MARINE (AIS)
    listOf(131_525_000L, 131_725_000L, 131_825_000L))                               // ACARS

/** Le décodeur que le poste fait tourner (plein écran ou sur un VFO), -1 aucun. */
private fun runningKind(st: RadioStatus, connected: Boolean): Int =
    if (connected && st.at != 0L && st.kind != 0xFF) st.kind else -1

private fun mhzText(hz: Long): String =
    "%.4f".format(java.util.Locale.US, hz / 1e6).trimEnd('0').let { if (it.endsWith(".")) it + "0" else it }

/**
 * L'écran d'un décodeur, disposé comme celui du poste : bandeau à la couleur
 * du mode, fréquence et niveau, mise en marche (plein écran du poste ou sur
 * un VFO), fréquences habituelles, la dernière trame en grand avec sa
 * boussole, puis l'historique de ce décodeur seul.
 */
@Composable
private fun DecoderPage(model: MainViewModel, kind: Int, fmt: java.text.SimpleDateFormat,
                        onBack: () -> Unit) {
    val ui by model.messages.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val connected = ui.link == LinkState.Connected
    val st = ui.status
    val running = runningKind(st, connected) == kind
    val onVfo = running && st.vfoDecOn
    val tint = DEC_TINT[kind]
    val name = RadioStatus.KINDS[kind]
    // cap et distance : ceux du poste ; sans eux (GPS du poste pas calé), comptés
    // depuis la position du téléphone quand elle est lue et récente
    val fix by PhonePosition.fix.collectAsStateWithLifecycle()
    val raw = ui.decoded.filter { it.kind == kind }
    val here = fix?.takeIf { System.currentTimeMillis() - it.at < 15 * 60_000L }
    val entries = remember(raw, here?.lat, here?.lon) {
        if (here == null) raw else raw.map { it.geoFrom(here.lat, here.lon) } }
    // la dernière boussole comptée depuis le téléphone est gardée : sa position
    // peut vieillir ou ne plus être lue sans que la boussole s'efface
    var phoneGeo by remember(kind) { mutableStateOf<DecEntry?>(null) }
    fun fromPhone(e: DecEntry): Boolean {
        val i = entries.indexOf(e); return (i >= 0 && e.hasGeo && !raw[i].hasGeo) || e === phoneGeo }
    entries.firstOrNull { it.hasGeo }?.let { g ->
        val i = entries.indexOf(g)
        if (i >= 0 && !raw[i].hasGeo && phoneGeo != g) phoneGeo = g }
    androidx.activity.compose.BackHandler { onBack() }

    // le bandeau s'allume à chaque trame, comme sur le poste
    val newest = entries.firstOrNull()?.at ?: 0L
    var flash by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(newest) {
        if (newest != 0L && System.currentTimeMillis() - newest < 1500) { flash = true; delay(600); flash = false }
    }
    // le son du poste dans le téléphone pendant le décodage (postes qui l'envoient
    // par la liaison : RM-08, HA2) ; la demande est répétée tant qu'il est écouté
    val canHear = st.model == 4 || st.model == 5
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var route by remember { mutableStateOf(-1) }
    var audio by remember { mutableStateOf(false) }
    var audioNote by remember { mutableStateOf("") }
    var hearing by remember { mutableStateOf(-1) }      // -1 pas encore su, 0 rien ne vient, 1 le son arrive
    val bridge = remember { fr.f4dvk.rd55sstv.link.AudioBridge() }
    DisposableEffect(Unit) {
        onDispose {
            if (bridge.running) {
                bridge.stop(); model.messages.onAudio = null
                scope.launch { model.messages.ptt(false, false) }
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(audio, connected) {
        if (audio && connected) {
            // les blocs comptés : l'écran dit si le poste envoie vraiment du son
            val got = java.util.concurrent.atomic.AtomicInteger(0)
            model.messages.onAudio = { bridge.feed(it); got.incrementAndGet() }
            hearing = -1
            while (true) {
                model.messages.ptt(false, true, false); delay(1500)
                hearing = if (got.getAndSet(0) > 0) 1 else 0
                route = bridge.route
            }
        } else hearing = -1
    }
    var pad by remember { mutableStateOf(false) }
    // une fréquence : au décodeur en marche (FM s'il est gardé sur un VFO, son
    // nom ouvrirait l'écran du poste) ; arrêté, elle le met en marche plein écran
    val tune: (Long) -> Unit = { hz ->
        scope.launch { model.messages.setMode(if (running) st.tuneKind else kind, hz) } }
    if (pad) FreqPad(onDismiss = { pad = false }) { hz -> pad = false; tune(hz) }

    Column(Modifier.fillMaxSize()) {
        // ---- bandeau du titre ----
        Row(Modifier.fillMaxWidth().background(if (flash) tint else tint.copy(alpha = 0.28f))
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = if (flash) Navy else Pal.txt, fontSize = 26.sp,
                modifier = Modifier.clickable { onBack() }.padding(horizontal = 10.dp))
            Text(name, color = if (flash) Navy else Pal.txt, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (running && st.freqHz > 0) {
                Text(mhzText(st.freqHz), color = if (flash) Navy else Orange, fontSize = 20.sp,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Text(" MHz", color = if (flash) Navy else Dim, fontSize = 11.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(tint))

        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // ---- état, comme la ligne sous le titre du poste ----
            item {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(5.dp))
                        .background(if (running) Pal.ok else Dim))
                    Text("  " + when {
                            !connected -> L("Poste non connecté")
                            onVfo && st.vfoDecVfo in 0..1 -> L("En marche sur le VFO {}", "AB"[st.vfoDecVfo])
                            running -> L("En marche, plein écran du poste")
                            else -> L("Arrêté")
                        }, color = if (running) Pal.ok else Dim, fontSize = 14.sp,
                        modifier = Modifier.weight(1f))
                    if (running && st.rssi != 0)
                        Text("${st.rssi} dBm", color = Pal.txt, fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace)
                }
            }
            // ---- mise en marche : un seul choix ----
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Panel)
                        .padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val vfoIdx = RadioStatus.VFO_DECODERS.indexOf(name)
                    val vfoOk = st.vfoDec >= 0 && st.twoVfo && vfoIdx >= 0 && (st.model != 5 || vfoIdx == 0)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val full = running && !onVfo
                        OutlinedButton(onClick = { scope.launch {
                                // gardé sur un VFO : le réglage est d'abord rendu
                                if (onVfo) model.messages.vfoDec(0)
                                model.messages.setMode(kind) } },
                            enabled = connected, modifier = Modifier.weight(1.4f),
                            border = androidx.compose.foundation.BorderStroke(
                                if (full) 2.dp else 1.dp, if (full) Pal.ok else Pal.line),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)) {
                            Text(L("Plein écran"), color = if (full) Pal.ok else Pal.txt,
                                fontSize = 13.sp, maxLines = 1)
                        }
                        if (vfoOk) for (v in 0..1) {
                            val cur = onVfo && st.vfoDecVfo == v
                            OutlinedButton(onClick = { scope.launch {
                                    // le poste quitte d'abord l'écran d'un décodeur
                                    if (st.kind != 0xFF && !st.vfoDecOn) model.messages.setMode(0xFF)
                                    model.messages.vfoDec(RadioStatus.vfoDecValue(v, vfoIdx)) } },
                                enabled = connected, modifier = Modifier.weight(1f),
                                border = androidx.compose.foundation.BorderStroke(
                                    if (cur) 2.dp else 1.dp, if (cur) Pal.ok else Pal.line),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)) {
                                Text("VFO ${"AB"[v]}", color = if (cur) Pal.ok else Pal.txt,
                                    fontSize = 13.sp, maxLines = 1)
                            }
                        }
                        OutlinedButton(onClick = { scope.launch {
                                if (onVfo) model.messages.vfoDec(0) else model.messages.setMode(0xFF) } },
                            enabled = connected && running, modifier = Modifier.weight(1f),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)) {
                            Text(L("Arrêter"), fontSize = 13.sp, maxLines = 1)
                        }
                    }
                    Text(if (vfoOk) L("Plein écran : le poste passe sur l'écran du décodeur. VFO : il reste sur ses VFO et décode sur celui choisi.")
                         else L("Le poste passe sur l'écran du décodeur ; « Arrêter » le ramène en FM."),
                        color = Dim, fontSize = 11.sp)
                    // les fréquences habituelles du mode, puis une autre au clavier
                    Row(Modifier.fillMaxWidth().horizontalScrollRow(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DEC_FREQS[kind].forEach { hz ->
                            FilterChip(selected = running && st.freqHz == hz, onClick = { tune(hz) },
                                enabled = connected, colors = chipGreen(),
                                label = { Text(mhzText(hz), maxLines = 1) })
                        }
                        FilterChip(selected = false, onClick = { pad = true }, enabled = connected,
                            label = { Text(L("Autre…"), maxLines = 1) })
                    }
                    if (canHear) Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                                if (audio) {
                                    bridge.stop(); audio = false; audioNote = ""
                                    model.messages.onAudio = null
                                    scope.launch { model.messages.ptt(false, false) }
                                } else { audioNote = bridge.start(ctx) ?: ""; audio = bridge.running }
                            }, enabled = connected,
                            border = androidx.compose.foundation.BorderStroke(
                                if (audio) 2.dp else 1.dp, if (audio) Pal.ok else Pal.line)) {
                            Text(if (audio) L("Son : oui") else L("Son : non"), fontSize = 13.sp,
                                color = if (audio) Pal.ok else Pal.txt)
                        }
                        Text(when {
                                audioNote.isNotEmpty() -> audioNote
                                audio && hearing == 1 && route == 2 -> L("Le poste envoie le son, mais Android le joue sur un appareil Bluetooth.")
                                audio && hearing == 1 -> L("Le poste envoie le son.")
                                audio && hearing == 0 && !running -> L("Rien ne vient : décodeur arrêté, le poste est en FM et son squelch est fermé.")
                                audio && hearing == 0 -> L("Rien ne vient du poste : haut-parleur coupé (MUET, touche 1) ou squelch fermé.")
                                else -> L("Écouter dans le téléphone ce que le poste reçoit.")
                            }, color = when {
                                audioNote.isNotEmpty() -> Pal.bad
                                audio && hearing == 1 && route == 2 -> Pal.warn
                                audio && hearing == 1 -> Pal.ok
                                audio && hearing == 0 -> Pal.warn
                                else -> Dim }, fontSize = 11.sp)
                    }
                    if (kind == 4) Text(L("L'image reçue s'affiche dans le volet RX SSTV."),
                        color = Dim, fontSize = 11.sp)
                }
            }
            // ---- la dernière trame en grand, sa boussole à droite ----
            // ACARS : un message de plusieurs blocs ne fait qu'une fiche, celle de
            // son premier bloc (l'en-tête en clair) à l'heure du dernier
            val groups = if (kind == 7) fr.f4dvk.rd55sstv.link.acarsGroups(entries, ui.acars) else emptyList()
            val last = if (kind == 7) groups.firstOrNull()?.let { g ->
                    if (g.info === g.head) g.head else g.info.copy(at = g.head.at, rssi = g.head.rssi) }
                else entries.firstOrNull()
            item {
                if (last == null)
                    Text(if (running) L("en écoute…") else L("Aucune trame de ce décodeur pour l'instant."),
                        color = Dim, fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Panel)
                        .border(1.dp, if (flash) Pal.warn else Pal.line, RoundedCornerShape(8.dp))) {
                    Row(Modifier.fillMaxWidth().background(Pal.card2).padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(last.lines.firstOrNull()?.text?.trim().orEmpty(), color = Pal.txt,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (last.count > 1) Text("x${last.count}", color = Pal.warn, fontSize = 14.sp)
                    }
                    Row(Modifier.padding(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            // ACARS : le bloc entier reçu du poste remplace les trois ou
                            // quatre lignes de texte de la fiche, avec les autres blocs
                            // du même message
                            val blk = if (kind == 7) ui.acars[last.key] else null
                            // « to be continued » : l'en-tête du texte complet le dit déjà
                            last.lines.drop(1).filter { blk == null || (it.color != 0 &&
                                    !(it.color == 9 && it.text.contains("continued"))) }.forEach { l ->
                                Text(l.text, color = lineColor(l.color), fontSize = 15.sp,
                                    fontFamily = FontFamily.Monospace)
                            }
                            if (blk != null) AcarsFull(acarsMessage(ui.acars.values, blk))
                            Text(fmt.format(java.util.Date(last.at)) +
                                    (if (last.rssi != 0) "  ·  ${last.rssi} dBm" else ""),
                                color = Dim, fontSize = 12.sp)
                        }
                        // la boussole reste : celle de la trame, sinon celle de la
                        // dernière trame qui portait une position, sous son nom
                        val geo = if (last.hasGeo) last else entries.firstOrNull { it.hasGeo }
                            ?: phoneGeo ?: ui.lastGeo[kind]
                        if (geo == null && here == null && last.place() != null)
                            Text(L("Cap et distance : lire la position du téléphone (volet Relais)."),
                                color = Dim, fontSize = 11.sp, modifier = Modifier.width(110.dp))
                        if (geo != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("N", color = Pal.warn, fontSize = 11.sp)
                            Compass(geo.brg)
                            Text("%03d°".format(geo.brg), color = Pal.mag, fontSize = 18.sp,
                                fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            Text(if (geo.distM >= 1000) "%.1f km".format(geo.distM / 1000.0)
                                 else "${geo.distM} m", color = Pal.acc, fontSize = 15.sp,
                                fontFamily = FontFamily.Monospace)
                            if (geo !== last) Text(geo.lines.firstOrNull()?.text?.trim().orEmpty().take(14),
                                color = Dim, fontSize = 11.sp)
                            if (fromPhone(geo)) Text(L("du téléphone"), color = Dim, fontSize = 11.sp)
                        }
                    }
                }
            }
            // ---- l'historique de ce décodeur ----
            if (kind == 7) {
                if (groups.size > 1) {
                    item { Text(L("Messages précédents"), color = Dim, fontSize = 12.sp) }
                    items(groups.drop(1), key = { System.identityHashCode(it.head) }) { g -> AcarsCard(g, fmt) }
                }
            } else if (entries.size > 1) {
                item { Text(L("Trames précédentes"), color = Dim, fontSize = 12.sp) }
                items(entries.drop(1), key = { System.identityHashCode(it) }) { e ->
                    DecCard(e, fmt, if (kind == 7) ui.acars[e.key]?.text else null) }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }
}

/** La boussole de la fiche du poste : l'anneau, ses repères, l'aiguille vers le cap. */
@Composable
private fun Compass(brg: Int, side: androidx.compose.ui.unit.Dp = 84.dp) {
    val ring = Dim; val tick = Pal.acc; val north = Pal.warn; val needle = Pal.mag; val hub = Pal.txt
    androidx.compose.foundation.Canvas(Modifier.width(side).height(side)) {
        val c = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2)
        val r = size.width / 2 - 3f
        val w = if (side < 70.dp) 0.6f else 1f         // traits plus fins sur la petite
        fun at(deg: Double, d: Float) = androidx.compose.ui.geometry.Offset(
            c.x + d * kotlin.math.sin(Math.toRadians(deg)).toFloat(),
            c.y - d * kotlin.math.cos(Math.toRadians(deg)).toFloat())
        drawCircle(ring, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
        for (a in 0 until 360 step 30)
            drawLine(if (a == 0) north else tick, at(a.toDouble(), if (a % 90 == 0) r * 0.74f else r * 0.87f),
                at(a.toDouble(), r), strokeWidth = 3f * w)
        val tip = at(brg.toDouble(), r * 0.78f)
        drawLine(needle, c, tip, strokeWidth = 7f * w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        for (d in listOf(-150.0, 150.0))
            drawLine(needle, tip, androidx.compose.ui.geometry.Offset(
                tip.x + r * 0.28f * kotlin.math.sin(Math.toRadians(brg + d)).toFloat(),
                tip.y - r * 0.28f * kotlin.math.cos(Math.toRadians(brg + d)).toFloat()),
                strokeWidth = 7f * w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(hub, 5f, c)
    }
}

@Composable
private fun AcarsFull(msg: List<fr.f4dvk.rd55sstv.link.AcarsBlock>) {
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    val whole = fr.f4dvk.rd55sstv.link.acarsJoin(msg)
    val text = fr.f4dvk.rd55sstv.link.acmsLayout(whole)
    val head = fr.f4dvk.rd55sstv.link.acmsHead(whole)
    val open = msg.lastOrNull()?.more == true
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((if (msg.size > 1) L("Message complet : %d blocs").format(msg.size) else L("Texte complet")) +
                    (if (open) L(" — suite attendue") else ""),
                color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { clip.setText(androidx.compose.ui.text.AnnotatedString(text)) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
                Text(L("Copier"), fontSize = 12.sp)
            }
        }
        // rapport de surveillance d'un Airbus : son en-tête en clair
        if (head != null) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (head.report.isNotEmpty())
                Text(L("Rapport %s · %s").format(head.report, head.type) +
                        (fr.f4dvk.rd55sstv.link.acmsTitle(head.type, head.report)?.let { " · " + L(it) } ?: ""),
                    color = Pal.acc, fontSize = 14.sp)
            Text(L("%s · vol %s · %s → %s").format(head.reg, head.flight, head.from, head.to),
                color = Pal.txt, fontSize = 14.sp)
            Text(if (head.year.isEmpty()) L("%s %s à %s UTC").format(head.day, head.month, head.time)
                 else L("%s %s 20%s à %s UTC").format(head.day, head.month, head.year, head.time),
                color = Pal.mag, fontSize = 14.sp)
            if (head.altFt.isNotEmpty())
                Text(L("Température totale %s °C · %s ft · Mach %s").format(head.tat, head.altFt, head.mach),
                    color = Pal.acc, fontSize = 14.sp)
            if (head.reason.isNotEmpty())
                Text(L("Motif : %s").format(head.reason), color = Pal.warn, fontSize = 14.sp)
        }
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(text, color = Pal.txt, fontSize = 14.sp, fontFamily = FontFamily.Monospace,
                softWrap = !text.contains('\n'),
                modifier = if (text.contains('\n')) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
        }
    }
}

/** Un message ACARS de l'historique : l'avion et le vol, l'heure ; ce qu'il
 *  est, en une ligne ; ce que le poste en a lu ; puis le texte entier dans
 *  son cadre. Un message vide (test de liaison, accusé) tient en une ligne. */
@Composable
private fun AcarsCard(g: fr.f4dvk.rd55sstv.link.AcarsGroup, fmt: java.text.SimpleDateFormat) {
    val e = g.info
    val whole = fr.f4dvk.rd55sstv.link.acarsJoin(g.blocks)
    val text = if (g.blocks.isEmpty()) e.lines.filter { it.color == 0 }.joinToString("\n") { it.text }
               else fr.f4dvk.rd55sstv.link.acmsLayout(whole)
    val what = e.lines.drop(1).filter { it.color == 5 }.joinToString(" · ") { it.text.trim() }
    val state = buildList {
        if (g.blocks.size > 1) add(L("%d blocs").format(g.blocks.size))
        if (g.blocks.lastOrNull()?.more == true) add(L("suite attendue"))
        if (e.lines.any { it.color == 9 && it.text.contains("corrected") }) add(L("corrigé"))
    }.joinToString(" · ")
    val read = e.lines.drop(1).filter { it.color != 0 && it.color != 5 &&
        !(it.color == 9 && (it.text.contains("continued") || it.text.contains("corrected"))) &&
        !(it.color == 3 && it.text.trim() == "no text") }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Panel)
        .padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.lines.firstOrNull()?.text?.trim().orEmpty().replace(Regex(" +"), " "), color = Pal.txt,
                fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            if (g.head.count > 1) Text("  ×${g.head.count}", color = Pal.warn, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            if (g.head.rssi != 0) Text("${g.head.rssi} dBm  ", color = Dim, fontSize = 11.sp,
                fontFamily = FontFamily.Monospace)
            Text(fmt.format(java.util.Date(g.head.at)), color = Dim, fontSize = 11.sp)
        }
        if (what.isNotEmpty() || state.isNotEmpty()) Row {
            Text(what, color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            if (state.isNotEmpty()) Text(state, color = Pal.mag, fontSize = 12.sp)
        }
        // une position : sa boussole reste sur la fiche, dans l'historique aussi
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                read.forEach { l ->
                    Text(l.text, color = lineColor(l.color), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                }
                if (e.hasGeo) Text(L("à %.1f km, cap %d°").format(e.distM / 1000.0, e.brg),
                    color = Pal.acc, fontSize = 12.sp)
            }
            if (e.hasGeo) Compass(e.brg, 52.dp)
        }
        // un rapport en colonnes garde ses rangées : il se fait défiler de côté
        if (text.isNotEmpty()) Text(text, color = Pal.txt, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
            lineHeight = 16.sp, softWrap = !text.contains('\n'),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                .background(Pal.card2).padding(horizontal = 8.dp, vertical = 5.dp)
                .then(if (text.contains('\n')) Modifier.horizontalScroll(rememberScrollState()) else Modifier))
    }
}

@Composable
private fun DecCard(e: DecEntry, fmt: java.text.SimpleDateFormat, full: String? = null) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
        .background(Panel).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(RadioStatus.kindName(e.kind), color = Orange, fontSize = 12.sp,
                fontWeight = FontWeight.Bold)
            if (e.count > 1) Text("  ×${e.count}", color = Dim, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            if (e.rssi != 0) Text("${e.rssi} dBm  ", color = Dim, fontSize = 11.sp,
                fontFamily = FontFamily.Monospace)
            Text(fmt.format(java.util.Date(e.at)), color = Dim, fontSize = 11.sp)
        }
        e.lines.filter { full == null || it.color != 0 }.forEach { l ->
            Text(l.text, color = lineColor(l.color), fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (l.color == 1) FontWeight.Bold else FontWeight.Normal)
        }
        // ACARS : le bloc entier, au lieu des lignes coupées de la fiche
        if (full != null) Text(full, color = Pal.txt, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        if (e.hasGeo) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("à %.1f km, cap %d°").format(e.distM / 1000.0, e.brg),
                color = Pal.acc, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Compass(e.brg, 52.dp)
        }
    }
}

/**
 * RX SSTV : l'image que le poste reçoit (ou a reçue), tirée ligne à ligne
 * par Bluetooth, et l'émission de la photo stockée — la télécommande du
 * mode SSTV du RD-55.
 */
@Composable
fun SstvRxScreen(model: MainViewModel) {
    val ui by model.messages.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val connected = ui.link == LinkState.Connected

    // l'écran visible tire l'image ; on cesse en le quittant
    DisposableEffect(Unit) {
        model.messages.watchImage(true)
        onDispose { model.messages.watchImage(false) }
    }

    val bmp = remember(ui.sstv.version) {
        ui.sstv.pixels?.let { Bitmap.createBitmap(it, 160, 128, Bitmap.Config.ARGB_8888) }
    }
    /* l'image entière, tirée du poste une fois la réception finie : c'est
     * elle qu'on montre dès qu'elle est là (19/12/2026) */
    val full = remember(ui.sstv.shotVersion) {
        val px = ui.sstv.shotPixels
        val w = ui.sstv.shotW; val h = ui.sstv.shotH
        if (px != null && w > 0 && h > 0 && px.size >= w * h)
            Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888) else null
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(2.dp))
        Text(L("Réception SSTV du poste"), color = Pal.txt, fontSize = 18.sp,
            fontWeight = FontWeight.Bold)
        val shown = full ?: bmp
        val ratio = if (full != null) ui.sstv.shotW.toFloat() / ui.sstv.shotH else 160f / 128f
        Box(Modifier.fillMaxWidth().aspectRatio(ratio)
            .clip(RoundedCornerShape(10.dp)).background(Panel),
            contentAlignment = Alignment.Center) {
            if (shown != null) Image(shown.asImageBitmap(), L("Image SSTV reçue par le poste"),
                Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.Medium)
            else Text(if (connected) L("Aucune image chez le poste") else L("Liaison coupée"),
                color = Dim)
        }
        if (ui.sstv.shotPct >= 0) {
            Text(L("Transfert de l'image entière {} % ", ui.sstv.shotPct) +
                 "(${ui.sstv.shotW} x ${ui.sstv.shotH})", color = Orange,
                fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator(progress = { ui.sstv.shotPct / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp))
        } else if (full != null) {
            Text(L("Image entière {} x {} ", ui.sstv.shotW, ui.sstv.shotH) +
                 (if (ui.sstv.shotMode.isNotBlank()) "(${ui.sstv.shotMode}) " else "") +
                 L("— rangée dans Images/MultiRX"), color = Pal.ok, fontSize = 12.sp)
        }
        when (ui.sstv.state) {
            1 -> {
                Text(L("Réception {}  ligne {}/{}", ui.sstv.mode, ui.sstv.srcLine, ui.sstv.srcHeight),
                    color = Orange, fontWeight = FontWeight.SemiBold)
                if (ui.sstv.srcHeight > 0)
                    LinearProgressIndicator(
                        progress = { ui.sstv.srcLine.toFloat() / ui.sstv.srcHeight },
                        modifier = Modifier.fillMaxWidth().height(6.dp))
            }
            2 -> Text(L("Image complète ({}) — {} reçue(s)", ui.sstv.mode, ui.sstv.images),
                color = Pal.ok)
            else -> Text(L("Mettez le poste en mode SSTV (ci-dessous) pour recevoir."),
                color = Dim, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { scope.launch { model.messages.setMode(4) } },  // DEC_SSTV
                enabled = connected && ui.status.kind != 4,
                colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
                Text(L("Mode SSTV sur le poste"))
            }
            OutlinedButton(onClick = { scope.launch { model.messages.setMode(0xFF) } },
                enabled = connected && ui.status.kind != 0xFF) { Text(L("Retour FM")) }
        }

        Spacer(Modifier.height(4.dp))
        Text(L("Émettre la photo du poste"), color = Pal.txt, fontSize = 16.sp,
            fontWeight = FontWeight.Bold)
        Text(L("La photo émise est celle envoyée par l'onglet Photo ; le poste doit être ") +
            L("en FM, sur la bonne fréquence."), color = Dim, fontSize = 12.sp)
        var txMode by remember { androidx.compose.runtime.mutableIntStateOf(1) }
        val modes = listOf("Scottie 1", "Martin 1", "PD90", "PD120", "Robot 36")
        Row(Modifier.fillMaxWidth().horizontalScrollRow(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            modes.forEachIndexed { i, m ->
                FilterChip(selected = txMode == i, onClick = { txMode = i },
                    enabled = !ui.status.sstvTx, label = { Text(m) })
            }
        }
        if (ui.status.sstvTx) {
            LinearProgressIndicator(progress = { ui.status.sstvPct / 100f },
                modifier = Modifier.fillMaxWidth().height(8.dp))
            Text(L("Émission {} %", ui.status.sstvPct), color = Orange,
                fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = { scope.launch { model.messages.sstvStop() } },
                modifier = Modifier.fillMaxWidth()) { Text(L("Arrêter l'émission")) }
        } else {
            Button(onClick = { scope.launch {
                    // télécommande : si le poste est dans un mode décodeur, on
                    // le ramène d'abord en FM, puis on lance l'émission
                    if (ui.status.kind != 0xFF) {
                        model.messages.setMode(0xFF)
                        delay(800)
                    }
                    model.messages.sstvTx(txMode)
                } },
                enabled = connected,
                colors = ButtonDefaults.buttonColors(containerColor = Orange),
                modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(L("Émettre maintenant"), fontWeight = FontWeight.Bold)
            }
            when (ui.status.sstvState) {
                2 -> Text(L("Dernière image : envoyée."), color = Pal.ok, fontSize = 12.sp)
                3 -> Text(L("Dernière émission arrêtée."), color = Dim, fontSize = 12.sp)
                4 -> Text(L("Émission interdite sur cette fréquence."), color = Pal.bad, fontSize = 12.sp)
                5 -> Text(L("Échec de la dernière émission."), color = Pal.bad, fontSize = 12.sp)
            }
        }
        if (ui.note.isNotEmpty()) Text(ui.note, color = Pal.bad, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Modifier.horizontalScrollRow(): Modifier =
    this.horizontalScroll(rememberScrollState())

/** Le nom d'un modèle annoncé, pour le dialogue d'étiquette. */
private fun nameOfModel(m: Int): String = when (m) {
    1 -> "RD-55 Pro"; 2 -> "RT-950"; 3 -> "UV-5R Mini"; 4 -> "RM-08"; 5 -> "Retevis HA2"; else -> L("inconnu")
}

/**
 * Étiquette d'un poste connu (menu « Quel poste connecter ? »).
 *
 * Les modules du RT-950 et du RM-08 s'annoncent tous deux « walkie-talkie »
 * et ce nom ne peut pas être changé dans le module : l'appli les distingue
 * donc par l'adresse, et laisse nommer chaque poste comme son propriétaire
 * l'appelle.
 */
@Composable
internal fun RenameRadio(
    radio: fr.f4dvk.rd55sstv.link.KnownRadios.Known,
    onApply: (String, Int) -> Unit,
    onForget: () -> Unit,
    onDismiss: () -> Unit,
) {
    var s by remember { mutableStateOf(radio.label) }
    var m by remember { mutableStateOf(radio.forced) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text(L("Nom de ce poste"), color = Pal.txt, fontSize = 17.sp) },
        text = {
            Column {
                Text(L("{} · adresse {}", radio.modelName, radio.address),
                    color = Dim, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = s, onValueChange = { s = it.take(24) },
                    singleLine = true,
                    label = { Text(L("Étiquette (vide = le modèle)"), fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                /* Deux postes peuvent annoncer le même modèle : si celui-ci
                 * est faux (un RM-08 pris pour un RT-950, ou l'inverse), il
                 * se corrige ici et l'appli s'y tient. */
                Text(L("Modèle"), color = Dim, fontSize = 12.sp)
                Column {
                    listOf(0 to L("Celui qu'il annonce ({})", nameOfModel(radio.model)),
                           2 to "RT-950", 4 to "RM-08",
                           1 to "RD-55 Pro", 3 to "UV-5R Mini", 5 to "Retevis HA2").forEach { (v, lbl) ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { m = v }
                                .padding(vertical = 3.dp)) {
                            Text(if (m == v) "◉" else "○", color = if (m == v) Orange else Dim,
                                fontSize = 15.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(lbl, color = if (m == v) Orange else Pal.txt, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onApply(s, m) }) {
                Text(L("Enregistrer"), color = Orange)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onForget) {
                Text(L("Oublier ce poste"), color = Dim)
            }
        })
}
