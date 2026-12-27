package fr.f4dvk.rd55sstv

import android.app.Application
import android.content.Context
import android.os.Build
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.f4dvk.rd55sstv.link.RadioInfo
import fr.f4dvk.rd55sstv.link.BleTransport
import fr.f4dvk.rd55sstv.link.Link
import fr.f4dvk.rd55sstv.link.Proto
import fr.f4dvk.rd55sstv.link.SsbPatch
import fr.f4dvk.rd55sstv.link.Transfer
import fr.f4dvk.rd55sstv.link.TransferException
import fr.f4dvk.rd55sstv.link.LinkState
import fr.f4dvk.rd55sstv.sat.SatRepo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ou en est l'envoi. */
sealed interface Step {
    data object Idle : Step
    data object Searching : Step
    data object Connecting : Step
    data class Sending(val done: Int, val total: Int, val rate: Int = 0) : Step
    data class Done(val message: String) : Step
    data class Failed(val message: String) : Step

    val busy: Boolean get() = this is Searching || this is Connecting || this is Sending
}

data class UiState(
    val hasPhoto: Boolean = false,
    val definition: Definition = Definition.FULL,
    val quality: Int = 60,
    /** L'image telle qu'elle partira. */
    val preview: Bitmap? = null,
    val jpegSize: Int = 0,
    /** Debit mesure au dernier transfert, octets par seconde. */
    val rate: Int = 1400,
    val step: Step = Step.Idle,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("rd55sstv", Context.MODE_PRIVATE)

    /** Liaison permanente des messages APRS, au niveau de l'application. */
    val messages get() = Link.session

    init {
        Link.init(app)
        // un canal de notification pour les messages reçus par le poste
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE)
            as android.app.NotificationManager
        nm.createNotificationChannel(
            android.app.NotificationChannel("aprs", L("Messages APRS"),
                android.app.NotificationManager.IMPORTANCE_HIGH).apply {
                description = L("Messages APRS reçus par le poste")
            })
        messages.onMessage = { m ->
            val open = android.app.PendingIntent.getActivity(app, 0,
                app.packageManager.getLaunchIntentForPackage(app.packageName),
                android.app.PendingIntent.FLAG_IMMUTABLE)
            val n = android.app.Notification.Builder(app, "aprs")
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(L("APRS de {}", m.src))
                .setContentText(m.text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            runCatching { nm.notify((m.at % Int.MAX_VALUE).toInt(), n) }
        }
        /* L'image SSTV entière, tirée du poste une fois reçue : rangée dans
         * les images du téléphone (Pictures/MultiRX), à sa taille d'origine
         * — c'est l'historique demandé le 19/12/2026, le poste n'ayant la
         * place que pour la dernière. */
        messages.onShot = { px, w, h, mode, utc -> saveShot(px, w, h, mode, utc) }
    }

    /** L'image reçue, enregistrée en PNG dans les images du téléphone. */
    private fun saveShot(px: IntArray, w: Int, h: Int, mode: String, utc: Long) {
        runCatching {
            val app = getApplication<Application>()
            val bmp = android.graphics.Bitmap.createBitmap(px, w, h,
                android.graphics.Bitmap.Config.ARGB_8888)
            val at = if (utc > 0) utc * 1000L else System.currentTimeMillis()
            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.FRANCE)
                .format(java.util.Date(at))
            val name = "SSTV_" + stamp + (if (mode.isNotBlank()) "_" + mode.replace(' ', '-') else "") + ".png"
            val cv = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= 29)
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_PICTURES + "/MultiRX")
            }
            val uri = app.contentResolver.insert(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return@runCatching
            app.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
            lastShot = name
        }
    }

    /** Nom du dernier fichier rangé, pour le dire à l'écran. */
    @Volatile var lastShot: String? = null
        private set

    /** Le modèle de poste à connecter, quand plusieurs sont allumés. */
    private val _choice = MutableStateFlow(
        fr.f4dvk.rd55sstv.link.RadioChoice.entries.getOrElse(prefs.getInt("choice", 0)) {
            fr.f4dvk.rd55sstv.link.RadioChoice.ANY })
    val choice: StateFlow<fr.f4dvk.rd55sstv.link.RadioChoice> = _choice

    fun setChoice(c: fr.f4dvk.rd55sstv.link.RadioChoice) {
        _choice.value = c
        messages.choice = c
        prefs.edit().putInt("choice", c.ordinal).apply()
        setPinned(null)                 // un modèle demandé : plus de poste visé
    }

    /* ------------------------- Les postes connus -------------------------
     * Le module du RT-950 et celui du RM-08 s'annoncent sous le même nom,
     * « walkie-talkie », et ce nom n'est pas modifiable (essayé sur le poste
     * le 19/12/2026). Leur adresse Bluetooth, elle, est propre à chacun :
     * dès qu'un poste a répondu une fois, l'appli sait à quel modèle
     * correspond cette adresse et peut viser ce poste-là. */
    val known = fr.f4dvk.rd55sstv.link.KnownRadios(app)
    private val _radios = MutableStateFlow(known.all())
    val radios: StateFlow<List<fr.f4dvk.rd55sstv.link.KnownRadios.Known>> = _radios

    /** Le poste visé par son adresse, ou null : la recherche ne prend que lui. */
    private val _pinned = MutableStateFlow(prefs.getString("pinned", null)?.takeIf { it.isNotEmpty() })
    val pinned: StateFlow<String?> = _pinned

    fun setPinned(address: String?) {
        _pinned.value = address
        messages.pinned = address
        messages.pinnedLabel = address?.let { a ->
            _radios.value.firstOrNull { it.address == a }?.title ?: ""
        } ?: ""
        prefs.edit().putString("pinned", address ?: "").apply()
    }

    fun renameRadio(address: String, label: String) {
        known.rename(address, label)
        _radios.value = known.all()
        if (_pinned.value == address) setPinned(address)      // l'étiquette des messages suit
    }

    /** Range un poste vu à la recherche mais encore jamais connecté : son
     *  modèle reste inconnu, mais il peut déjà recevoir un nom et être visé. */
    fun noteRadio(address: String, name: String) {
        known.remember(address, name, 0)
        _radios.value = known.all()
    }

    /** Corrige le modèle d'un poste (0 = ce qu'il annonce lui-même). */
    fun forceRadioModel(address: String, model: Int) {
        known.force(address, model)
        _radios.value = known.all()
        if (_pinned.value == address) setPinned(address)
    }

    fun forgetRadio(address: String) {
        known.forget(address)
        _radios.value = known.all()
        if (_pinned.value == address) setPinned(null)
    }

    /** La liste des relais (onglet Relais). */
    val relais = fr.f4dvk.rd55sstv.relais.RelaisRepo(app)

    /** Les relais que le volet Relais propose en ce moment (rayon, bandes) : la carte peut les montrer. */
    val proposed = MutableStateFlow<List<fr.f4dvk.rd55sstv.relais.Repeater>>(emptyList())

    /* Position du téléphone : lue si l'utilisateur l'a demandée, et donnée
     * au poste connecté s'il l'a demandé aussi (postes sans GPS). */
    private val _posRead = MutableStateFlow(prefs.getBoolean("posRead", false))
    val posRead: StateFlow<Boolean> = _posRead
    private val _posSend = MutableStateFlow(prefs.getBoolean("posSend", false))
    val posSend: StateFlow<Boolean> = _posSend

    /** Lance ou arrête la lecture ; l'autorisation est demandée par l'écran avant. */
    fun setPosRead(on: Boolean) {
        val app = getApplication<Application>()
        val ok = if (on) PhonePosition.start(app) else { PhonePosition.stop(); false }
        _posRead.value = ok
        prefs.edit().putBoolean("posRead", ok).apply()
        // le service de la liaison garde la position écran éteint : il doit
        // être relancé pour en prendre le droit
        if (ok && messages.active) runCatching { fr.f4dvk.rd55sstv.link.LinkService.start(app) }
    }

    fun setPosSend(on: Boolean) {
        _posSend.value = on
        prefs.edit().putBoolean("posSend", on).apply()
    }

    init {
        messages.choice = _choice.value
        setPinned(_pinned.value)              // le poste visé au dernier lancement
        messages.onRadioSeen = { address, name, model ->
            known.remember(address, name, model)
            _radios.value = known.all()
        }
        messages.modelOf = { address -> known.forcedOf(address) }
        if (_posRead.value) _posRead.value = PhonePosition.start(app)
        viewModelScope.launch {
            while (true) {
                val f = PhonePosition.fix.value
                // une position vieille de plus de 5 minutes n'est plus donnée au poste
                messages.setPosition(
                    if (_posRead.value && _posSend.value && f != null &&
                        System.currentTimeMillis() - f.at < 5 * 60_000L)
                        Proto.position(f.lat, f.lon, f.altM, f.speedKmh, f.course, f.accuracyM)
                    else null)
                kotlinx.coroutines.delay(2_000)
            }
        }
    }

    /** Destinataire demandé par la carte (bouton Message d'une station). */
    val prefillTo = MutableStateFlow("")

    /** Répertoire de l'application : les destinataires déjà utilisés. */
    private val _contacts = MutableStateFlow(
        prefs.getString("contacts", "")!!.split(',').filter { it.isNotBlank() })
    val contacts: StateFlow<List<String>> = _contacts

    fun rememberContact(call: String) {
        val c = call.uppercase().trim()
        if (c.isEmpty()) return
        val l = (listOf(c) + _contacts.value.filter { it != c }).take(8)
        _contacts.value = l
        prefs.edit().putString("contacts", l.joinToString(",")).apply()
    }

    fun forgetContact(call: String) {
        val l = _contacts.value.filter { it != call }
        _contacts.value = l
        prefs.edit().putString("contacts", l.joinToString(",")).apply()
    }
    private val _state = MutableStateFlow(
        UiState(
            definition = Definition.entries[prefs.getInt("definition", 0).coerceIn(0, Definition.entries.size - 1)],
            quality = prefs.getInt("quality", 60),
            rate = prefs.getInt("rate", 1400),
        )
    )
    val state: StateFlow<UiState> = _state

    private var photo: Bitmap? = null
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var jpeg: ByteArray? = null
    private var renderJob: Job? = null
    private var sendJob: Job? = null
    private var activeTransfer: fr.f4dvk.rd55sstv.link.Transfer? = null

    fun open(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching { Picture.load(getApplication<Application>().contentResolver, uri) }.getOrNull()
            }
            if (bmp == null) {
                _state.update { it.copy(step = Step.Failed(L("Cette photo ne peut pas être ouverte."))) }
                return@launch
            }
            photo = bmp
            zoom = 1f; panX = 0f; panY = 0f
            _state.update { it.copy(hasPhoto = true, step = Step.Idle) }
            render()
        }
    }

    fun setDefinition(d: Definition) {
        prefs.edit().putInt("definition", d.ordinal).apply()
        _state.update { it.copy(definition = d) }
        render()
    }

    fun setQuality(q: Int) {
        prefs.edit().putInt("quality", q).apply()
        _state.update { it.copy(quality = q) }
        render()
    }

    /** Geste sur l'apercu : deplacement en fractions du cadre, et facteur d'agrandissement. */
    fun gesture(dx: Float, dy: Float, scale: Float) {
        val src = photo ?: return
        val def = _state.value.definition
        val before = Picture.cropRect(src.width, src.height, def, zoom, 0f, 0f)
        zoom = (zoom * scale).coerceIn(1f, 6f)
        val r = Picture.cropRect(src.width, src.height, def, zoom, 0f, 0f)
        // le centre du cadre, en fractions de la photo, suit le doigt
        var cx = 0.5f + panX * (1f - before.width()) / 2f - dx * r.width()
        var cy = 0.5f + panY * (1f - before.height()) / 2f - dy * r.height()
        cx = cx.coerceIn(r.width() / 2f, 1f - r.width() / 2f)
        cy = cy.coerceIn(r.height() / 2f, 1f - r.height() / 2f)
        panX = if (r.width() < 1f) (cx - 0.5f) * 2f / (1f - r.width()) else 0f
        panY = if (r.height() < 1f) (cy - 0.5f) * 2f / (1f - r.height()) else 0f
        render()
    }

    private fun render() {
        val src = photo ?: return
        val s = _state.value
        val z = zoom; val px = panX; val py = panY
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            val (img, data) = withContext(Dispatchers.Default) {
                val img = Picture.render(src, s.definition, z, px, py)
                img to Picture.jpeg(img, s.quality)
            }
            jpeg = data
            _state.update { it.copy(preview = img, jpegSize = data.size) }
        }
    }

    fun cancel() {
        sendJob?.cancel()
    }

    fun dismiss() {
        _state.update { if (it.step.busy) it else it.copy(step = Step.Idle) }
    }

    fun send() {
        val data = jpeg ?: return
        if (_state.value.step.busy || _ssb.value.busy || _satStep.value.busy) return
        sendJob = viewModelScope.launch {
            transfer(data, Proto.FORMAT_JPEG, Proto::statusText,
                adapt = { info ->
                    val img = _state.value.preview
                    if (info.format == Proto.FORMAT_RGB565 && img != null) Picture.rgb565(img) to Proto.FORMAT_RGB565 else null
                },
                show = { s -> _state.update { it.copy(step = s) } },
                done = { secs, rate ->
                    prefs.edit().putInt("rate", rate).apply()
                    _state.update { it.copy(rate = rate) }
                    L("Image dans le poste.\n%d Ko en %.0f s : %d octets/s.").format(
                        (data.size + 512) / 1024, secs, rate)
                },
                cancelled = L("Envoi annulé. L'ancienne image du poste est perdue : renvoyez une photo, ou remettez le logo (Image)."))
        }
    }

    /** Installation du patch SSB du récepteur HF : où elle en est. */
    private val _ssb = MutableStateFlow<Step>(Step.Idle)
    val ssbStep: StateFlow<Step> = _ssb
    private var ssbJob: Job? = null

    /**
     * Cherche le patch SSB dans le firmware d'origine choisi par l'utilisateur
     * (.binX Radtel) et l'envoie au poste, qui le garde dans sa mémoire.
     */
    fun installSsb(uri: Uri) {
        if (_state.value.step.busy || _ssb.value.busy || _satStep.value.busy) return
        ssbJob = viewModelScope.launch {
            _ssb.value = Step.Connecting
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { s ->
                        // un firmware fait 0,5 Mo : au-delà de 4 Mo, ce n'en est pas un
                        val max = 4 * 1024 * 1024
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(64 * 1024)
                        while (out.size() <= max) {
                            val n = s.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                        if (out.size() > max) null else out.toByteArray()
                    }
                }.getOrNull()
            }
            if (file == null) {
                _ssb.value = Step.Failed(L("Ce fichier ne peut pas être lu."))
                return@launch
            }
            val patch = withContext(Dispatchers.Default) { SsbPatch.extract(file) }
            if (patch == null) {
                _ssb.value = Step.Failed(L("Pas de patch SSB dans ce fichier : choisissez le firmware Radtel ") +
                    L("d'origine de votre poste (fichier .binX ou .BTF)."))
                return@launch
            }
            transfer(patch, Proto.FORMAT_SSB, Proto::ssbStatusText,
                show = { _ssb.value = it },
                done = { _, _ -> L("Patch SSB installé dans le poste : l'USB et la LSB marchent, ") +
                    L("et les mises à jour du firmware le gardent.") },
                cancelled = L("Envoi annulé : le poste n'a plus de patch SSB, recommencez l'installation."))
        }
    }

    fun cancelSsb() {
        ssbJob?.cancel()
    }

    fun dismissSsb() {
        if (!_ssb.value.busy) _ssb.value = Step.Idle
    }

    /** Les satellites : données téléchargées, choix, table du poste. */
    val sats = SatRepo(app)

    /** Envoi de la table des satellites au poste : où il en est. */
    private val _satStep = MutableStateFlow<Step>(Step.Idle)
    val satStep: StateFlow<Step> = _satStep
    private var satJob: Job? = null
    private var satAutoAt = 0L

    init {
        // éléments et fréquences : téléchargés d'office quand ils vieillissent
        viewModelScope.launch {
            while (true) {
                runCatching { sats.refresh() }
                kotlinx.coroutines.delay(3600_000L)
            }
        }
        // le poste connecté reçoit la table quand la sienne n'est pas la même
        viewModelScope.launch {
            messages.state.collect { ui ->
                val st = ui.status
                if (ui.link != LinkState.Connected || (st.model != 2 && st.model != 5) || st.sats < 0 || st.at == 0L) return@collect
                val s = sats.ui.value
                val now = System.currentTimeMillis()
                if (s.auto && !s.downloading && s.selected > 0 && st.satMade != s.made &&
                    now - satAutoAt > 10 * 60_000L && !_state.value.step.busy && !_ssb.value.busy &&
                    !_satStep.value.busy) {
                    satAutoAt = now
                    sendSatellites(auto = true)
                }
            }
        }
    }

    /** Envoie la table des satellites au poste. */
    fun sendSatellites(auto: Boolean = false) {
        if (_state.value.step.busy || _ssb.value.busy || _satStep.value.busy) return
        val data = sats.table()
        if (data == null) {
            _satStep.value = Step.Failed(L("Aucun satellite choisi, ou aucune fréquence."))
            return
        }
        val n = data[5].toInt() and 0xFF
        satJob = viewModelScope.launch {
            transfer(data, Proto.FORMAT_SAT, Proto::satStatusText,
                show = { _satStep.value = it },
                done = { _, _ -> (if (auto) L("Mise à jour automatique : ") else "") +
                    L("{} satellites dans le poste (Modes → Satellites).", n) },
                cancelled = L("Envoi annulé : le poste n'a plus de satellites, renvoyez la table."))
        }
    }

    fun cancelSatellites() {
        satJob?.cancel()
    }

    fun dismissSatellites() {
        if (!_satStep.value.busy) _satStep.value = Step.Idle
    }

    fun refreshSatellites() {
        viewModelScope.launch { sats.refresh(force = true) }
    }

    /** Ajoute un satellite par son numéro NORAD ; [done] reçoit le message d'erreur. */
    fun addSatellite(norad: Int, done: (String) -> Unit = {}) {
        viewModelScope.launch { done(sats.addExtra(norad)) }
    }

    /**
     * Envoie des données au poste (BEGIN / DATA / END) : la photo SSTV ou le
     * patch SSB. [show] reçoit les étapes, [done] fait le message de fin à
     * partir de la durée (s) et du débit (octets/s).
     */
    private suspend fun transfer(
        data: ByteArray, format: Int, statusText: (Int) -> String,
        show: (Step) -> Unit, done: (Double, Int) -> String, cancelled: String,
        adapt: (RadioInfo) -> Pair<ByteArray, Int>? = { null },
    ) = kotlinx.coroutines.coroutineScope {
        // liaison messages déjà établie : le transfert l'emprunte telle quelle
        // (même connexion, MTU négocié) ; sinon, connexion dédiée
        val borrowed = messages.borrowForTransfer()
        val link = borrowed ?: BleTransport(getApplication())
        try {
            if (borrowed == null) {
                messages.pause()
                if (!link.bluetoothOn) throw TransferException(L("Le Bluetooth du téléphone est éteint."))
                show(Step.Searching)
                if (link.locationNeeded)
                    throw TransferException(L("Activez la position du téléphone : sur cette version d'Android, la recherche Bluetooth ne voit rien sans elle."))
                val device = link.find(want = messages.choice) ?: throw TransferException(when {
                    link.scanError != 0 ->
                        L("La recherche Bluetooth a échoué (code {}). Coupez puis rallumez le Bluetooth du téléphone.", link.scanError)
                    link.seen == 0 ->
                        L("Le téléphone ne voit aucun appareil Bluetooth : vérifiez l'autorisation « Appareils à proximité » de l'application.")
                    else ->
                        L("Poste introuvable ({} autres appareils vus). Sur le poste : Service → BT → ON. Fermez aussi toute autre application connectée au poste.", link.seen)
                })
                show(Step.Connecting)
                link.connect(device)
            } else {
                link.boost()      // intervalle court redemandé au téléphone
                show(Step.Connecting)
            }
            val transfer = Transfer(link)
            activeTransfer = transfer
            val info = transfer.hello()
            // l'UV-5R Mini ne décode pas le JPEG : il annonce son format, on refait l'image pour lui
            val (data, format) = adapt(info) ?: (data to format)
            show(Step.Sending(0, data.size))
            val t0 = System.nanoTime()
            // le téléphone relâche l'intervalle de connexion court : on le
            // redemande tout au long du transfert, sinon le débit s'effondre
            val booster = launch {
                while (true) { (link as? BleTransport)?.boost(); kotlinx.coroutines.delay(1_500) }
            }
            try {
                transfer.send(data, format, info, statusText) { n ->
                    val live = (n / ((System.nanoTime() - t0) / 1e9).coerceAtLeast(0.5)).toInt()
                    show(Step.Sending(n, data.size, live))
                }
            } finally { booster.cancel() }
            val secs = (System.nanoTime() - t0) / 1e9
            val rate = (data.size / secs).toInt().coerceAtLeast(100)
            show(Step.Done(done(secs, rate)))
        } catch (e: CancellationException) {
            // prévenir le poste : sans ABORT il reste en « transfert actif »
            // et cesse de pousser les stations vers la carte
            runCatching { withContext(kotlinx.coroutines.NonCancellable) { activeTransfer?.abort() } }
            show(Step.Failed(cancelled))
            throw e
        } catch (e: TransferException) {
            show(Step.Failed(e.message ?: L("Échec de l'envoi.")))
        } catch (e: Exception) {
            show(Step.Failed(L("Échec de l'envoi : {}.", e.javaClass.simpleName)))
        } finally {
            activeTransfer = null
            if (borrowed != null) messages.endBorrow()
            else {
                link.close()
                messages.resume()
            }
        }
    }
}
