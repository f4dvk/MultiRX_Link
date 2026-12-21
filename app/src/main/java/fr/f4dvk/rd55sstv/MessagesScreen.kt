package fr.f4dvk.rd55sstv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.f4dvk.rd55sstv.link.LinkState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Panel get() = Pal.card
private val Blue get() = Pal.prim
private val Orange get() = Pal.acc2
private val Dim get() = Pal.dim
private val Green get() = Pal.ok
private val Red get() = Pal.bad

/**
 * Onglet Messages : messages et reports APRS à travers le poste. Toute la
 * machine (émissions, relances, contrôle des ack) vit dans le RD-55 ;
 * l'application affiche son état et le pilote.
 */
@Composable
fun MessagesScreen(model: MainViewModel) {
    val ui by model.messages.state.collectAsStateWithLifecycle()
    val contacts by model.contacts.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var to by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }

    // destinataire choisi sur la carte (bouton Message d'une station)
    val asked by model.prefillTo.collectAsStateWithLifecycle()
    if (asked.isNotEmpty()) {
        to = asked.take(9)
        model.prefillTo.value = ""
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(L("Messages APRS"), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Pal.txt)

        Text(
            when (val l = ui.link) {
                LinkState.Off -> L("Liaison coupée — bouton « Connexion » en haut, et Service → BT → ON sur le poste.")
                LinkState.Searching -> L("Recherche du poste…")
                LinkState.Connected -> L("Liaison établie.")
                is LinkState.Lost -> L("Liaison perdue ({}), nouvel essai…", l.reason)
            },
            color = if (ui.link == LinkState.Connected) Green else Dim, fontSize = 13.sp)

        // état de l'ack, tenu par le poste (repoussé à chaque changement,
        // relu à chaque reconnexion)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Panel).padding(12.dp)) {
            Text(L("Dernier envoi"), color = Pal.txt, fontWeight = FontWeight.SemiBold)
            Text(ui.ack.label, color = when (ui.ack.state) {
                2 -> Green; 3 -> Red; 1 -> Orange; else -> Dim
            }, fontSize = 14.sp)
            if (ui.note.isNotEmpty()) Text(ui.note, color = Red, fontSize = 12.sp)
        }

        // message libre
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Message", color = Pal.txt, fontWeight = FontWeight.SemiBold)
            if (contacts.isNotEmpty()) Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                contacts.take(4).forEach { c ->
                    FilterChip(selected = to.equals(c, true), onClick = { to = c }, label = { Text(c) })
                }
            }
            OutlinedTextField(value = to, onValueChange = { v ->
                to = v.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(9)
            }, label = { Text(L("Destinataire (F1ABC-7)")) }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = text, onValueChange = { text = it.take(67) },
                label = { Text(L("Texte ({}/67)", text.length)) },
                modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                model.rememberContact(to)
                val t = text
                text = ""           // le champ est libre dès l'envoi ; le texte reste dans l'historique
                scope.launch { model.messages.sendMessage(to, t) }
            }, enabled = ui.link == LinkState.Connected && to.isNotBlank() && text.isNotBlank(),
                modifier = Modifier.fillMaxWidth()) { Text(L("Envoyer le message")) }
        }

        // messages envoyés d'ici, avec l'état de leur ack
        if (ui.sent.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(L("Envoyés"), color = Pal.txt, fontWeight = FontWeight.SemiBold)
                Text(L("tout effacer"), color = Dim, fontSize = 12.sp,
                    modifier = Modifier.clickable { model.messages.clearSent() })
            }
            val fmtS = SimpleDateFormat("HH:mm", Locale.FRANCE)
            ui.sent.forEach { m ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(Panel).padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("→ " + m.to, color = Blue, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(fmtS.format(Date(m.at)), color = Dim, fontSize = 12.sp)
                            Text("  ✕", color = Dim, fontSize = 15.sp,
                                modifier = Modifier.clickable { model.messages.removeSent(m) }
                                    .padding(start = 6.dp))
                        }
                    }
                    Text(m.text, color = Pal.txt, fontSize = 17.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(m.label, color = when (m.state) {
                            2 -> Green; 3, 4 -> Red; 1 -> Orange; else -> Dim
                        }, fontSize = 13.sp)
                        if (m.canResend) OutlinedButton(
                            onClick = { scope.launch { model.messages.resend(m) } },
                            enabled = ui.link == LinkState.Connected) { Text(L("Renvoyer")) }
                    }
                }
            }
        }

        // messages reçus par le poste pour son indicatif
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(L("Reçus par le poste"), color = Pal.txt, fontWeight = FontWeight.SemiBold)
                if (ui.received.isNotEmpty())
                    Text(L("tout effacer"), color = Dim, fontSize = 12.sp,
                        modifier = Modifier.clickable { model.messages.clearReceived() })
            }
            if (ui.received.isEmpty())
                Text(L("rien pour l'instant (les messages adressés à l'indicatif du poste ") +
                    L("arrivent ici quand la liaison est établie)"), color = Dim, fontSize = 12.sp)
            val fmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
            ui.received.forEachIndexed { i, m ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (i == 0) Pal.card else Panel).padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(m.src, color = Blue, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(fmt.format(Date(m.at)) + if (m.no.isNotEmpty()) L("  ack {} envoyé", m.no) else "",
                                color = if (m.no.isNotEmpty()) Green else Dim, fontSize = 12.sp)
                            Text("  ✕", color = Dim, fontSize = 15.sp,
                                modifier = Modifier.clickable { model.messages.removeReceived(m) }
                                    .padding(start = 6.dp))
                        }
                    }
                    Text(m.text, color = Pal.txt, fontSize = 17.sp)
                }
            }
        }

        Text(L("Le poste acquitte lui-même les messages reçus et gère les relances et les ack ") +
            L("des envois ; en cas de coupure Bluetooth, l'état est resynchronisé à la reconnexion."),
            color = Dim, fontSize = 12.sp)
    }
}
