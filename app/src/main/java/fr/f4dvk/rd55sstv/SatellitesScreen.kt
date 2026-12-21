package fr.f4dvk.rd55sstv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.f4dvk.rd55sstv.link.LinkState
import fr.f4dvk.rd55sstv.sat.SatData
import fr.f4dvk.rd55sstv.sat.SatEntry
import fr.f4dvk.rd55sstv.sat.SatTx
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private val SatPanel get() = Pal.card
private val SatGreen get() = Pal.ok
private val SatAmber get() = Pal.warn
private val SatRed get() = Pal.bad
private val SatLabel get() = Pal.dim

private fun age(ms: Long): String {
    if (ms <= 0L) return L("jamais")
    val m = (System.currentTimeMillis() - ms) / 60_000
    return when {
        m < 2 -> L("à l'instant")
        m < 60 -> L("il y a {} min", m)
        m < 48 * 60 -> L("il y a {} h", m / 60)
        else -> L("il y a {} j", m / 1440)
    }
}

private fun mhz(hz: Long): String = if (hz <= 0L) "" else "%.4f".format(Locale.US, hz / 1e6).trimEnd('0').let {
    if (it.endsWith('.')) it + "0" else it
}

private fun txSummary(t: SatTx): String {
    val sb = StringBuilder("↓").append(mhz(t.downHz))
    if (t.upHz != 0L) sb.append("  ↑").append(mhz(t.upHz))
    sb.append("  ").append(SatData.MODE_NAMES.getOrElse(t.mode) { "?" })
    if (t.ctcss != 0) sb.append(" %.1f".format(Locale.US, t.ctcss / 10.0))
    if (t.label.isNotEmpty()) sb.append("  ").append(radioText(t.label))
    val dn = SatData.DEC_NAMES.getOrElse(t.dec) { "" }
    if (t.dec != SatData.DEC_NONE && !t.label.contains(dn, true)) sb.append("  ▸").append(dn)
    return sb.toString()
}

/**
 * Onglet Satellites : les satellites amateurs, leurs éléments
 * (CelesTrak) et fréquences (SatNOGS) téléchargés d'office, le choix de ceux
 * qui vont au poste et leurs fréquences modifiables, l'envoi de la table.
 */
@Composable
fun SatellitesScreen(model: MainViewModel) {
    val s by model.sats.ui.collectAsStateWithLifecycle()
    val link by model.messages.state.collectAsStateWithLifecycle()
    val step by model.satStep.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("") }
    var onlySel by rememberSaveable { mutableStateOf(true) }
    var open by rememberSaveable { mutableStateOf(-1) }
    var addMsg by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { model.sats.refresh() }

    val list = s.entries.filter { e ->
        (!onlySel || e.selected) && (filter.isBlank() ||
            e.short.contains(filter, true) || e.tle.name.contains(filter, true) ||
            e.norad.toString() == filter.trim())
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Header(model, s, link, step) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = onlySel, onClick = { onlySel = true },
                        label = { Text(L("Choisis ({}/{})", s.selected, SatData.MAX_SATS)) })
                    FilterChip(selected = !onlySel, onClick = { onlySel = false },
                        label = { Text(L("Tous ({})", s.entries.size)) })
                }
                OutlinedTextField(value = filter, onValueChange = { filter = it; addMsg = "" },
                    singleLine = true, label = { Text(L("Chercher (nom ou numéro NORAD)")) },
                    modifier = Modifier.fillMaxWidth())
                // un numéro qui n'est dans aucune source : CelesTrak le connaît,
                // lui, dès le lancement (LUCA / RS90S, 67287, décembre 2025)
                val num = filter.trim().toIntOrNull()
                if (num != null && num > 0 && s.entries.none { it.norad == num }) {
                    OutlinedButton(onClick = { addMsg = ""; model.addSatellite(num) { addMsg = it } },
                        enabled = !s.adding, modifier = Modifier.fillMaxWidth()) {
                        Text(if (s.adding) L("Recherche chez CelesTrak…") else L("Ajouter le satellite {} (CelesTrak)", num))
                    }
                }
                if (addMsg.isNotEmpty()) Text(addMsg, color = SatRed, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(L("Toute la base SatNOGS"), color = Pal.txt, fontSize = 14.sp)
                        Text(if (s.all) L("météo, observation et étages de lanceur compris")
                             else L("ses satellites amateurs seulement"), color = SatLabel, fontSize = 12.sp)
                    }
                    Switch(checked = s.all, onCheckedChange = { model.sats.setAll(it) })
                }
            }
        }
        items(list, key = { it.norad }) { e ->
            SatRow(model, e, open == e.norad) { open = if (open == e.norad) -1 else e.norad }
        }
        item {
            Text(L("Éléments képlériens : CelesTrak (groupe amateur), AMSAT et la base SatNOGS, le plus ") +
                L("récent des trois, mis à jour toutes les 12 h ; plus les satellites ajoutés par leur ") +
                L("numéro NORAD, pris chez CelesTrak un par un. ") +
                L("Fréquences : SatNOGS DB (CC BY-SA 4.0), chaque semaine. Vos choix et vos fréquences ") +
                L("passent avant SatNOGS. « Déc. » dit le décodeur qui va avec une fréquence : le poste ") +
                L("gardera jusqu'à quatre émetteurs par satellite, un de chaque genre (voix ou relais, ") +
                L("APRS, SSTV, télémétrie)."), color = SatLabel, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Header(model: MainViewModel, s: fr.f4dvk.rd55sstv.sat.SatUi,
                   link: fr.f4dvk.rd55sstv.link.MsgUi, step: Step) {
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SatPanel).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Satellites", color = Pal.txt, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(L("Éléments {} · fréquences {}", age(s.tleAt), age(s.txAt)), color = SatLabel, fontSize = 13.sp)
        if (s.downloading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp))
            Text(L("Téléchargement de CelesTrak, de l'AMSAT et de SatNOGS…"), color = Pal.txt, fontSize = 13.sp)
        }
        if (s.error.isNotEmpty()) Text(s.error, color = SatRed, fontSize = 13.sp)
        if (s.warn.isNotEmpty()) Text(s.warn + L(" : les autres sources ou les données d'avant servent."),
            color = SatAmber, fontSize = 13.sp)

        // la table du poste
        val st = link.status
        val connected = link.link == LinkState.Connected && st.at != 0L
        val (txt, col) = when {
            !connected -> (if (s.auto) L("Poste non connecté : la table partira à la connexion.")
                           else L("Poste non connecté.")) to SatLabel
            !st.isMultiRx -> L("Ce poste ne gère pas les satellites.") to SatLabel
            st.sats < 0 -> L("Le firmware du poste ne connaît pas les satellites : mettez-le à jour.") to SatAmber
            st.sats == 0 -> L("Poste : aucun satellite.") to SatAmber
            st.satMade == s.made -> L("Poste : {} satellites, à jour (table du {}).", st.sats, fmt.format(Date(st.satMade * 1000))) to SatGreen
            else -> L("Poste : {} satellites, table du {} : pas la dernière.", st.sats, fmt.format(Date(st.satMade * 1000))) to SatAmber
        }
        Text(txt, color = col, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("Mettre le poste à jour tout seul"), color = Pal.txt, fontSize = 14.sp,
                modifier = Modifier.weight(1f))
            Switch(checked = s.auto, onCheckedChange = { model.sats.setAuto(it) })
        }
        when (step) {
            is Step.Sending -> {
                LinearProgressIndicator(progress = { step.done.toFloat() / step.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().height(6.dp))
                Text(L("Envoi : %d %%").format(step.done * 100L / step.total.coerceAtLeast(1)),
                    color = Pal.txt, fontSize = 13.sp)
            }
            Step.Searching, Step.Connecting -> LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp))
            is Step.Done -> Text(step.message, color = SatGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            is Step.Failed -> Text(step.message, color = SatRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Step.Idle -> {}
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { model.sats.clearError(); model.refreshSatellites() },
                enabled = !s.downloading, modifier = Modifier.weight(1f)) { Text(L("Télécharger")) }
            if (step.busy) {
                OutlinedButton(onClick = model::cancelSatellites, modifier = Modifier.weight(1f)) { Text(L("Annuler")) }
            } else {
                Button(onClick = { model.dismissSatellites(); model.sendSatellites() },
                    enabled = s.selected > 0 && connected && st.isMultiRx && st.sats >= 0,
                    modifier = Modifier.weight(1f)) { Text(L("Envoyer ({})", s.selected)) }
            }
        }
    }
}

@Composable
private fun SatRow(model: MainViewModel, e: SatEntry, expanded: Boolean, toggle: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(SatPanel)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = toggle).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = e.selected, enabled = e.txs.isNotEmpty() || e.selected,
                onCheckedChange = { model.sats.setSelected(e.norad, it) })
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.short, color = Pal.txt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text("${e.norad}" + (if (e.manual) L("  · ajouté") else "") +
                        (if (e.edited) L("  · modifié") else ""), color = SatLabel, fontSize = 12.sp)
                }
                Text(if (e.txs.isEmpty()) L("aucune fréquence reçue par le poste")
                     else txSummary(e.txs[0]) + if (e.txs.size > 1) "  · +${e.txs.size - 1}" else "",
                    color = if (e.txs.isEmpty()) SatLabel else Pal.sub, fontSize = 12.sp, maxLines = 1)
            }
            Text(if (expanded) "▾" else "▸", color = SatLabel, fontSize = 18.sp)
        }
        if (expanded) Editor(model, e)
    }
}

/** Une ligne de l'éditeur : les champs tels que tapés. */
private class TxEdit(t: SatTx) {
    var label by mutableStateOf(t.label)
    var down by mutableStateOf(mhz(t.downHz))
    var up by mutableStateOf(mhz(t.upHz))
    var tone by mutableStateOf(if (t.ctcss != 0) "%.1f".format(Locale.US, t.ctcss / 10.0) else "")
    var mode by mutableStateOf(t.mode)
    var narrow by mutableStateOf(t.narrow)
    var dec by mutableStateOf(t.dec)

    private fun hz(s: String): Long? {
        val v = s.trim().replace(',', '.')
        if (v.isEmpty()) return 0L
        return v.toDoubleOrNull()?.let { (it * 1e6).roundToLong() }
    }

    /** L'émetteur, ou le message de ce qui ne va pas. */
    fun parse(): Pair<SatTx?, String> {
        val d = hz(down) ?: return null to L("descente illisible")
        if (!SatData.receivable(d)) return null to L("descente hors de 108-660 MHz")
        val u = hz(up) ?: return null to L("montée illisible")
        if (u != 0L && !SatData.transmittable(u)) return null to L("montée hors de 136-174 / 400-520 MHz")
        val tv = tone.trim().replace(',', '.')
        val c = if (tv.isEmpty()) 0 else ((tv.toDoubleOrNull() ?: return null to L("CTCSS illisible")) * 10 + 0.5).toInt()
        if (c != 0 && c !in 600..2600) return null to L("CTCSS hors de 60-260 Hz")
        return SatTx(d, u, c, mode, narrow, label.trim().take(12), dec) to ""
    }
}

@Composable
private fun Editor(model: MainViewModel, e: SatEntry) {
    val rows = remember(e.norad, e.txs) { mutableStateListOf<TxEdit>().apply { e.txs.forEach { add(TxEdit(it)) } } }
    var msg by remember(e.norad) { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(e.tle.name, color = SatLabel, fontSize = 12.sp)
        rows.forEachIndexed { i, r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Pal.card2).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = r.label, onValueChange = { r.label = it.take(12) }, singleLine = true,
                        label = { Text(L("Nom")) }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    var menu by remember { mutableStateOf(false) }
                    TextButton(onClick = { menu = true }) { Text(SatData.MODE_NAMES.getOrElse(r.mode) { "?" }) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        SatData.MODE_NAMES.forEachIndexed { k, n ->
                            DropdownMenuItem(text = { Text(n) }, onClick = { r.mode = k; menu = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    OutlinedTextField(value = r.down, onValueChange = { r.down = it }, singleLine = true,
                        label = { Text("↓ MHz") }, keyboardOptions = num, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = r.up, onValueChange = { r.up = it }, singleLine = true,
                        label = { Text("↑ MHz") }, keyboardOptions = num, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = r.tone, onValueChange = { r.tone = it }, singleLine = true,
                        label = { Text("CTCSS") }, keyboardOptions = num, modifier = Modifier.weight(0.9f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = r.narrow, onCheckedChange = { r.narrow = it })
                    Text(L("12,5 kHz"), color = Pal.txt, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    var dmenu by remember { mutableStateOf(false) }
                    TextButton(onClick = { dmenu = true }) {
                        Text(L("Déc. ") + SatData.DEC_NAMES.getOrElse(r.dec) { "?" })
                    }
                    DropdownMenu(expanded = dmenu, onDismissRequest = { dmenu = false }) {
                        SatData.DEC_NAMES.forEachIndexed { k, n ->
                            DropdownMenuItem(text = { Text(n) }, onClick = { r.dec = k; dmenu = false })
                        }
                    }
                    TextButton(onClick = { rows.removeAt(i) }) { Text(L("Retirer"), color = SatRed) }
                }
            }
        }
        // ce que SatNOGS donne d'autre
        val others = e.satnogs.filter { t -> e.txs.none { it.downHz == t.downHz && it.upHz == t.upHz && it.mode == t.mode } }
        if (others.isNotEmpty() && rows.size < SatData.MAX_TX) {
            Text(L("Autres fréquences de SatNOGS :"), color = SatLabel, fontSize = 12.sp)
            others.take(8).forEach { t ->
                Row(Modifier.fillMaxWidth().clickable { if (rows.size < SatData.MAX_TX) rows.add(TxEdit(t)) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("+", color = SatGreen, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 6.dp))
                    Text(txSummary(t), color = Pal.sub, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = SatRed, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rows.size < SatData.MAX_TX)
                OutlinedButton(onClick = { rows.add(TxEdit(SatTx(0))) }) { Text(L("Ajouter")) }
            Button(onClick = {
                val out = ArrayList<SatTx>()
                for ((i, r) in rows.withIndex()) {
                    val (t, err) = r.parse()
                    if (t == null) { msg = L("Fréquence {} : {}.", i + 1, err); return@Button }
                    out += t
                }
                msg = ""
                model.sats.setTxs(e.norad, out)
            }) { Text(L("Enregistrer")) }
            if (e.edited) TextButton(onClick = { msg = ""; model.sats.setTxs(e.norad, null) }) { Text("SatNOGS") }
            if (e.manual) TextButton(onClick = { model.sats.removeExtra(e.norad) }) {
                Text(L("Retirer"), color = SatRed)
            }
        }
    }
}
