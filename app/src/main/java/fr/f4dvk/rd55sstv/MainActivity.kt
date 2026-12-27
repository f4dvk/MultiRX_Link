package fr.f4dvk.rd55sstv

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.Menu
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private val Navy get() = Pal.bg
private val Panel get() = Pal.card
private val Blue get() = Pal.prim
private val Orange get() = Pal.acc2

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedPhoto(intent)?.let(model::open)
        Theme.load(this)
        Lang.load(this)
        intent?.getStringExtra("lang")?.let { Lang.set(this, it == "en") }
        (intent?.getIntExtra("theme", -1) ?: -1).let { if (it >= 0) Theme.set(this, it) }
        // capture d'écran sans poste : adb shell am start ... --ez demo true
        if (intent?.getBooleanExtra("demo", false) == true)
            model.messages.demo(intent?.getBooleanExtra("sat", false) == true,
                intent?.getBooleanExtra("popup", false) == true)
        val first = intent?.getIntExtra("tab", -1) ?: -1
        setContent {
            AppTheme {
                // les icônes de la barre d'état du téléphone, sombres sur un thème clair
                val light = Pal.light
                androidx.compose.runtime.SideEffect {
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
                Surface(Modifier.fillMaxSize(), color = Pal.bg) { Tabs(model, first) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedPhoto(intent)?.let(model::open)
    }

    /** Photo recue par « Partager » depuis la galerie. */
    private fun sharedPhoto(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
    }
}

/** Les volets du menu, rangés par ordre alphabétique de leur titre : les
 *  accents comptent pour leur lettre (« Écran » à la lettre E), d'où le
 *  classement du français et non celui des codes de caractères. */
private val TabOrder: Comparator<Pair<Int, String>> =
    compareBy(java.text.Collator.getInstance(java.util.Locale.FRENCH)) { it.second }

/** Les volets : numéro (celui de `tab`), titre. */
private val AllTabs get() = listOf(
    9 to L("Écran"), 10 to L("Canaux"), 13 to L("Relais"), 11 to "Satellites", 12 to "HF", 0 to "Photo",
    8 to "RX SSTV", 1 to "Messages", 2 to "ADRASEC", 3 to L("Carte"), 4 to "Stations", 5 to L("Trafic"),
    7 to L("Décodage"), 14 to "Position", 6 to L("Journal"))

/** Les volets des fonctions que seuls les postes à écran reporté ont
 *  (satellites, récepteur HF). */
private val ExtraTabs = setOf(11, 12)
/** Le volet Canaux : seulement quand le poste connecté donne ses canaux par
 *  la liaison (RT-950, RM-08, UV-5R Mini, RD-55 à partir du firmware du locator). */
private const val ChannelsTab = 10

/** Les volets de l'appli, sous le bandeau (poste, fréquence, connexion). */
@Composable
private fun Tabs(model: MainViewModel, first: Int = -1) {
    var tab by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableIntStateOf(if (first >= 0) first else 9)
    }
    // retour : d'un volet rangé sous « Plus » vers « Plus », puis vers le poste
    androidx.activity.compose.BackHandler(enabled = tab != 9) {
        tab = if (tab in BarTabs.map { it.first } || tab == PlusTab) 9 else PlusTab
    }
    // autorisations Bluetooth de la liaison des messages, puis l'action
    var pending by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<(() -> Unit)?>(null)
    }
    val wanted = (if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)) +
        (if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS)
         else emptyArray())
    val askMsg = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        // la notification est un confort : seul le Bluetooth est exigé
        if (got.filterKeys { it != Manifest.permission.POST_NOTIFICATIONS }.values.all { it })
            pending?.invoke()
        pending = null
    }

    // contenu entre la barre d'etat et les touches de navigation Android
    val linkUi by model.messages.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    // trame reçue par le décodeur d'un VFO : annoncée par-dessus tous les volets,
    // sauf celui du décodage qui la montre déjà ; elle s'efface seule
    linkUi.decPopup?.let { e ->
        if (tab == 7 || !Theme.popups) androidx.compose.runtime.LaunchedEffect(e) { model.messages.dismissPopup() }
        else {
            androidx.compose.runtime.LaunchedEffect(e) {
                kotlinx.coroutines.delay(20_000); model.messages.dismissPopup() }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { model.messages.dismissPopup() },
                containerColor = Pal.card,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fr.f4dvk.rd55sstv.link.RadioStatus.kindName(e.kind), color = Pal.acc2,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        if (e.count > 1) Text("  ×${e.count}", color = Pal.dim, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        if (e.rssi != 0) Text("${e.rssi} dBm", color = Pal.dim, fontSize = 12.sp)
                    }
                },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        e.lines.forEach { l ->
                            Text(l.text, color = decLineColor(l.color), fontSize = 14.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontWeight = if (l.color == 1) FontWeight.Bold else FontWeight.Normal)
                        }
                        if (e.hasGeo) Text(L("à %.1f km, cap %d°").format(e.distM / 1000.0, e.brg),
                            color = Pal.acc, fontSize = 12.sp)
                    }
                },
                confirmButton = { OutlinedButton(onClick = { model.messages.dismissPopup() }) { Text(L("Fermer")) } },
                dismissButton = { OutlinedButton(onClick = { model.messages.dismissPopup(); tab = 7 }) {
                    Text(L("Décodage")) } })
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        // bandeau : titre + bouton de connexion, hors des onglets
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            // le menu des volets, en haut à gauche : le bouton montre le volet ouvert
            val radios by model.radios.collectAsStateWithLifecycle()
            val pinnedAddr by model.pinned.collectAsStateWithLifecycle()
            val multi = linkUi.status.isMultiRx
            val hasChannels = linkUi.channels.count >= 0
            val shown = AllTabs.filter { (id, _) ->
                (multi || id !in ExtraTabs) && (id != 12 || linkUi.status.model != 5) && (hasChannels || id != ChannelsTab) }
                .sortedWith(TabOrder)
            Column(Modifier.padding(end = 4.dp)) {
                Text(tabTitle(tab), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Pal.txt, maxLines = 1)
                // le nom du poste connecté (son état l'annonce), celui de l'appli sinon
                // l'étiquette donnée au poste prime sur le nom du modèle
                val tag = radios.firstOrNull { it.address == linkUi.address }?.label ?: ""
                Text(if (linkUi.status.at != 0L)
                         (if (tag.isNotEmpty()) tag
                          else if (linkUi.radio == fr.f4dvk.rd55sstv.link.RadioChoice.MINI) "UV-5R Mini"
                          else linkUi.status.modelName)
                     else androidx.compose.ui.res.stringResource(R.string.app_name),
                    fontSize = 11.sp, color = Pal.dim, maxLines = 1)
            }
            val connected = linkUi.link == fr.f4dvk.rd55sstv.link.LinkState.Connected
            // fréquence + RSSI du poste, rafraîchis par les réponses de POLL ;
            // un appui sur la fréquence ouvre le pavé de saisie (télécommande)
            val freqScope = androidx.compose.runtime.rememberCoroutineScope()
            // mesurée après le bouton : sur un écran étroit c'est elle qui se
            // resserre, plus le bouton (« Connecté » passait sur quatre lignes)
            Box(Modifier.weight(1f).padding(start = 6.dp).clipToBounds(),
                contentAlignment = Alignment.CenterEnd) {
                StatusStrip(linkUi.status, connected, onSetFreq = { hz ->
                    freqScope.launch { model.messages.setMode(linkUi.status.tuneKind, hz) }
                })
            }
            Spacer(Modifier.width(8.dp))
            val busyLink = linkUi.link is fr.f4dvk.rd55sstv.link.LinkState.Searching ||
                linkUi.link is fr.f4dvk.rd55sstv.link.LinkState.Lost
            // Connexion : d'abord le choix du poste, pour en viser un quand
            // plusieurs sont allumés
            val choice by model.choice.collectAsStateWithLifecycle()
            var pickRadio by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            // l'adresse du poste dont on change l'étiquette, null = aucun
            var rename by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<String?>(null) }
            radios.firstOrNull { it.address == rename }?.let { r ->
                RenameRadio(r,
                    onApply = { lbl, mdl ->
                        model.renameRadio(r.address, lbl)
                        model.forceRadioModel(r.address, mdl)
                        rename = null
                    },
                    onForget = { model.forgetRadio(r.address); rename = null },
                    onDismiss = { rename = null })
            }
            Box {
            androidx.compose.material3.DropdownMenu(expanded = pickRadio, onDismissRequest = { pickRadio = false }) {
                Text(L("Quel poste connecter ?"), color = Pal.dim, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                fr.f4dvk.rd55sstv.link.RadioChoice.entries.forEach { c ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text((if (c == choice) "✓ " else "    ") + L(c.label), fontSize = 16.sp,
                            color = if (c == choice) Orange else Pal.txt) },
                        onClick = {
                            pickRadio = false
                            model.setChoice(c)
                            pending = {
                                fr.f4dvk.rd55sstv.link.LinkService.start(context)
                                model.messages.start()
                            }
                            askMsg.launch(wanted)
                        })
                }
                /* Les postes déjà connectés, reconnus à l'adresse de leur
                 * module : deux postes peuvent s'annoncer sous le même nom
                 * (« walkie-talkie »), leur adresse les sépare. */
                if (radios.isNotEmpty()) {
                    androidx.compose.material3.HorizontalDivider(color = Pal.line)
                    Text(L("Postes déjà connectés"), color = Pal.dim, fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    radios.forEach { r ->
                        val on = r.address == pinnedAddr
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text((if (on) "✓ " else "    ") + r.title, fontSize = 16.sp,
                                            color = if (on) Orange else Pal.txt, maxLines = 1)
                                        Text("    " + (if (r.label.isEmpty()) r.tail
                                                       else r.modelName + " " + r.tail),
                                            fontSize = 11.sp, color = Pal.dim, maxLines = 1)
                                    }
                                    Text("✎", fontSize = 18.sp, color = Pal.dim,
                                        modifier = Modifier.padding(start = 10.dp)
                                            .clickable { pickRadio = false; rename = r.address })
                                }
                            },
                            onClick = {
                                pickRadio = false
                                model.setPinned(r.address)
                                pending = {
                                    fr.f4dvk.rd55sstv.link.LinkService.start(context)
                                    model.messages.start()
                                }
                                askMsg.launch(wanted)
                            })
                    }
                }
                /* Les postes vus à la dernière recherche dont on ne sait pas
                 * encore le modèle (jamais connectés) : deux postes identiques
                 * se départagent alors par leur adresse, et chacun peut
                 * recevoir son nom. */
                val fresh = linkUi.seenRadios.filter { (a, _) -> radios.none { it.address == a } }
                if (fresh.isNotEmpty()) {
                    androidx.compose.material3.HorizontalDivider(color = Pal.line)
                    Text(L("Postes vus, encore inconnus"), color = Pal.dim, fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    fresh.forEach { (addr, nm) ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("    " + (if (addr == pinnedAddr) "✓ " else "") +
                                             nm.ifEmpty { L("poste") }, fontSize = 16.sp,
                                            color = if (addr == pinnedAddr) Orange else Pal.txt,
                                            maxLines = 1)
                                        Text("    " + addr.takeLast(5), fontSize = 11.sp,
                                            color = Pal.dim, maxLines = 1)
                                    }
                                    Text("✎", fontSize = 18.sp, color = Pal.dim,
                                        modifier = Modifier.padding(start = 10.dp)
                                            .clickable {
                                                pickRadio = false
                                                model.noteRadio(addr, nm)
                                                rename = addr
                                            })
                                }
                            },
                            onClick = {
                                pickRadio = false
                                model.noteRadio(addr, nm)
                                model.setPinned(addr)
                                pending = {
                                    fr.f4dvk.rd55sstv.link.LinkService.start(context)
                                    model.messages.start()
                                }
                                askMsg.launch(wanted)
                            })
                    }
                }
            }
            Button(
                onClick = {
                    if (model.messages.active) {
                        model.messages.stop()
                        fr.f4dvk.rd55sstv.link.LinkService.stop(context)
                    } else pickRadio = true
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        connected -> Pal.okBg
                        busyLink -> Orange
                        else -> Blue
                    }),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(when {
                    connected -> L("Connecté")
                    busyLink -> L("Liaison…")
                    else -> L("Connexion")
                }, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            }
        }
        // un volet qui n'existe pas sur le poste connecté laisse la place à l'écran
        val multi = linkUi.status.isMultiRx
        val gone = (!multi && tab in ExtraTabs) || (tab == 12 && linkUi.status.model == 5) || (tab == ChannelsTab && linkUi.channels.count < 0)
        androidx.compose.runtime.LaunchedEffect(gone) { if (gone) tab = 9 }
        // clipToBounds : la carte (vue Android) ne doit jamais peindre
        // par-dessus les onglets
        Box(Modifier.weight(1f).clipToBounds()) {
            val toMessage: (String) -> Unit = { call ->
                model.prefillTo.value = call
                tab = 1
            }
            when (if (gone) 9 else tab) {
                PlusTab -> PlusScreen(AllTabs.filter { (id, _) -> (multi || id !in ExtraTabs) && (id != 12 || linkUi.status.model != 5) &&
                    (linkUi.channels.count >= 0 || id != ChannelsTab) }, tab) { tab = it }
                SettingsTab -> SettingsScreen()
                0 -> Screen(model)
                1 -> MessagesScreen(model)
                2 -> AdrasecScreen(model)
                3 -> MapScreen(model, toMessage)
                4 -> StationsScreen(model, toMessage)
                5 -> TrafficScreen(model)
                6 -> LogScreen(model)
                7 -> DecodeScreen(model)
                9 -> RadioScreen(model)
                10 -> ChannelsScreen(model)
                11 -> SatellitesScreen(model)
                12 -> HfScreen(model)
                13 -> RelaisScreen(model)
                14 -> PositionScreen(model)
                else -> SstvRxScreen(model)
            }
        }
        // la barre du bas : les quatre volets de tous les jours, et le reste sous « Plus »
        androidx.compose.material3.NavigationBar(containerColor = Pal.card2, tonalElevation = 0.dp) {
            val I = androidx.compose.material.icons.Icons.Filled
            val items = listOf(
                Triple(9, L("Poste"), I.SettingsRemote), Triple(3, L("Carte"), I.Map),
                Triple(1, "Messages", I.Email), Triple(7, L("Décodage"), I.GraphicEq),
                Triple(PlusTab, L("Plus"), I.Apps))
            val onBar = items.any { it.first == tab }
            items.forEach { (id, label, icon) ->
                NavigationBarItem(
                    selected = id == tab || (id == PlusTab && !onBar),
                    onClick = { tab = id },
                    icon = { androidx.compose.material3.Icon(icon, label) },
                    label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                    colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                        selectedIconColor = Pal.acc, selectedTextColor = Pal.acc,
                        indicatorColor = Pal.acc.copy(alpha = 0.18f),
                        unselectedIconColor = Pal.dim, unselectedTextColor = Pal.dim))
            }
        }
    }
}

private const val PlusTab = 100
private const val SettingsTab = 101
/** Les volets de la barre du bas (le reste est rangé sous « Plus »). */
private val BarTabs get() = listOf(9 to L("Poste"), 3 to L("Carte"), 1 to "Messages", 7 to L("Décodage"))

private fun tabTitle(tab: Int): String = when (tab) {
    PlusTab -> L("Plus")
    SettingsTab -> L("Paramètres")
    9 -> L("Poste")
    else -> AllTabs.firstOrNull { it.first == tab }?.second ?: ""
}

/** Les volets hors de la barre, rangés par thème ; [shown] : ceux que le poste connecté offre. */
@Composable
private fun PlusScreen(shown: List<Pair<Int, String>>, tab: Int, open: (Int) -> Unit) {
    val I = androidx.compose.material.icons.Icons.Filled
    val groups = listOf(
        L("Poste") to listOf(Triple(10, L("Canaux"), I.FormatListNumbered), Triple(13, L("Relais"), I.CellTower),
            Triple(11, "Satellites", I.SatelliteAlt), Triple(12, "HF", I.Waves),
            Triple(14, "Position", I.MyLocation)),
        "Images" to listOf(Triple(0, L("Photo SSTV"), I.PhotoCamera), Triple(8, "RX SSTV", I.Image)),
        L("APRS et secours") to listOf(Triple(4, "Stations", I.People), Triple(5, L("Trafic"), I.SwapHoriz),
            Triple(2, "ADRASEC", I.LocalHospital)),
        L("Appli") to listOf(Triple(6, L("Journal"), I.Article), Triple(SettingsTab, L("Paramètres"), I.Settings)))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEach { (title, tiles) ->
            val here = tiles.filter { (id, _, _) -> id >= PlusTab || shown.any { it.first == id } }
            if (here.isEmpty()) return@forEach
            Text(title.uppercase(), color = Pal.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp))
            here.chunked(3).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    line.forEach { (id, label, icon) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(Pal.radius.dp)).background(Pal.card)
                            .border(1.dp, if (id == tab) Pal.acc else Pal.line, RoundedCornerShape(Pal.radius.dp))
                            .clickable { open(id) }.padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            androidx.compose.material3.Icon(icon, null, tint = Pal.acc,
                                modifier = Modifier.height(28.dp).width(28.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(label, color = Pal.txt, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Paramètres : l'apparence de l'appli (trois thèmes), sa version. */
@Composable
private fun SettingsScreen() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(L("APPARENCE"), color = Pal.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Palettes.forEachIndexed { i, p ->
            val on = i == Theme.index
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Pal.radius.dp)).background(Pal.card)
                .border(if (on) 2.dp else 1.dp, if (on) Pal.acc else Pal.line, RoundedCornerShape(Pal.radius.dp))
                .clickable { Theme.set(ctx, i) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // l'aperçu du thème : son fond, sa carte, ses deux accents
                Row(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Pal.line, RoundedCornerShape(8.dp))) {
                    listOf(p.bg, p.card, p.acc, p.acc2).forEach { c ->
                        Box(Modifier.width(16.dp).height(40.dp).background(c)) }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(L(p.name), color = Pal.txt, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(L(p.about), color = Pal.dim, fontSize = 12.sp)
                }
                if (on) Text("✓", color = Pal.acc, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(L("LANGUE"), color = Pal.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(false to "Français", true to "English").forEach { (en, name) ->
                val on = Lang.en == en
                Row(Modifier.weight(1f).clip(RoundedCornerShape(Pal.radius.dp)).background(Pal.card)
                    .border(if (on) 2.dp else 1.dp, if (on) Pal.acc else Pal.line, RoundedCornerShape(Pal.radius.dp))
                    .clickable { Lang.set(ctx, en) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = Pal.txt, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    if (on) Text("✓", color = Pal.acc, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(L("ANNONCES"), color = Pal.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Pal.radius.dp)).background(Pal.card)
            .border(1.dp, Pal.line, RoundedCornerShape(Pal.radius.dp))
            .clickable { Theme.setPopups(ctx, !Theme.popups) }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(L("Fenêtre des trames décodées"), color = Pal.txt, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(L("Annonce, par-dessus tous les volets, une trame reçue par le décodeur d'un VFO (hors APRS)."),
                    color = Pal.dim, fontSize = 12.sp)
            }
            androidx.compose.material3.Switch(checked = Theme.popups,
                onCheckedChange = { Theme.setPopups(ctx, it) })
        }
        Spacer(Modifier.height(6.dp))
        Text(androidx.compose.ui.res.stringResource(R.string.app_name) + " " +
                 fr.f4dvk.rd55sstv.BuildConfig.VERSION_NAME, color = Pal.dim, fontSize = 12.sp)
    }
}

@Composable
private fun Screen(model: MainViewModel) {
    val s by model.state.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.open(uri)
    }
    // photo prise sur le moment : l'application Appareil photo l'ecrit dans un
    // fichier de l'application (aucune autorisation a demander)
    val context = androidx.compose.ui.platform.LocalContext.current
    val shot = androidx.compose.runtime.remember {
        val dir = java.io.File(context.cacheDir, "shots").apply { mkdirs() }
        androidx.core.content.FileProvider.getUriForFile(context, "fr.f4dvk.rd55sstv.files",
            java.io.File(dir, "photo.jpg"))
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) model.open(shot)
    }
    // Bluetooth : recherche et connexion ; avant Android 12, la position, exigee pour chercher
    val wanted = if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        if (got.values.all { it }) model.send()
    }

    // l'ecran reste allume pendant un envoi
    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(s.step.busy) {
        if (s.step.busy) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(L("Photo SSTV"), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Pal.txt)
        Text(L("Envoie une photo au poste par Bluetooth, pour son émission SSTV."),
            color = Pal.sub, fontSize = 14.sp)

        // l'image telle qu'elle partira ; deux doigts pour agrandir, un pour deplacer
        Box(
            Modifier.fillMaxWidth()
                .aspectRatio(s.definition.width.toFloat() / s.definition.height)
                .clip(RoundedCornerShape(10.dp)).background(Panel)
                .pointerInput(s.hasPhoto, s.step.busy) {
                    if (s.hasPhoto && !s.step.busy) detectTransformGestures { _, pan, zoom, _ ->
                        model.gesture(pan.x / size.width, pan.y / size.height, zoom)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val img = s.preview
            if (img != null) Image(img.asImageBitmap(), L("Image envoyée au poste"),
                Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            else Text(L("Aucune photo"), color = Pal.dim)
        }
        if (s.hasPhoto) Text(L("Déplacez la photo au doigt, pincez pour agrandir."),
            color = Pal.dim, fontSize = 12.sp)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !s.step.busy, modifier = Modifier.weight(1f),
            ) { Text(L("Galerie")) }
            OutlinedButton(
                onClick = { runCatching { camera.launch(shot) } },
                enabled = !s.step.busy, modifier = Modifier.weight(1f),
            ) { Text(L("Appareil photo")) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(L("Définition"), color = Pal.txt, fontWeight = FontWeight.SemiBold)
            Definition.entries.forEach { d ->
                FilterChip(selected = s.definition == d, onClick = { model.setDefinition(d) },
                    enabled = !s.step.busy, label = { Text(L(d.label)) })
            }
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(L("Qualité {}", s.quality), color = Pal.txt, fontWeight = FontWeight.SemiBold)
                if (s.jpegSize > 0) Text(
                    L("%d Ko · environ %d s").format((s.jpegSize + 512) / 1024, (s.jpegSize / s.rate).coerceAtLeast(1)),
                    color = Orange)
            }
            Slider(value = s.quality.toFloat(), onValueChange = { model.setQuality(it.toInt()) },
                valueRange = 30f..90f, steps = 11, enabled = !s.step.busy)
            Text(L("Une qualité plus basse raccourcit le transfert ; le poste accepte 124 Ko au plus."),
                color = Pal.dim, fontSize = 12.sp)
        }

        when (val step = s.step) {
            is Step.Sending -> {
                LinearProgressIndicator(progress = { step.done.toFloat() / step.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().height(8.dp))
                Text(L("Envoi : %d %%  (%d / %d Ko)").format(step.done * 100L / step.total.coerceAtLeast(1),
                    step.done / 1024, (step.total + 512) / 1024) +
                    (if (step.rate > 0) L("\n%d octets/s · reste %d s").format(step.rate,
                        (step.total - step.done) / step.rate) else ""), color = Pal.txt)
            }
            Step.Searching -> { LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp)); Text(L("Recherche du poste…"), color = Pal.txt) }
            Step.Connecting -> { LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp)); Text(L("Connexion au poste…"), color = Pal.txt) }
            is Step.Done -> Text(step.message, color = Pal.ok, fontWeight = FontWeight.SemiBold)
            is Step.Failed -> Text(step.message, color = Pal.bad, fontWeight = FontWeight.SemiBold)
            Step.Idle -> {}
        }

        if (s.step.busy) {
            OutlinedButton(onClick = model::cancel, modifier = Modifier.fillMaxWidth()) { Text(L("Annuler")) }
        } else {
            Button(onClick = { ask.launch(wanted) }, enabled = s.jpegSize > 0,
                colors = ButtonDefaults.buttonColors(containerColor = Blue),
                modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(L("Envoyer au poste"), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(L("Sur le poste : Service → BT → ON (le Bluetooth reste allumé tant qu'il est sur ON). ") +
            L("L'image se voit ensuite avec View et s'émet avec Send."),
            color = Pal.dim, fontSize = 12.sp, textAlign = TextAlign.Start)
    }
}
