package fr.f4dvk.rd55sstv

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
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

        Spacer(Modifier.height(8.dp))
        Text(L("Le poste décode, l'appli affiche. Choisir un mode bascule le poste ") +
            L("(écran compris)."), color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().horizontalScrollRow(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = ui.status.kind == 0xFF && ui.status.at != 0L,
                onClick = { scope.launch { model.messages.setMode(0xFF) } },
                enabled = connected, colors = chipGreen(), label = { Text("FM") })
            RadioStatus.SWITCHABLE.forEachIndexed { k, name ->
                FilterChip(selected = ui.status.kind == k,
                    onClick = { scope.launch { model.messages.setMode(k) } },
                    enabled = connected, colors = chipGreen(), label = { Text(name) })
            }
        }
        if (ui.note.isNotEmpty())
            Text(ui.note, color = Pal.bad, fontSize = 12.sp)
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

@Composable
private fun DecCard(e: DecEntry, fmt: java.text.SimpleDateFormat) {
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
        e.lines.forEach { l ->
            Text(l.text, color = lineColor(l.color), fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (l.color == 1) FontWeight.Bold else FontWeight.Normal)
        }
        if (e.hasGeo) Text(L("à %.1f km, cap %d°").format(e.distM / 1000.0, e.brg),
            color = Pal.acc, fontSize = 12.sp)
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
