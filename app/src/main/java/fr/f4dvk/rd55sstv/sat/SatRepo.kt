package fr.f4dvk.rd55sstv.sat

import fr.f4dvk.rd55sstv.L

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Ce que l'onglet Satellites montre. */
data class SatUi(
    val entries: List<SatEntry> = emptyList(),
    /** Derniers téléchargements réussis (ms), 0 jamais. */
    val tleAt: Long = 0,
    val txAt: Long = 0,
    val downloading: Boolean = false,
    val error: String = "",
    /** Une source n'a pas répondu, l'autre si (ou les données d'avant servent). */
    val warn: String = "",
    /** Date de la table actuelle (s UTC) : le poste a la même quand il est à jour. */
    val made: Long = 0,
    val selected: Int = 0,
    val auto: Boolean = true,
    /** Toute la base SatNOGS, pas seulement ses satellites amateurs. */
    val all: Boolean = false,
    /** Les satellites ajoutés à la main par leur numéro NORAD. */
    val extras: Set<Int> = emptySet(),
    /** Un ajout par numéro est en cours. */
    val adding: Boolean = false,
)

/**
 * Les données des satellites de l'appli : éléments képlériens de CelesTrak
 * (groupe amateur), de l'AMSAT, de SatNOGS (toute sa base, filtrée sur ses
 * satellites amateurs) et de CelesTrak satellite par satellite pour ceux que
 * l'utilisateur ajoute par leur numéro ; fréquences de SatNOGS. Le tout gardé
 * dans les fichiers de l'appli, avec le choix et les modifications de
 * l'utilisateur, qui passent avant SatNOGS.
 */
class SatRepo(context: Context) {
    private val dir = File(context.filesDir, "sat").apply { mkdirs() }
    private val tleFile = File(dir, "amateur.tle")          // CelesTrak, groupe amateur
    private val amsatFile = File(dir, "amsat.tle")
    private val snTleFile = File(dir, "satnogs.tle.json")   // SatNOGS api/tle
    private val snNameFile = File(dir, "satnogs.names.json")
    private val extraFile = File(dir, "extra.tle")          // ajoutés par numéro NORAD
    private val txFile = File(dir, "satnogs.json")
    private val userFile = File(dir, "user.json")
    private val prefs = context.getSharedPreferences("sat", Context.MODE_PRIVATE)
    private val lock = Mutex()

    private val _ui = MutableStateFlow(SatUi(auto = prefs.getBoolean("auto", true),
        all = prefs.getBoolean("all", false)))
    val ui: StateFlow<SatUi> = _ui

    private var tles: List<Tle> = emptyList()               // toutes les sources réunies
    private var tlesC: List<Tle> = emptyList()
    private var tlesA: List<Tle> = emptyList()
    private var tlesS: List<Tle> = emptyList()              // SatNOGS, avant le filtre
    private var tlesX: List<Tle> = emptyList()              // ajoutés par numéro
    private var alias: Map<Int, Int> = emptyMap()           // numéro provisoire -> catalogue
    private var snNames: Map<Int, String> = emptyMap()
    private var amIds: Set<Int> = emptySet()                // amateurs, selon SatNOGS
    private var amsatNames: Map<Int, String> = emptyMap()
    private var satnogs: Map<Int, List<SatTx>> = emptyMap()
    /** Choix de l'utilisateur : null = jamais touché (choix d'office). */
    private var selection: MutableSet<Int>? = null
    private val edits = HashMap<Int, List<SatTx>>()
    private var extras: MutableSet<Int> = LinkedHashSet()

    init {
        runCatching { if (tleFile.exists()) tlesC = SatData.parseTle(tleFile.readText()) }
        runCatching { if (amsatFile.exists()) tlesA = SatData.parseTle(amsatFile.readText()) }
        runCatching { if (extraFile.exists()) tlesX = SatData.parseTle(extraFile.readText()) }
        runCatching { if (snNameFile.exists()) snNames = SatData.parseSatnogsNames(snNameFile.readText()) }
        runCatching {
            if (snTleFile.exists()) {
                val (l, a) = SatData.parseSatnogsTle(snTleFile.readText(), snNames)
                tlesS = l; alias = a
            }
        }
        runCatching {
            if (txFile.exists()) {
                val txt = txFile.readText()
                satnogs = SatData.txsFromJson(txt)
                amIds = SatData.amFromJson(txt)
            }
        }
        runCatching {
            if (userFile.exists()) {
                val o = JSONObject(userFile.readText())
                o.optJSONArray("sel")?.let { a -> selection = (0 until a.length()).map { a.optInt(it) }.toMutableSet() }
                o.optJSONArray("extra")?.let { a ->
                    extras = (0 until a.length()).map { a.optInt(it) }.filter { it > 0 }
                        .toCollection(LinkedHashSet())
                }
                o.optJSONObject("edit")?.let { e ->
                    for (k in e.keys()) {
                        val a = e.optJSONArray(k) ?: continue
                        val id = k.toIntOrNull() ?: continue
                        edits[id] = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(SatTx::fromJson) }
                    }
                }
            }
        }
        merge()
        rebuild()
    }

    private fun saveUser() {
        val o = JSONObject()
        selection?.let { s -> o.put("sel", JSONArray().apply { s.forEach { put(it) } }) }
        o.put("extra", JSONArray().apply { extras.forEach { put(it) } })
        val e = JSONObject()
        for ((k, l) in edits) e.put(k.toString(), JSONArray().apply { l.forEach { put(it.toJson()) } })
        o.put("edit", e)
        runCatching { userFile.writeText(o.toString()) }
    }

    /**
     * Les sources réunies. De SatNOGS, qui suit aussi bien la météo que les
     * étages de lanceur, on ne garde que les satellites amateurs, sauf si
     * l'utilisateur demande toute la base.
     */
    private fun merge() {
        val keep: Set<Int> = if (_ui.value.all) satnogs.keys else amIds
        val sn = if (keep.isEmpty()) emptyList() else tlesS.filter { it.norad in keep }
        val (l, n) = SatData.merge(listOf(tlesC, tlesA, sn, tlesX), tlesA)
        tles = l
        amsatNames = n
    }

    /** La liste, et la date de la table (nouvelle quand son contenu change). */
    private fun rebuild() {
        val entries = tles.map { t ->
            val sn = satnogs[t.norad].orEmpty()
            val ed = edits[t.norad]
            val txs = ed ?: SatData.pick(sn)
            val sel = selection?.contains(t.norad) ?: SatData.workable(sn)
            val short = SatData.shortName(amsatNames[t.norad] ?: t.name, t.norad)
            SatEntry(t, short, sn, txs, ed != null, sel, t.norad in extras)
        }.sortedWith(compareBy({ !it.selected }, { it.satnogs.isEmpty() && !it.edited }, { it.short }))
        val body = SatData.build(entries, 0).contentHashCode()
        var made = prefs.getLong("made", 0)
        if (body != prefs.getInt("hash", 0) || made == 0L) {
            made = System.currentTimeMillis() / 1000
            prefs.edit().putInt("hash", body).putLong("made", made).apply()
        }
        _ui.update { it.copy(entries = entries, made = made, tleAt = prefs.getLong("tleAt", 0),
            txAt = prefs.getLong("txAt", 0), extras = extras.toSet(),
            selected = entries.count { e -> e.selected && e.txs.isNotEmpty() }) }
    }

    /** La table pour le poste, null s'il n'y a rien à envoyer. */
    fun table(): ByteArray? {
        val u = _ui.value
        if (u.entries.none { it.selected && it.txs.isNotEmpty() }) return null
        return SatData.build(u.entries, u.made)
    }

    fun setSelected(norad: Int, on: Boolean) {
        val cur = selection ?: _ui.value.entries.filter { it.selected }.map { it.norad }.toMutableSet()
        if (on) {
            if (cur.size >= SatData.MAX_SATS) {
                _ui.update { it.copy(error = L("{} satellites au plus dans le poste.", SatData.MAX_SATS)) }
                return
            }
            cur += norad
        } else cur -= norad
        selection = cur
        saveUser()
        rebuild()
    }

    /** Les émetteurs d'un satellite ; null rend ceux de SatNOGS. */
    fun setTxs(norad: Int, txs: List<SatTx>?) {
        if (txs == null) edits.remove(norad) else edits[norad] = txs.take(SatData.MAX_TX)
        saveUser()
        rebuild()
    }

    fun setAuto(on: Boolean) {
        prefs.edit().putBoolean("auto", on).apply()
        _ui.update { it.copy(auto = on) }
    }

    /** Toute la base SatNOGS, ou ses satellites amateurs seulement. */
    fun setAll(on: Boolean) {
        prefs.edit().putBoolean("all", on).apply()
        _ui.update { it.copy(all = on) }
        merge()
        rebuild()
    }

    fun clearError() = _ui.update { it.copy(error = "", warn = "") }

    private fun fetch(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        // un client générique : rien de l'utilisateur ne part
        c.setRequestProperty("User-Agent", "MultiRX-Link-app")
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** Les éléments d'un satellite, chez CelesTrak, par son numéro. */
    private fun fetchOne(norad: Int): Tle? =
        SatData.parseTle(fetch(CELESTRAK_ONE + norad)).firstOrNull()

    private fun saveExtras() {
        val txt = tlesX.joinToString("\n") { "${it.name}\n${it.line1}\n${it.line2}" }
        runCatching { extraFile.writeText(txt) }
    }

    /**
     * Ajoute un satellite par son numéro NORAD : ses éléments viennent de
     * CelesTrak, qui catalogue tout, là où les listes « amateur » et SatNOGS
     * mettent des semaines à inscrire un lancement récent. Rend le message de
     * ce qui n'a pas marché, vide si c'est fait.
     */
    suspend fun addExtra(norad: Int): String {
        if (norad <= 0) return L("Numéro NORAD incorrect.")
        if (extras.size >= EXTRA_MAX && norad !in extras)
            return L("{} satellites ajoutés à la main au plus.", EXTRA_MAX)
        _ui.update { it.copy(adding = true, error = "", warn = "") }
        val t = withContext(Dispatchers.IO) { runCatching { fetchOne(norad) } }
        _ui.update { it.copy(adding = false) }
        val tle = t.getOrNull()
            ?: return L("CelesTrak ne répond pas ({}).", t.exceptionOrNull()?.message ?: "erreur")
        if (tle.norad != norad) return L("CelesTrak ne connaît pas le satellite {}.", norad)
        lock.withLock {
            extras += norad
            tlesX = tlesX.filter { it.norad != norad } + tle
            saveExtras()
            saveUser()
            merge()
            rebuild()
        }
        return ""
    }

    /** Retire un satellite ajouté à la main (son choix et ses modifications restent). */
    fun removeExtra(norad: Int) {
        extras -= norad
        tlesX = tlesX.filter { it.norad != norad }
        saveExtras()
        saveUser()
        merge()
        rebuild()
    }

    /**
     * Télécharge ce qui est trop vieux (éléments : 12 h, fréquences : 7 jours),
     * ou tout avec [force]. Rend vrai si quelque chose a changé.
     */
    suspend fun refresh(force: Boolean = false): Boolean = lock.withLock {
        val now = System.currentTimeMillis()
        val tleOld = force || tles.isEmpty() || now - prefs.getLong("tleAt", 0) > 12 * 3600_000L
        val txOld = force || satnogs.isEmpty() || now - prefs.getLong("txAt", 0) > 7 * 86400_000L ||
            prefs.getInt("txVer", 0) != SatData.TX_VERSION
        if (!tleOld && !txOld) return false
        _ui.update { it.copy(downloading = true, error = "", warn = "") }
        val miss = ArrayList<String>()
        var changed = false
        fun why(e: Throwable) = e.message ?: e.javaClass.simpleName
        withContext(Dispatchers.IO) {
            // trois sources d'éléments : CelesTrak (groupe amateur), l'AMSAT et
            // la base SatNOGS ; l'une suffit quand une autre est en panne
            // (CelesTrak, 503, 2026-12-07)
            if (tleOld) {
                var got = 0
                runCatching {
                    val txt = fetch(CELESTRAK)
                    val l = SatData.parseTle(txt)
                    if (l.size < 10) throw java.io.IOException(L("réponse inattendue"))
                    tleFile.writeText(txt)
                    tlesC = l
                    got++
                }.onFailure { miss += "CelesTrak (${why(it)})" }
                runCatching {
                    val txt = fetch(AMSAT)
                    val l = SatData.parseTle(txt)
                    if (l.size < 10) throw java.io.IOException(L("réponse inattendue"))
                    amsatFile.writeText(txt)
                    tlesA = l
                    got++
                }.onFailure { miss += "AMSAT (${why(it)})" }
                // les noms d'abord : api/tle ne les porte pas toujours
                runCatching {
                    val txt = fetch(SATNOGS_SATS)
                    val n = SatData.parseSatnogsNames(txt)
                    if (n.size < 10) throw java.io.IOException(L("réponse inattendue"))
                    snNameFile.writeText(txt)
                    snNames = n
                }.onFailure { miss += L("SatNOGS noms ({})", why(it)) }
                runCatching {
                    val txt = fetch(SATNOGS_TLE)
                    val (l, a) = SatData.parseSatnogsTle(txt, snNames)
                    if (l.size < 10) throw java.io.IOException(L("réponse inattendue"))
                    snTleFile.writeText(txt)
                    tlesS = l; alias = a
                    got++
                }.onFailure { miss += L("SatNOGS éléments ({})", why(it)) }
                // les satellites ajoutés à la main, un par un
                if (extras.isNotEmpty()) {
                    val fresh = ArrayList<Tle>()
                    var bad = 0
                    for (id in extras) {
                        val r = runCatching { fetchOne(id) }.getOrNull()
                        if (r != null && r.norad == id) fresh += r else bad++
                    }
                    if (fresh.isNotEmpty()) {
                        val keepOld = tlesX.filter { old -> fresh.none { it.norad == old.norad } }
                        tlesX = keepOld + fresh
                        saveExtras()
                    }
                    if (bad > 0) miss += L("CelesTrak : {} ajouté(s) non repris", bad)
                }
                if (got > 0) {
                    prefs.edit().putLong("tleAt", System.currentTimeMillis()).apply()
                    changed = true
                }
            }
            // les fréquences : toute la base, pour que les satellites ajoutés
            // après coup en aient aussi, et la liste des satellites amateurs
            if (txOld) runCatching {
                val txt = fetch(SATNOGS)
                val m = SatData.parseSatnogs(txt, null, alias)
                if (m.isEmpty()) throw java.io.IOException(L("réponse inattendue"))
                val am = SatData.amateurIds(txt, alias)
                txFile.writeText(SatData.txsToJson(m, am))
                satnogs = m
                if (am.isNotEmpty()) amIds = am
                prefs.edit().putLong("txAt", System.currentTimeMillis()).putInt("txVer", SatData.TX_VERSION).apply()
                changed = true
            }.onFailure { miss += L("SatNOGS fréquences ({})", why(it)) }
        }
        merge()
        rebuild()
        val txt = if (miss.isEmpty()) "" else L("Injoignable : ") + miss.joinToString(", ")
        // rouge quand il n'y a rien à montrer, orange quand les autres données servent
        val none = tles.isEmpty() || satnogs.isEmpty()
        _ui.update { it.copy(downloading = false, error = if (none) txt else "", warn = if (none) "" else txt) }
        changed
    }

    companion object {
        const val CELESTRAK = "https://celestrak.org/NORAD/elements/gp.php?GROUP=amateur&FORMAT=tle"
        const val CELESTRAK_ONE = "https://celestrak.org/NORAD/elements/gp.php?FORMAT=tle&CATNR="
        const val AMSAT = "https://www.amsat.org/tle/current/nasabare.txt"
        const val SATNOGS = "https://db.satnogs.org/api/transmitters/?format=json&alive=true&status=active"
        const val SATNOGS_TLE = "https://db.satnogs.org/api/tle/?format=json"
        const val SATNOGS_SATS = "https://db.satnogs.org/api/satellites/?format=json"
        /** Satellites ajoutés à la main : autant de requêtes à CelesTrak. */
        const val EXTRA_MAX = 24
    }
}
