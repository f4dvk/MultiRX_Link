package fr.f4dvk.rd55sstv.link

import fr.f4dvk.rd55sstv.L

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Etat de la machine a messages du poste (rtx/aprsmsg.h). */
data class AckState(
    val state: Int = 0,          // 0 rien, 1 en attente d'ack, 2 ack recu, 3 sans ack
    val kind: Int = 0,           // 0 report 121, 1 balise 406, 2 message libre
    val seq: Int = 0,
    val tries: Int = 0,
    val to: String = "",
) {
    val label: String get() = when (state) {
        1 -> if (tries == 0) L("n°%02d → %s, en attente d'émission par le poste").format(seq, to)
             else L("n°%02d envoyé %d/3 → %s, attente d'ack").format(seq, tries, to)
        2 -> L("n°%02d ACQUITTÉ par %s").format(seq, to)
        3 -> L("n°%02d sans ack (%s)").format(seq, to)
        else -> L("rien d'envoyé")
    }
}

/**
 * Un message libre envoyé depuis l'application. state : 0 remis au poste,
 * 1 en attente d'ack, 2 acquitté, 3 sans ack après les relances (ou remplacé
 * par un envoi plus récent : le poste n'en suit qu'un), 4 refusé par le poste.
 */
data class SentMsg(
    val id: Long, val to: String, val text: String, val at: Long,
    val seq: Int = 0, val state: Int = 0, val tries: Int = 0,
) {
    val label: String get() = when (state) {
        0 -> L("remis au poste")
        1 -> if (tries == 0) L("n°%02d, en attente d'émission").format(seq)
             else L("n°%02d émis %d/3, attente d'ack").format(seq, tries)
        2 -> L("n°%02d acquitté").format(seq)
        4 -> L("refusé par le poste")
        else -> if (seq != 0) L("n°%02d sans ack").format(seq) else L("sans ack")
    }
    val canResend: Boolean get() = state >= 3

    companion object {
        /** L'état d'ack du poste appliqué à l'historique (récent en tête). */
        fun apply(list: List<SentMsg>, a: AckState): List<SentMsg> {
            if (a.kind != 2 || a.state !in 1..3) return list
            val i = list.indexOfFirst { it.state <= 1 }
            if (i < 0) return list
            val e = list[i]
            if (!e.to.equals(a.to.trim(), true)) return list
            // pas encore de numéro : seul un envoi en cours le donne (un ancien
            // état « acquitté » d'un message précédent ne compte pas)
            if (e.seq == 0 && a.state != 1) return list
            if (e.seq != 0 && e.seq != a.seq) return list
            return list.toMutableList().also {
                it[i] = e.copy(seq = a.seq, state = a.state, tries = a.tries)
            }
        }
    }
}

/** Un message APRS reçu par le poste, adressé à son indicatif. */
data class RxMsg(val src: String, val no: String, val text: String, val at: Long)

/** Une station APRS entendue par le poste, pour la carte. */
data class Station(
    val src: String,
    val hasPos: Boolean,
    val lat: Double,
    val lon: Double,
    val symTable: Char,
    val symCode: Char,
    val course: Int,        // -1 : absent
    val speed: Int,         // km/h, -1 : absent
    val alt: Int?,          // m
    val distM: Long?,       // depuis le poste
    val brg: Int?,
    val via: String,
    val text: String,
    val at: Long,
    val frames: Int = 1,
    val telemetry: String = "",   // dernière trame de télémétrie (T#…) de la station
)

sealed interface LinkState {
    data object Off : LinkState
    data object Searching : LinkState
    data object Connected : LinkState
    data class Lost(val reason: String) : LinkState
}

/** État du poste, porté par la réponse de POLL vide (télécommande). */
data class RadioStatus(
    val freqHz: Long = 0,
    val rssi: Int = 0,            // dBm
    val kind: Int = 0xFF,         // décodeur en cours (enum decoderKind), FF = FM
    val decoderOn: Boolean = false,
    val sstvTx: Boolean = false,  // émission SSTV sur l'antenne
    val sstvState: Int = 0,       // enum sstvSendState
    val sstvPct: Int = 0,
    val rxMode: Int = 0xFF,       // canal FM : b0-1 FM/DISC/AM, b4 narrow ; FF sinon
    val model: Int = 1,           // 1 = RD-55 Pro, 2 = poste à trois VFO, 3 = UV-5R Mini, 4 = RM-08 (deux VFO), 5 = Retevis HA2
    val ssb: Int = -1,            // patch SSB : 0 absent, 1 en mémoire, 2 dans le firmware ; -1 firmware ancien
    val sats: Int = -1,           // satellites dans le poste ; -1 firmware sans satellites
    val satMade: Long = 0,        // date de cette table (s UTC), celle que l'appli lui a donnée
    val hf: Int = -1,             // b7 écran HF ouvert, b0-2 son décodeur (1 FT8, 2 SSTV, 3 CW, 4 RTTY) ; -1 firmware sans HFREAD
    val vfoDec: Int = -1,         // décodeur sur VFO : b0-3 réglage, b6 en marche, b7 deux VFO ; -1 firmware sans
    val at: Long = 0,             // dernière mise à jour (périmé si vieux)
) {
    /** Le décodeur tourne sur le VFO en service : le poste reste sur ses VFO. */
    val vfoDecOn: Boolean get() = vfoDec >= 0 && (vfoDec and 0x40) != 0
    /** Le mode à joindre à une fréquence (MODESET) : celui en cours, mais FM quand le
     *  décodeur est gardé sur un VFO — son nom ferait ouvrir l'écran du décodeur. */
    val tuneKind: Int get() = if (vfoDecOn) 0xFF else kind
    val twoVfo: Boolean get() = vfoDec >= 0 && (vfoDec and 0x80) != 0
    /** Le VFO (0 = A, 1 = B) qui garde un décodeur, -1 aucun. */
    val vfoDecVfo: Int get() = (vfoDec and 0x0F).let { if (vfoDec < 0 || it !in 1..14) -1 else if (it <= 12) (it - 1) / 6 else it - 13 }
    /** Son décodeur, rang dans VFO_DECODERS, -1 aucun. */
    val vfoDecIdx: Int get() = (vfoDec and 0x0F).let { if (vfoDec < 0 || it !in 1..14) -1 else if (it <= 12) (it - 1) % 6 else 6 }
    val hfOpen: Boolean get() = hf >= 0 && (hf and 0x80) != 0

    /** Nom du poste connecté, pour le titre de l'appli. */
    val modelName: String get() = when (model) { 5 -> "HA2"; 4 -> "RM-08"; 2 -> "RT-950"; 3 -> "UV-5R Mini"; else -> "RD-55" }

    /** Nombre de VFO à l'écran du poste : deux sur le RM-08. */
    val vfoCount: Int get() = if (model == 4 || model == 5) 2 else 3

    /** Le RM-08 ne mesure pas sa tension d'alimentation au-delà de 12 V : non affichée
     *  (les autres postes la donnent). */
    val hasVbat: Boolean get() = model != 4

    /** Un RM-08 a répondu sur cette liaison : ses onglets propres (Canaux,
     *  Satellites, HF) s'affichent. Remis à zéro quand on coupe la liaison. */
    val isMultiRx: Boolean get() = at != 0L && (model == 2 || model == 4 || model == 5)

    val modulation: Int get() = rxMode and 0x03      // 0 FM, 1 DISC, 2 AM
    val narrow: Boolean get() = (rxMode and 0x10) != 0

    companion object {
        val KINDS = arrayOf("SARSAT", "APRS", "POCSAG", "SONDE", "SSTV", "ISM", "MARINE", "ACARS",
            "FT8", "CW", "RTTY", "FT4", "APRS HF")
        /** Les modes que la télécommande sait choisir (MODESET) : FT8, CW, RTTY,
         *  FT4 et APRS HF sont ceux de l'écran HF du poste, choisis sur le poste. */
        val SWITCHABLE: List<String> = KINDS.take(8)
        const val TO_VFO = 0xFFFF
        const val TO_MEM = 0xFFFE
        /** Les décodeurs qu'un VFO peut garder (Display → VfoDec), dans l'ordre du poste. */
        val VFO_DECODERS = listOf("APRS", "POCSAG", "SONDE", "ISM", "MARINE", "ACARS", "SARSAT")
        /** La valeur du réglage du poste : VFO 0/1, rang du décodeur (-1 = aucun). */
        fun vfoDecValue(vfo: Int, idx: Int): Int =
            if (idx < 0) 0 else if (idx < 6) vfo * 6 + idx + 1 else 13 + vfo
        fun kindName(k: Int): String = KINDS.getOrNull(k) ?: if (k == 0xFF) "FM" else "?"
    }
}

/** Un VFO de l'écran du RM-08 (trame PANEL). */
data class PanelVfo(
    val rxHz: Long = 0,
    val txOffHz: Int = 0,
    val mode: Int = 0,            // 0 FM, 1 AM, 2 DISC, 3 décodeur
    val memory: Boolean = false,
    val wide: Boolean = false,
    val aprs: Boolean = false,    // VFO tenu sur l'APRS par le second récepteur
    /** Pas sur l'écran du poste (deux VFO affichés) : il ne sert plus qu'à l'APRS. */
    val hidden: Boolean = false,
    val chan: Int = 0,
    val power: Char = 'L',
    val name: String = "",
    /** Il balaie les canaux cochés. */
    val scanning: Boolean = false,
)

/** L'écran satellites du poste (trame SATSCR, par pages). */
data class SatRow(val name: String, val whenTxt: String, val info: String, val color: Int)
data class SatHeard(val az: Int, val el: Int, val lv: Int)
data class SatScr(
    val view: Int = 0,                 // 0 la liste des passages, 1 un satellite suivi
    val title: String = "", val clock: String = "", val status: String = "", val statusColor: Int = 0xFFFF,
    val nrows: Int = 0, val sel: Int = 0xFF, val npts: Int = 0,
    val up: Boolean = false, val az: Int = 0, val el: Int = 0,
    val rx: Int = 0, val lit: Int = 0, val peak: Int = 0, val sRead: String = "", val dbm: String = "",
    val lineBig: Int = 0, val nheard: Int = 0,
    val lines: List<String> = emptyList(), val lineColors: List<Int> = emptyList(),
    val pts: List<Pair<Int, Int>> = emptyList(),          // azimut, élévation
    val heard: List<SatHeard> = emptyList(),
    val rows: List<SatRow> = emptyList(),
    val at: Long = 0,                  // dernière page 0 reçue, écran ouvert
)

/** L'écran principal du RM-08 : ses VFO et son état (trame PANEL, trois emplacements). */
data class RadioPanel(
    val active: Int = 0,
    val status: Int = 0,          // 0 veille, 1 réception, 2 émission
    val dual: Boolean = false,
    val sql: Int = 0,
    val vbat: Int = 0,            // mV
    val charge: Int = 0,          // %
    val rssi: Int = 0,
    val stepHz: Long = 0,
    val vfo: List<PanelVfo> = emptyList(),
    val rxVfo: Int = -1,          // VFO qui reçoit (-1 non dit : le VFO en service)
    val scanVfo: Int = -1,        // VFO qui balaie (-1 aucun), son rang et le nombre de canaux cochés
    val scanAt: Int = 0,
    val scanN: Int = 0,
    val at: Long = 0,
)

/**
 * Un canal mémoire du poste (btlink_RD55.h) : 34 octets sur le lien, suivis de
 * la position de la station (8 octets) quand le firmware la connaît.
 */
data class MemChannel(
    val pos: Int = NEW,           // position dans la liste ; 199 = canal APRS ; NEW = à créer
    val rxHz: Long = 145_500_000,
    val txHz: Long = 145_500_000,
    val powerMw: Int = 1000,      // 1000 bas, 2500 moyen, 5000 haut
    val wide: Boolean = true,     // 25 kHz, sinon 12,5
    val rxOnly: Boolean = false,
    val scan: Boolean = false,    // dans la liste de balayage du poste
    val discri: Boolean = false,
    val am: Boolean = false,
    val mode: Int = 1,            // enum opmode du firmware, 1 = FM
    val rxTone: Int = -1,         // indice dans la table CTCSS, -1 = aucun
    val txTone: Int = -1,
    val rxDcs: Int = 0,
    val txDcs: Int = 0,
    val name: String = "",
    /** Position de la station (relais, aérodrome), gardée par le poste : son locator en vient. */
    val lat: Double? = null,
    val lon: Double? = null,
) {
    val isAprs: Boolean get() = pos == APRS
    val hasPlace: Boolean get() = lat != null && lon != null

    fun wire(): ByteArray {
        val b = ByteArray(WIRE)
        fun w32(at: Int, v: Long) { for (i in 0 until 4) b[at + i] = (v shr (8 * i)).toByte() }
        w32(0, rxHz); w32(4, txHz); w32(8, powerMw.toLong())
        b[12] = ((if (wide) 1 else 0) or (if (rxOnly) 4 else 0) or (if (discri) 8 else 0) or
                 (if (am) 16 else 0) or (if (scan) 32 else 0)).toByte()
        b[13] = mode.toByte()
        b[14] = (if (rxTone >= 0) 0x80 or rxTone else 0).toByte()
        b[15] = (if (txTone >= 0) 0x80 or txTone else 0).toByte()
        b[16] = rxDcs.toByte(); b[17] = txDcs.toByte()
        val n = name.toByteArray(Charsets.ISO_8859_1)
        System.arraycopy(n, 0, b, 18, minOf(n.size, 16))
        // la position, en millionièmes de degré ; 0x7FFFFFFF = inconnue
        val la = lat; val lo = lon
        w32(34, if (la != null && lo != null) Math.round(la * 1e6) else NOPOS)
        w32(38, if (la != null && lo != null) Math.round(lo * 1e6) else NOPOS)
        return b
    }

    companion object {
        const val NEW = 0xFFFF
        const val APRS = 199
        const val WIRE = 42
        private const val NOPOS = 0x7FFFFFFFL
        /** Table CTCSS du firmware, en dixièmes de Hz. */
        val CTCSS = intArrayOf(670, 693, 719, 744, 770, 797, 825, 854, 885, 915, 948, 974, 1000, 1035,
            1072, 1109, 1148, 1188, 1230, 1273, 1318, 1365, 1413, 1462, 1514, 1567,
            1598, 1622, 1655, 1679, 1713, 1738, 1773, 1799, 1835, 1862, 1899, 1928,
            1966, 1995, 2035, 2065, 2107, 2181, 2257, 2291, 2336, 2418, 2503, 2541)

        fun parse(pos: Int, p: ByteArray, at: Int): MemChannel {
            fun u8(a: Int) = p[at + a].toInt() and 0xFF
            fun u32(a: Int) = u8(a).toLong() or (u8(a + 1).toLong() shl 8) or
                (u8(a + 2).toLong() shl 16) or (u8(a + 3).toLong() shl 24)
            val fl = u8(12)
            fun tone(v: Int) = if (v and 0x80 != 0 && (v and 0x7F) < CTCSS.size) v and 0x7F else -1
            // un firmware d'avant le locator s'arrête à 34 octets
            val la = if (p.size >= at + WIRE) u32(34).toInt() else NOPOS.toInt()
            val lo = if (p.size >= at + WIRE) u32(38).toInt() else NOPOS.toInt()
            val place = la != NOPOS.toInt() && lo != NOPOS.toInt()
            return MemChannel(pos = pos, rxHz = u32(0), txHz = u32(4), powerMw = u32(8).toInt(),
                wide = fl and 1 != 0, rxOnly = fl and 4 != 0, discri = fl and 8 != 0, am = fl and 16 != 0,
                scan = fl and 32 != 0,
                mode = u8(13), rxTone = tone(u8(14)), txTone = tone(u8(15)),
                rxDcs = u8(16), txDcs = u8(17),
                name = String(p, at + 18, 16, Charsets.ISO_8859_1).substringBefore('\u0000').trim(),
                lat = if (place) la / 1e6 else null, lon = if (place) lo / 1e6 else null)
        }
    }
}

/** La liste des canaux mémoire du poste, telle que l'appli l'a lue. */
data class ChannelList(
    val count: Int = -1,          // -1 : pas encore demandée, ou poste sans cette fonction
    val max: Int = 200,
    val items: Map<Int, MemChannel> = emptyMap(),
    val loading: Boolean = false,
    val note: String = "",
)

/** Une ligne d'une entrée décodée, avec sa couleur declog (DL_*). */
data class DecLine(val color: Int, val text: String)

/** Une entrée du journal des décodeurs du poste (miroir de son écran). */
data class DecEntry(
    val kind: Int,
    val sub: Int,
    val rssi: Int,                // dBm, 0 = inconnu
    val count: Int,               // trames reçues pour cette clé
    val key: Long,
    val hasGeo: Boolean,
    val brg: Int,
    val distM: Long,
    val symTable: Char,
    val symCode: Char,
    val lines: List<DecLine>,
    val at: Long,
)

/** Un bloc ACARS entier, tel que le poste l'a reçu (la fiche n'en montre que
 *  trois ou quatre lignes). key = la clé de sa fiche (DecEntry.key). */
data class AcarsBlock(
    val key: Long, val reg: String, val flight: String, val label: String,
    val msgno: String, val more: Boolean, val text: String, val at: Long)

/** « immatriculation TAB vol TAB label TAB numéro de message TAB texte » */
fun parseAcarsBlock(key: Long, flags: Int, raw: String, at: Long): AcarsBlock? {
    val f = raw.split('\t', limit = 5)
    if (f.size != 5) return null
    return AcarsBlock(key, f[0], f[1], f[2], f[3], (flags and 1) != 0, f[4], at)
}

/** Les blocs du message dont b fait partie, dans l'ordre : même avion, même
 *  label, même numéro de message à sa dernière lettre près (M01A, M01B…),
 *  reçus à moins de dix minutes. Un bloc sans numéro reste seul. */
fun acarsMessage(all: Collection<AcarsBlock>, b: AcarsBlock): List<AcarsBlock> {
    if (b.msgno.length != 4 || b.reg.isEmpty()) return listOf(b)
    return all.filter { it.reg == b.reg && it.label == b.label && it.msgno.length == 4 &&
            it.msgno.take(3) == b.msgno.take(3) && kotlin.math.abs(it.at - b.at) < 600_000L }
        .sortedBy { it.at }.distinctBy { it.msgno }.sortedBy { it.msgno[3] }
}

/** Un message ACARS de l'historique : ses blocs dans l'ordre (vide quand le
 *  poste n'a pas donné le texte entier), la fiche du plus récent (head :
 *  heure, niveau) et celle du premier bloc reçu (info : c'est lui qui porte
 *  l'en-tête mis en clair). */
data class AcarsGroup(val head: DecEntry, val info: DecEntry, val blocks: List<AcarsBlock>)

/** Les fiches ACARS (récentes en tête) regroupées par message : les blocs
 *  d'un même message ne font qu'une carte. */
fun acarsGroups(entries: List<DecEntry>, blocks: Map<Long, AcarsBlock>): List<AcarsGroup> {
    val out = ArrayList<AcarsGroup>()
    val seen = HashSet<Long>()                 // clés déjà rangées dans un message
    for (e in entries) {
        if (e.key in seen) continue
        val b = blocks[e.key]
        if (b == null) { out += AcarsGroup(e, e, emptyList()); continue }
        val msg = acarsMessage(blocks.values, b)
        msg.forEach { seen += it.key }
        val first = entries.firstOrNull { it.key == msg.first().key } ?: e
        out += AcarsGroup(e, first, msg)
    }
    return out
}

/** Cap (degrés, 0 = nord) et distance (mètres) d'un point vers un autre. */
fun geoTo(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Pair<Int, Long> {
    val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
    val dl = Math.toRadians(lon2 - lon1); val dp = p2 - p1
    val a = Math.sin(dp / 2) * Math.sin(dp / 2) +
        Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2)
    val d = 6371008.8 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    val y = Math.sin(dl) * Math.cos(p2)
    val x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl)
    val b = (Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0
    return (Math.round(b).toInt() % 360) to Math.round(d)
}

/** L'entrée avec le cap et la distance comptés depuis (lat, lon) — la position
 *  du téléphone — quand le poste n'en a pas donné (son GPS n'est pas calé) et
 *  qu'elle porte une position. */
fun DecEntry.geoFrom(lat: Double, lon: Double): DecEntry {
    if (hasGeo) return this
    val p = place() ?: return this
    val (b, d) = geoTo(lat, lon, p.first, p.second)
    return copy(hasGeo = true, brg = b, distM = d)
}

/** Le texte d'un message en plusieurs blocs. Le calculateur de bord répète
 *  son en-tête (« #DFB ») au début de chaque bloc et coupe où il veut, au
 *  milieu d'une valeur parfois : l'en-tête répété est ôté et les blocs mis
 *  bout à bout ; sinon un bloc par ligne. */
fun acarsJoin(msg: List<AcarsBlock>): String {
    if (msg.isEmpty()) return ""
    val head = msg[0].text.take(4)
    val unit = head.length == 4 && head[0] == '#'
    val sb = StringBuilder(msg[0].text)
    for (b in msg.drop(1)) {
        if (unit && b.text.startsWith(head)) sb.append(b.text, 4, b.text.length)
        else sb.append('\n').append(b.text)
    }
    return sb.toString().trimEnd('\n', ' ')
}

private val ACMS_LINE = Regex(" (?=(?:[A-Z0-9]{2}|REASON),)")

/** Un rapport de surveillance d'un Airbus : une ligne du rapport par ligne
 *  d'écran (« … C1,… C2,… » ou, sur les A318 à A321, « …/CC…/C1…/CE… »).
 *  Tout autre texte est rendu tel quel. */
fun acmsLayout(text: String): String = when {
    text.contains('\n') -> text              // le poste a gardé les rangées du rapport
    !text.startsWith("#DF") -> text
    text.contains(" C1,") -> ACMS_LINE.replace(text, "\n")
    text.contains("/CC") -> text.replace("/", "\n").replace(Regex("\n(A3\\d{4})"), "/$1")
    else -> text
}

/** Ce qui se lit sans ambiguïté dans l'en-tête d'un tel rapport. */
data class AcmsHead(
    val report: String = "", val type: String = "", val reg: String = "", val flight: String = "",
    val from: String = "", val to: String = "", val day: String = "", val month: String = "",
    val year: String = "", val time: String = "", val tat: String = "", val altFt: String = "",
    val mach: String = "", val reason: String = "")

fun acmsHead(raw: String): AcmsHead? {
    // les rangées gardées par le poste : lues comme les blancs d'avant
    if (raw.contains('\n')) return acmsHead(raw.replace('\n', ' ')) ?: acmsHead(raw.replace("\n", ""))
    val text = raw
    if (!text.startsWith("#DF")) return null
    var h: AcmsHead
    val c1 = Regex(" C1,\\.?([^,]*),(\\d\\d)([A-Z]{3})(\\d\\d),(\\d\\d)\\.(\\d\\d)\\.(\\d\\d),([A-Z]{4}),([A-Z]{4}),([^, ]*)")
        .find(text)
    if (c1 != null) {
        val g = c1.groupValues
        h = AcmsHead(reg = g[1], year = g[2], month = g[3], day = g[4], time = "${g[5]}:${g[6]}:${g[7]}",
            from = g[8], to = g[9], flight = g[10])
        Regex(" C3,(-?\\d+\\.\\d),(\\d{5}),(0\\.\\d{3})").find(text)?.let {
            h = h.copy(tat = it.groupValues[1], altFt = it.groupValues[2].trimStart('0').ifEmpty { "0" }, mach = it.groupValues[3]) }
    } else {
        // A318 à A321 : « /CCN112US,NOV30,231533,KSAT,KPHX,2252 » puis « /CEN270,33943,280,819,… »
        // (température en dixièmes, N = moins ; Mach en millièmes)
        val cc = Regex("/CC\\.?([^,]*),([A-Z]{3})(\\d\\d),(\\d\\d)(\\d\\d)(\\d\\d),([A-Z]{4}),([A-Z]{4}),([^,/ ]*)")
            .find(text) ?: return null
        val g = cc.groupValues
        h = AcmsHead(reg = g[1], month = g[2], day = g[3], time = "${g[4]}:${g[5]}:${g[6]}",
            from = g[7], to = g[8], flight = g[9])
        Regex("/CE ?([N-]?)(\\d{2,4}),(\\d{5}),\\d{3},(\\d{3})").find(text)?.let {
            val t = it.groupValues[2].toInt()
            h = h.copy(tat = (if (it.groupValues[1].isEmpty()) "" else "-") + "${t / 10}.${t % 10}",
                altFt = it.groupValues[3].trimStart('0').ifEmpty { "0" }, mach = "0." + it.groupValues[4]) }
    }
    Regex("/([A-Z]\\d{3})(\\d\\d)").find(text)?.let { h = h.copy(report = it.groupValues[2], type = it.groupValues[1]) }
    Regex("REASON,(.+?)(?= [A-Z0-9]{2},|$)").find(text)?.let { h = h.copy(reason = it.groupValues[1].trim()) }
    return h
}

/** Le titre d'un rapport standard des A318 à A321 ; null pour les autres. */
fun acmsTitle(type: String, report: String): String? {
    if (!(type.startsWith("A31") || type.startsWith("A32"))) return null
    return when (report) {
        "01" -> "croisière moteur"; "02" -> "performances en croisière"; "04" -> "décollage moteur"
        "05" -> "moteur, à la demande"; "06" -> "veine gazeuse moteur"; "07" -> "mécanique moteur"
        "09" -> "divergence moteur"; "10" -> "démarrage moteur"; "11" -> "point fixe moteur"
        "13" -> "APU, démarrage et ralenti"; "14" -> "arrêt de l'APU"; "15" -> "charges à l'atterrissage"
        "19" -> "conditionnement d'air"; else -> null }
}

/** L'entrée, avec le cap et la distance de celle qu'elle remplace (même clé)
 *  quand elle n'en porte pas elle-même. */
fun DecEntry.keepGeo(old: DecEntry?): DecEntry =
    if (hasGeo || old == null || !old.hasGeo) this
    else copy(hasGeo = true, brg = old.brg, distM = old.distM)

/** La position qu'une entrée porte dans sa ligne DL_POS (« 48.12345 2.12345 »,
 *  degrés décimaux : radiosondes), null sinon. */
fun DecEntry.place(): Pair<Double, Double>? {
    val t = lines.firstOrNull { it.color == 2 }?.text?.trim()?.split(' ') ?: return null
    if (t.size != 2) return null
    val la = t[0].toDoubleOrNull() ?: return null
    val lo = t[1].toDoubleOrNull() ?: return null
    if (la < -90 || la > 90 || lo < -180 || lo > 180 || (la == 0.0 && lo == 0.0)) return null
    return la to lo
}

/** L'image SSTV en cours de réception sur le poste, tirée ligne à ligne. */
data class SstvRx(
    val state: Int = 0,           // 0 rien, 1 réception, 2 complète
    val mode: String = "",
    val srcLine: Int = 0,
    val srcHeight: Int = 0,
    val images: Int = 0,
    val pixels: IntArray? = null, // 160 x 128 ARGB (l'aperçu, en direct)
    val version: Int = 0,         // change à chaque ligne reçue
    /* L'image entière que le poste garde dans sa mémoire flash, à la taille
     * où elle est arrivée : tirée d'un bloc une fois la réception finie,
     * sans réduction (le tirage ligne à ligne pendant la réception donnait
     * une image trouée — utilisateur, 19/12/2026). */
    val shotW: Int = 0,
    val shotH: Int = 0,
    val shotMode: String = "",
    val shotUtc: Long = 0,
    val shotRows: Int = 0,
    val shotPixels: IntArray? = null,   // shotW x shotH ARGB, une fois tirée
    val shotPct: Int = -1,              // -1 au repos, 0..100 pendant le tirage
    val shotVersion: Int = 0,
) {
    override fun equals(other: Any?) = other is SstvRx && other.version == version &&
        other.state == state && other.mode == mode && other.srcLine == srcLine &&
        other.srcHeight == srcHeight && other.images == images &&
        other.shotVersion == shotVersion && other.shotPct == shotPct
    override fun hashCode() = version * 31 + state
}

data class MsgUi(
    val link: LinkState = LinkState.Off,
    val ack: AckState = AckState(),
    val received: List<RxMsg> = emptyList(),
    val sent: List<SentMsg> = emptyList(),     // messages envoyés d'ici, récent en tête
    val stations: Map<String, Station> = emptyMap(),
    val note: String = "",
    val log: List<String> = emptyList(),       // journal BLE (diagnostic), récent en tête
    val traffic: List<String> = emptyList(),   // trafic APRS entendu (stations/télémétrie/statut), récent en tête
    val status: RadioStatus = RadioStatus(),   // fréquence, RSSI, mode (POLL vide)
    val radio: RadioChoice = RadioChoice.ANY,  // le poste trouvé, d'après son annonce Bluetooth
    val address: String = "",                  // l'adresse de son module (les noms sont tous pareils)
    val seenRadios: List<Pair<String, String>> = emptyList(), // postes vus à la dernière recherche : adresse, nom
    val decoded: List<DecEntry> = emptyList(), // miroir du journal des décodeurs, récent en tête
    // par décodeur, la dernière trame qui portait cap et distance : la boussole de
    // son écran ne dépend pas de ce que l'historique garde ou réordonne
    val lastGeo: Map<Int, DecEntry> = emptyMap(),
    val acars: Map<Long, AcarsBlock> = emptyMap(), // blocs ACARS entiers, par clé de fiche
    val decPopup: DecEntry? = null,            // trame reçue par le décodeur d'un VFO, à annoncer
    val sstv: SstvRx = SstvRx(),               // l'image SSTV reçue par le poste
    val panel: RadioPanel = RadioPanel(),      // l'écran du RM-08 (onglet Écran)
    val sat: SatScr = SatScr(),                // son écran satellites, quand il y est (at != 0)
    val channels: ChannelList = ChannelList(), // canaux mémoire (onglet Canaux)
    val hf: HfUi = HfUi(),                     // récepteur HF du RM-08 (onglet HF)
    val spots: Map<String, Ft8Spot> = emptyMap(), // stations FT8 à locator (carte)
    val posAck: Long = 0,                      // dernière position du téléphone acceptée par le poste (ms)
)

/**
 * Liaison permanente avec le poste pour les messages APRS : connexion,
 * requête d'état (le poste renvoie où en est l'ack, même après une coupure),
 * puis écoute des trames spontanées (état, messages reçus). Reconnexion
 * automatique tant que la session est demandée.
 */
class MessagesSession(private val context: Context, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(MsgUi())

    /** Un poste factice (captures d'écran, essais sans radio) : état, VFO, stations. */
    fun demo(sat: Boolean = false, popup: Boolean = false) {
        fun st(src: String, lat: Double, lon: Double, via: String, sym: Char = '>') =
            Station(src, true, lat, lon, '/', sym, 120, 67, 180, 42_000, 318, via, "essai", System.currentTimeMillis(), 3)
        Thread {
            while (true) {
                val t = System.currentTimeMillis()
                _state.update { it.copy(link = LinkState.Connected,
                    status = RadioStatus(freqHz = 145_650_000, rssi = -87, rxMode = 0x10, model = 2,
                        ssb = 1, sats = 12, hf = 0, vfoDec = 0x80 or 0x40 or 2, at = t),
                    panel = RadioPanel(active = 0, status = 1, dual = true, sql = 3, vbat = 7900, charge = 82,
                        rssi = -87, stepHz = 12_500, at = t, vfo = listOf(
                            PanelVfo(145_650_000, -600_000, 0, true, false, false, false, 12, 'H', "F1ZRE"),
                            PanelVfo(430_250_000, 0, 0, false, true, false, false, 0, 'L', ""),
                            PanelVfo(144_800_000, 0, 0, false, false, true, true, 0, 'L', ""))),
                    channels = ChannelList(count = 4, items = listOf(
                        MemChannel(pos = 0, rxHz = 145_500_000, name = "SIMPLEX"),
                        MemChannel(pos = 11, rxHz = 145_650_000, name = "F1ZRE"),
                        MemChannel(pos = 12, rxHz = 430_250_000, name = "F1ZPL"),
                        MemChannel(pos = 13, rxHz = 439_800_000, name = "F5ZKD")).associateBy { c -> c.pos }),
                    stations = mapOf(
                        "F4XYZ-9" to st("F4XYZ-9", 48.95, 2.05, "F1ZRE-3,F5ZAB-2"),
                        "F1ZRE-3" to st("F1ZRE-3", 48.86, 2.25, "", '#'),
                        "F5ZAB-2" to st("F5ZAB-2", 48.70, 2.38, "", '#'),
                        "F6ABC" to st("F6ABC", 48.62, 2.02, "", '-'))) }
                if (!popup && _state.value.decoded.isEmpty())
                    _state.update { it.copy(decoded = listOf(DecEntry(3, 0, -97, 42, 20240517, true, 312, 18400,
                        ' ', ' ', listOf(DecLine(1, "M10 912-2-12345"), DecLine(2, "48.80512 2.21733"),
                            DecLine(9, "alt 12480m  vs +5.2m/s"), DecLine(10, "hs 14.3m/s  hdg 075"),
                            DecLine(11, "-52.4C  RH 18%")), t))) }
                if (!popup && _state.value.acars.isEmpty()) {
                    val a = DecEntry(7, 0, -84, 1, 7001, false, 0, 0, ' ', ' ', listOf(
                        DecLine(1, "F-GKXA  AF1234"), DecLine(5, "on-board computer"),
                        DecLine(9, "to be continued  "), DecLine(5, "flight data"),
                        DecLine(0, "#DFB73133 -0227325965"), DecLine(0, "030D3)10201020 A10150")), t)
                    val b = a.copy(key = 7002, lines = listOf(
                        DecLine(1, "F-GKXA  AF1234"), DecLine(5, "on-board computer"), DecLine(5, "flight data"),
                        DecLine(0, "#DFB490849000)"), DecLine(0, "2726FC00FA8 087 40 798")), at = t + 4000)
                    val c = a.copy(key = 7003, rssi = -72, lines = listOf(DecLine(1, "F-GSQC  AF0025"),
                        DecLine(5, "link test, Air France"), DecLine(3, "no text")), at = t - 9000)
                    val d = a.copy(key = 7004, rssi = -81, count = 3, lines = listOf(DecLine(1, "D-AIZZ  LH1027"),
                        DecLine(5, "dep. clearance, Lufthansa"), DecLine(3, "cleared to EDDF"),
                        DecLine(7, "rwy 26R via LANVI8G"), DecLine(9, "squawk 4521  ATIS K")), at = t - 20000)
                    _state.update { it.copy(decoded = listOf(b, a, c, d) + it.decoded, acars = mapOf(
                        7004L to AcarsBlock(7004, "D-AIZZ", "", "A3", "", false,
                            "/PARDFYA.DC1/CLD 1531 270102 LFPG PDC 412 DLH1027 CLRD TO EDDF OFF 26R VIA LANVI8G SQUAWK 4521 NEXT FREQ 121.805 ATIS K", t - 20000),
                        7003L to AcarsBlock(7003, "F-GSQC", "AF0025", "Q0", "S12A", false, "", t - 9000),
                        7001L to AcarsBlock(7001, "F-GKXA", "AF1234", "H1", "D47A", true,
                            "#DFB73133 -0227325965 030D3)10201020 A10150 89 41100 -03 851 B10153 88 41100 -03 850 C10156 90 41000 -04 851", t),
                        7002L to AcarsBlock(7002, "F-GKXA", "AF1234", "H1", "D47B", false,
                            "#DFB490849000) 2726FC00FA8 087 40 798 3117504490849000) 2826FC00FA8 131 51 781 44 902", t + 4000))) }
                }
                if (popup && _state.value.decoded.isEmpty()) {
                    val e = DecEntry(2, 0, -92, 1, 1234567, false, 0, 0, ' ', ' ', listOf(
                        DecLine(1, "1234567  1200 Bd  F3"), DecLine(0, "INTERVENTION SECTEUR 4"),
                        DecLine(0, "RDV CASERNE 14H30")), t)
                    _state.update { it.copy(decoded = listOf(e), decPopup = e) }
                }
                if (sat) _state.update { it.copy(sat = SatScr(view = 1, title = "ISS", clock = "10:32:05",
                    status = "en vue  12 min", statusColor = 0x2FE6, npts = 9, up = true, az = 205, el = 38,
                    rx = 2, lit = 14, peak = 17, sRead = "S9+10", dbm = "-83 dBm", lineBig = 6, nheard = 5,
                    lines = listOf("Az 205  El 38  1240 km", "RX 437.8050  -6.2k", "TX 145.9900  +2.1k", "FM relais  CTCSS 67.0"),
                    lineColors = listOf(0xFFFF, 0xFDA0, 0x07FF, 0x94B2),
                    pts = listOf(310 to 0, 300 to 8, 285 to 18, 262 to 30, 232 to 39, 205 to 38, 180 to 30, 160 to 15, 150 to 0),
                    heard = listOf(SatHeard(285, 18, 6), SatHeard(262, 30, 11), SatHeard(240, 37, 15),
                        SatHeard(225, 39, 19), SatHeard(205, 38, 14)), at = t)) }
                Thread.sleep(1000)
            }
        }.apply { isDaemon = true }.start()
    }
    val state: StateFlow<MsgUi> = _state

    /** Appelé à chaque message reçu (pour la notification Android). */
    var onMessage: ((RxMsg) -> Unit)? = null

    private var job: Job? = null
    @Volatile private var link: BleTransport? = null
    @Volatile private var wanted = false

    /** Le modèle de poste à chercher (choisi au bouton Connexion). */
    @Volatile var choice: RadioChoice = RadioChoice.ANY

    /** Un poste connu, visé par l'adresse de son module : [choice] est alors
     *  laissé de côté (KnownRadios). "" ou null = par modèle, comme avant. */
    @Volatile var pinned: String? = null
    /** Comment l'appeler dans les messages ("Le mobile introuvable"). */
    @Volatile var pinnedLabel: String = ""

    /** Un poste a répondu : son adresse, son nom annoncé et son modèle, pour
     *  que l'appli le reconnaisse la prochaine fois. */
    var onRadioSeen: ((String, String, Int) -> Unit)? = null

    /** Le modèle imposé à la main pour une adresse (0 = celui qu'il annonce) :
     *  de quoi corriger une reconnaissance fausse. */
    var modelOf: ((String) -> Int)? = null
    @Volatile private var seenModel = 0

    /* La position du téléphone pour le poste (POSSET) : la dernière donnée,
     * renvoyée quand elle change (5 s au moins entre deux) et toutes les 30 s. */
    @Volatile private var posData: ByteArray? = null
    @Volatile private var posNew = false
    @Volatile private var posSentAt = 0L

    /** Donne la position à transmettre au poste ; null : ne plus rien envoyer. */
    fun setPosition(p: ByteArray?) {
        if (p != null && posData?.contentEquals(p) == true) return
        posData = p
        posNew = p != null
    }
    @Volatile private var pollFast = false   // interroger vite (station/msg récent)
    @Volatile private var lending = false    // la photo emprunte la liaison : pause du poll
    private var seq = 1

    /* Miroir de l'image SSTV reçue : tirée ligne à ligne (IMGREAD) quand
     * l'écran RX SSTV est visible. Une rangée reste « à lire » tant que sa
     * réponse n'est pas arrivée (le module BLE perd des trames). */
    @Volatile private var imgWatch = false
    private val imgDirty = ArrayDeque<Int>()      // rangées à (re)lire, sous synchronized
    @Volatile private var imgInfoAt = 0L          // dernière IMGINFO reçue
    @Volatile private var imgInfoAsked = 0L
    private var imgLastLines = 0L
    private var imgLastRow = 0
    private var imgLastState = 0
    private var imgPixels: IntArray? = null
    private var imgVersion = 0
    /* L'image entière gardée par le poste : son empreinte (ce que SHOTINFO
     * annonce), l'avancement du tirage et les pixels. */
    @Volatile private var shotAsked = 0L
    private var shotKey = ""            // "" : rien de tiré
    private var shotWant = ""           // l'empreinte en cours de tirage
    private var shotOff = 0             // octets déjà reçus
    private var shotW = 0
    private var shotH = 0
    private var shotPx: IntArray? = null
    private var shotVer = 0
    /** Appelée avec l'image entière dès qu'elle est tirée (enregistrement). */
    @Volatile var onShot: ((IntArray, Int, Int, String, Long) -> Unit)? = null
    private var reqTick = 0
    /* réveil du poller dès qu'une ligne d'image arrive : la suivante part au
     * rythme des réponses (RTT ~20-60 ms) au lieu du tick fixe — mesuré au
     * banc PC 2026-11-24 : le lien est borné par l'aller-retour BLE, pas par
     * l'UART 115200 ni le MTU ; fenêtre > 2 déborde le tampon du module */
    private val kick = Channel<Unit>(Channel.CONFLATED)

    /* la photo emprunte la liaison établie : demande et fin d'emprunt */
    private val lendCh = Channel<CompletableDeferred<BleTransport>>(1)
    private var lendEnd: CompletableDeferred<Unit>? = null

    /**
     * Prête la liaison connectée au transfert de photo (même connexion,
     * MTU déjà négocié : rien ne coupe) ; null si pas de liaison — le
     * transfert fera alors sa propre connexion.
     */
    suspend fun borrowForTransfer(): BleTransport? {
        if (link == null || _state.value.link != LinkState.Connected) return null
        val ask = CompletableDeferred<BleTransport>()
        if (!lendCh.trySend(ask).isSuccess) return null
        return withTimeoutOrNull(2_000) { ask.await() }
    }

    /** Fin du transfert : la lecture des messages reprend sur la liaison. */
    fun endBorrow() {
        lendEnd?.complete(Unit)
    }

    val active: Boolean get() = wanted

    fun start() {
        if (wanted) return
        wanted = true
        job = scope.launch { loop() }
    }

    fun stop() {
        wanted = false
        job?.cancel()
        job = null
        runCatching { link?.close() }
        link = null
        // le poste n'est plus connu : la prochaine liaison peut être l'autre
        // (RD-55 ou RM-08), son premier POLL le dira
        _state.update { it.copy(link = LinkState.Off, status = RadioStatus(), channels = ChannelList(), posAck = 0) }
    }

    /** Coupe la liaison le temps d'un transfert de photo, puis reprend. */
    fun pause() {
        job?.cancel()
        job = null
        runCatching { link?.close() }
        link = null
        if (wanted) _state.update { it.copy(link = LinkState.Lost(L("photo en cours"))) }
    }

    fun resume() {
        if (wanted && job == null) job = scope.launch { loop() }
    }

    private suspend fun loop() {
        while (wanted) {
            val t = BleTransport(context)
            var poller: Job? = null
            try {
                _state.update { it.copy(link = LinkState.Searching) }
                if (!t.bluetoothOn) throw TransferException(L("Bluetooth du téléphone éteint"))
                val want = choice
                val pin = pinned?.takeIf { it.isNotEmpty() }
                val who = pinnedLabel.ifEmpty { L("Le poste choisi") }
                val dev = t.find(want = want, address = pin).also {
                    val list = synchronized(t.candidates) { t.candidates.toList() }
                    _state.update { s -> s.copy(seenRadios = list) }
                } ?: throw TransferException(when {
                    pin != null && t.others > 0 ->
                        L("{} introuvable ({} autre(s) poste(s) vu(s))", who, t.others)
                    pin != null -> L("{} introuvable : son Bluetooth est-il allumé ?", who)
                    want != RadioChoice.ANY && t.others > 0 ->
                        L("{} introuvable ({} autre(s) poste(s) vu(s))", L(want.label), t.others)
                    want != RadioChoice.ANY -> L("{} introuvable : son Bluetooth est-il allumé ?", L(want.label))
                    else -> L("poste introuvable : Service → BT → ON ?")
                })
                seenModel = 0
                t.connect(dev) { t.find(timeoutMs = 6_000, want = want, address = pin) }
                link = t
                // chunk 202 = MTU négocié à 247 ; chunk 20 = repli MTU 23,
                // l'envoi d'image est alors ~10x plus lent (diagnostic)
                log(L("connecté au poste (MTU {}, écritures de {} o)", t.mtu, t.chunk))
                decLive = false
                _state.update { it.copy(link = LinkState.Connected, note = "", radio = t.kind,
                                        address = t.foundAddress) }
                onRadioSeen?.invoke(t.foundAddress, t.foundName, 0)   // vu, modèle encore inconnu
                // rattrapage : où en est l'ack (le poste a continué sans nous)
                t.write(Proto.frame(Proto.MSGSTATE, nextSeq()))
                // l'heure du téléphone : les satellites en ont besoin sans GPS
                t.write(timeFrame())
                // ce poste sait-il donner ses canaux ? (onglets Canaux et Relais)
                posSentAt = 0
                _state.update { it.copy(channels = ChannelList(), posAck = 0) }
                probeChannels()
                // Interrogation régulière : chaque POLL maintient la liaison
                // active et tire un élément (état / station / message). Plus
                // vite quand ça défile, au ralenti sinon. En pause pendant la
                // photo (elle emprunte la liaison).
                pollFast = false
                poller = scope.launch {
                    var fails = 0
                    var askedAt = 0L
                    while (true) {
                        if (!lending) {
                            // un message attend son ack : l'état est redemandé
                            // toutes les 4 s (la réponse qui annonce un
                            // changement peut se perdre, et le poste ne la
                            // redonne pas de lui-même)
                            val nowMs = System.currentTimeMillis()
                            val askState = nowMs - askedAt > 4000 &&
                                _state.value.sent.any { it.state <= 1 }
                            if (askState) askedAt = nowMs
                            val ok = runCatching {
                                t.write(if (askState) Proto.frame(Proto.MSGSTATE, nextSeq())
                                        else nextRequest())
                            }.isSuccess
                            if (!ok) { if (++fails % 5 == 1) log(L("POLL écriture en échec")) }
                            else fails = 0
                        }
                        // Cadence : assez rapide pour vider les rafales, assez
                        // douce pour ne pas saturer la file d'écriture du
                        // téléphone (~8/s quand ça défile, ~3/s au repos).
                        // Pendant un tirage d'image, une ligne reçue réveille
                        // tout de suite (rythme = l'aller-retour BLE).
                        val imgBusy = imgWatch && synchronized(imgDirty) { imgDirty.isNotEmpty() }
                        val waitMs = if (pollFast || imgBusy) 120L else 350L
                        withTimeoutOrNull(waitMs) { kick.receive() }
                    }
                }
                val parser = ReplyParser()
                while (true) {
                    val got = select<Any?> {
                        lendCh.onReceive { it }
                        t.incoming.onReceiveCatching { r -> r.getOrNull() }
                    }
                    when (got) {
                        is CompletableDeferred<*> -> {
                            // la photo prend la liaison ; on suspend le poll et
                            // on attend sa fin
                            val done = CompletableDeferred<Unit>()
                            lendEnd = done
                            lending = true
                            @Suppress("UNCHECKED_CAST")
                            (got as CompletableDeferred<BleTransport>).complete(t)
                            done.await()
                            lending = false
                            // la liaison a pu tomber pendant le transfert
                            t.write(Proto.frame(Proto.MSGSTATE, nextSeq()))
                            t.write(timeFrame())
                        }
                        is ByteArray -> for (r in parser.feed(got)) dispatch(r)
                        else -> throw TransferException(L("liaison coupée"))
                    }
                }
            } catch (e: Exception) {
                poller?.cancel()
                lending = false
                if (!wanted) break
                link = null
                runCatching { t.close() }
                log(L("liaison coupée : {}", e.message ?: "?"))
                _state.update { it.copy(link = LinkState.Lost(e.message ?: L("liaison coupée"))) }
                delay(5_000)
            }
        }
    }

    private fun nextSeq(): Int { seq = seq % 255 + 1; return seq }

    /** TIMESET : l'heure UTC du téléphone, en secondes. */
    private fun timeFrame(): ByteArray =
        Proto.frame(Proto.TIMESET, nextSeq(), Proto.le32((System.currentTimeMillis() / 1000).toInt()))

    /**
     * La prochaine requête du poller : POLL d'ordinaire ; quand l'écran
     * RX SSTV est visible, l'état de l'image toutes les ~1,5 s et les
     * rangées manquantes entre deux (1 POLL sur 4 est préservé pour que
     * stations, messages et décodeurs continuent d'arriver).
     */
    private fun nextRequest(): ByteArray {
        // Canaux mémoire : la liste (aussi pour savoir quand un changement
        // est appliqué), puis les canaux un par un ; 1 POLL sur 3 est gardé
        chanTick++
        val nowC = System.currentTimeMillis()
        if (chanListWanted && chanGiveUpAt != 0L && nowC > chanGiveUpAt && chanWaitUntil == 0L) {
            // pas de réponse : ce poste ne connaît pas les canaux par la liaison
            chanListWanted = false
            chanGiveUpAt = 0
            _state.update { it.copy(channels = it.channels.copy(loading = false)) }
        }
        posData?.let { p ->
            if (nowC - posSentAt > (if (posNew) 5_000 else 30_000)) {
                posSentAt = nowC
                posNew = false
                return Proto.frame(Proto.POSSET, nextSeq(), p)
            }
        }
        if (chanListWanted && nowC - chanListAsked > 400) {
            chanListAsked = nowC
            return Proto.frame(Proto.CHLIST, nextSeq())
        }
        if (chanTick % 3 != 0) {
            val pos = synchronized(chanQueue) {
                val r = chanQueue.removeFirstOrNull()
                if (r != null) chanQueue.addLast(r)      // retirée à la réponse seulement
                r
            }
            if (pos != null)
                return Proto.frame(Proto.CHREAD, nextSeq(),
                    byteArrayOf(pos.toByte(), (pos shr 8).toByte()))
        }
        // l'écran satellites : ses pages à tour de rôle quand il est ouvert,
        // une question toutes les deux secondes sinon
        if (panelWatch && _state.value.status.sats >= 0) {
            val now = System.currentTimeMillis()
            val open = _state.value.sat.at != 0L && now - _state.value.sat.at < 5_000
            if (now - satAsked > (if (open) 450 else 2_000)) {
                satAsked = now
                val cyc = if (!open) SAT_CLOSED else if (_state.value.sat.view == 1) SAT_TRACK else SAT_LIST
                val page = cyc[satTick++ % cyc.size]
                return Proto.frame(Proto.SATSCR, nextSeq(), byteArrayOf(page.toByte()))
            }
        }
        if (panelWatch) {
            val now = System.currentTimeMillis()
            if (now - panelAsked > 500) {
                panelAsked = now
                return Proto.frame(Proto.PANEL, nextSeq())
            }
        }
        // Récepteur HF du RM-08 : messages FT8 et texte CW / RTTY, chaque
        // seconde quand son écran est ouvert (ou l'onglet HF visible), aussitôt
        // tant que le poste en a d'autres (1 POLL sur 3 gardé)
        if (hfWatch || _state.value.status.hfOpen) {
            hfTick++
            val now = System.currentTimeMillis()
            if ((hfMore && hfTick % 3 != 0) || now - hfAsked > 1_000) {
                hfAsked = now
                return Proto.frame(Proto.HFREAD, nextSeq(),
                    Proto.le32(ft8Last.toInt()) + Proto.le32(txtPos.toInt()))
            }
        }
        if (imgWatch) {
            reqTick++
            val now = System.currentTimeMillis()
            // le tirage de l'image entière passe devant : un bloc par aller-retour
            if (shotWant.isNotEmpty())
                return Proto.frame(Proto.SHOTREAD, nextSeq(), Proto.le32(shotOff))
            if (now - shotAsked > 3_000) {
                shotAsked = now
                return Proto.frame(Proto.SHOTINFO, nextSeq())
            }
            if (now - maxOf(imgInfoAt, imgInfoAsked) > 1_500) {
                imgInfoAsked = now
                return Proto.frame(Proto.IMGINFO, nextSeq())
            }
            if (reqTick % 4 != 0) {
                val row = synchronized(imgDirty) {
                    val r = imgDirty.removeFirstOrNull()
                    if (r != null) imgDirty.addLast(r)   // retirée à la réponse seulement
                    r
                }
                if (row != null)
                    return Proto.frame(Proto.IMGREAD, nextSeq(), byteArrayOf(row.toByte()))
            }
        }
        return Proto.frame(Proto.POLL, nextSeq())
    }

    /* Canaux mémoire : la liste est relue en entier à la demande et après
     * chaque changement (le poste l'applique un instant après l'avoir pris :
     * son compteur de changements, dans CHLIST, dit quand c'est fait). */
    private val chanQueue = ArrayDeque<Int>()
    @Volatile private var chanListWanted = false
    @Volatile private var chanListAsked = 0L
    @Volatile private var chanSerial = -1         // compteur vu avant le changement en cours
    @Volatile private var chanSeen = -1           // dernier compteur lu dans une CHLIST
    @Volatile private var chanWaitUntil = 0L      // changement en attente jusque-là
    @Volatile private var chanGiveUpAt = 0L       // sans réponse à cette heure : poste sans canaux
    private var chanTick = 0

    /** Relit la liste des canaux du poste. */
    fun refreshChannels() {
        chanWaitUntil = 0
        chanSerial = -1
        chanListAsked = 0
        chanGiveUpAt = System.currentTimeMillis() + 5_000
        chanListWanted = true
        _state.update { it.copy(channels = it.channels.copy(loading = true, note = "")) }
    }

    /** À la connexion : demande la liste sans rien afficher tant que le poste n'a pas répondu. */
    private fun probeChannels() {
        chanWaitUntil = 0
        chanSerial = -1
        chanListAsked = 0
        chanGiveUpAt = System.currentTimeMillis() + 5_000
        chanListWanted = true
    }

    /**
     * Crée plusieurs canaux à la suite (onglet Relais) : chacun attend que le
     * poste ait confirmé le précédent. Rend le nombre de canaux créés.
     */
    suspend fun saveChannels(list: List<MemChannel>, progress: (Int) -> Unit): Int {
        var done = 0
        for (c in list) {
            if (_state.value.link != LinkState.Connected) break
            if (!saveChannel(c)) break
            val until = System.currentTimeMillis() + 8_000
            while (chanWaitUntil != 0L && System.currentTimeMillis() < until) delay(100)
            if (chanWaitUntil != 0L || _state.value.channels.note.isNotEmpty()) break
            progress(++done)
        }
        return done
    }

    private suspend fun changeChannel(type: Int, payload: ByteArray): Boolean {
        chanGiveUpAt = 0
        chanSerial = chanSeen                     // le compteur d'avant ; -1 : inconnu
        chanWaitUntil = System.currentTimeMillis() + 6_000
        chanListAsked = 0
        chanListWanted = true                     // CHLIST jusqu'à voir le compteur bouger
        _state.update { it.copy(channels = it.channels.copy(loading = true, note = "")) }
        return send(type, payload)
    }

    /** Écrit un canal : à sa position, ou à la fin de la liste s'il est nouveau. */
    suspend fun saveChannel(c: MemChannel): Boolean =
        changeChannel(Proto.CHWRITE, byteArrayOf(c.pos.toByte(), (c.pos shr 8).toByte()) + c.wire())

    /** Supprime un canal : les suivants remontent d'un rang. */
    suspend fun deleteChannel(pos: Int): Boolean =
        changeChannel(Proto.CHDEL, byteArrayOf(pos.toByte(), (pos shr 8).toByte()))

    /** L'onglet Écran est visible : demander au poste ce que montre le sien. */
    @Volatile private var panelWatch = false
    @Volatile private var panelAsked = 0L
    fun watchPanel(on: Boolean) { panelWatch = on; panelAsked = 0 }
    @Volatile private var satAsked = 0L
    private var satTick = 0
    private val SAT_CLOSED = intArrayOf(0)
    private val SAT_TRACK = intArrayOf(0, 1, 0, 1, 2, 0, 1, 3, 0, 1, 4)
    private val SAT_LIST = intArrayOf(0, 1, 2, 3)

    /* Récepteur HF : où en est l'appli dans les messages FT8 et le texte du poste */
    @Volatile private var hfWatch = false
    @Volatile private var hfMore = false
    @Volatile private var hfAsked = 0L
    private var hfTick = 0
    @Volatile private var ft8Last = 0L
    private var ft8Uid = 0L                       // numéro des messages dans l'appli (Ft8Msg.uid)
    @Volatile private var txtPos = 0L
    private var txtSynced = false

    /** L'onglet HF est visible : interroger le poste même s'il n'a pas l'écran HF. */
    fun watchHf(on: Boolean) { hfWatch = on; if (on) hfAsked = 0 }

    /** Vide les messages FT8 et le texte reçus (côté appli). */
    fun clearHf() { _state.update { it.copy(hf = it.hf.copy(ft8 = emptyList(), text = "")) } }

    /** Retire de la carte les stations FT8. */
    fun clearSpots() { _state.update { it.copy(spots = emptyMap()) } }

    private fun hfReply(h: HfReply) {
        val now = System.currentTimeMillis()
        // FT8 : une numérotation qui recule = le poste a redémarré
        if (h.ft8Newest < ft8Last) ft8Last = 0
        val fresh = h.ft8.filter { it.seq > ft8Last }.map { it.copy(uid = ++ft8Uid) }
        if (h.ft8.isNotEmpty()) ft8Last = maxOf(ft8Last, h.ft8.last().seq)
        else if (h.ft8First > h.ft8Newest) ft8Last = h.ft8Newest    // effacés dans le poste
        // texte : un total qui recule = redémarrage ; un saut = des caractères perdus
        if (h.txtTotal < txtPos) txtPos = h.txtStart
        var add = ""
        if (txtSynced && h.txtStart > txtPos) add = " … "
        add += h.text
        txtPos = h.txtStart + h.text.length
        txtSynced = true
        hfMore = h.ft8Newest > ft8Last || h.txtTotal > txtPos

        _state.update { st ->
            var spots = st.spots
            for (m in fresh) {
                val (call, grid) = m.grid ?: continue
                val (lat, lon) = HfParse.center(grid)
                val n = (spots[call]?.count ?: 0) + 1
                spots = spots + (call to Ft8Spot(call, grid, lat, lon, m.snr, m.hz, m.text, m.at, n))
            }
            if (spots.size > 600)
                spots = spots.values.sortedByDescending { it.at }.take(500).associateBy { it.call }
            st.copy(spots = spots, hf = st.hf.copy(open = h.open, dec = h.dec, mode = h.mode,
                hz = h.hz, clock = h.clock, status = h.status,
                ft8 = if (fresh.isEmpty()) st.hf.ft8 else (fresh.asReversed() + st.hf.ft8).take(HfUi.FT8_KEEP),
                text = if (add.isEmpty()) st.hf.text else (st.hf.text + add).takeLast(HfUi.TEXT_KEEP),
                at = now))
        }
        if (fresh.isNotEmpty()) log("← FT8 ${fresh.size} message(s)")
    }

    /** Alternat de l'appli (RM-08) : à répéter deux fois par seconde tant
     *  qu'il est tenu, le poste retombe seul 1,5 s après la dernière trame. */
    /** Un bloc de voix du téléphone, pendant l'émission (pas de réponse du poste). */
    suspend fun voice(block: ByteArray): Boolean = send(Proto.AUDIO, block)

    suspend fun ptt(on: Boolean, audio: Boolean = false, voice: Boolean = false): Boolean =
        send(Proto.PTT, byteArrayOf(if (on) 1 else 0, ((if (audio) 1 else 0) or (if (voice) 2 else 0)).toByte()))

    /** VFO en service du RM-08 (0 = A, 1 = B ; 2 réservé), comme sa touche A/B. */
    suspend fun vfoSel(vfo: Int): Boolean = send(Proto.VFOSEL, byteArrayOf(vfo.toByte()))

    /** Un cran du squelch (0), du pas (1) ou de la puissance (2) du VFO en service, comme aux touches du poste. */
    suspend fun vfoSet(what: Int, up: Boolean): Boolean =
        send(Proto.VFOSET, byteArrayOf(what.toByte(), (if (up) 1 else 0xFF).toByte()))

    /** Décodeur gardé sur un VFO (réglage du poste, RadioStatus.vfoDecValue) : le poste reste sur ses VFO. */
    suspend fun vfoDec(value: Int): Boolean = send(Proto.VFODEC, byteArrayOf(value.toByte()))

    /** Le VFO en service sur un canal mémoire (sa position), TO_VFO ou TO_MEM. */
    suspend fun chSel(pos: Int): Boolean =
        send(Proto.CHSEL, byteArrayOf(pos.toByte(), (pos shr 8).toByte()))

    /** Balayage des canaux cochés : marche ou arrêt, sur ce VFO (0..2). */
    suspend fun scan(on: Boolean, vfo: Int): Boolean =
        send(Proto.SCAN, byteArrayOf(if (on) 1 else 0, vfo.toByte()))

    /** L'annonce d'une trame décodée a été vue. */
    fun dismissPopup() = _state.update { it.copy(decPopup = null) }

    /* Le poste rejoue son historique à la connexion : on n'annonce une trame
     * qu'une fois ce rattrapage fini (premier état reçu : plus rien en attente). */
    @Volatile private var decLive = false

    /** L'écran RX SSTV est visible : tirer l'image du poste. */
    fun watchImage(on: Boolean) {
        imgWatch = on
        if (on) { imgInfoAt = 0; imgInfoAsked = 0 }
        else synchronized(imgDirty) { imgDirty.clear() }
    }

    /** Bascule le poste de mode (télécommande) : kind = enum decoderKind du
     *  firmware (0 SARSAT … 6 MARINE, 7 ACARS), 0xFF = retour FM ; freqHz 0 = celle
     *  du mode ; rxMode (canal FM seulement) = b0-1 FM/DISC/AM + b4 narrow,
     *  0xFF = inchangé. L'écran du poste suit ; l'état POLL confirme. */
    suspend fun setMode(kind: Int, freqHz: Long = 0, rxMode: Int = 0xFF): Boolean =
        send(Proto.MODESET, byteArrayOf(kind.toByte(),
            freqHz.toByte(), (freqHz shr 8).toByte(),
            (freqHz shr 16).toByte(), (freqHz shr 24).toByte(),
            rxMode.toByte()))

    /** Émet la photo stockée dans le poste (enum sstvMode), 0xFF = stop. */
    suspend fun sstvTx(mode: Int): Boolean = send(Proto.SSTVTX, byteArrayOf(mode.toByte()))
    suspend fun sstvStop(): Boolean = sstvTx(0xFF)

    /** Vide le journal des décodeurs côté appli. */
    private var acarsKey = 0L
    private val acarsBuf = java.io.ByteArrayOutputStream()

    fun clearDecoded() { _state.update { it.copy(decoded = emptyList(), acars = emptyMap(), lastGeo = emptyMap()) } }

    private val logFmt = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)
    /** Ajoute une ligne horodatée au journal (200 lignes gardées, récent en tête). */
    fun log(line: String) {
        val l = "${logFmt.format(Date())}  $line"
        _state.update { it.copy(log = (listOf(l) + it.log).take(200)) }
    }

    /** Ajoute une ligne au trafic APRS (150 lignes, récent en tête). */
    fun traffic(line: String) {
        val l = "${logFmt.format(Date())}  $line"
        _state.update { it.copy(traffic = (listOf(l) + it.traffic).take(150)) }
    }

    private fun frameName(type: Int): String = when (type and 0x7F) {
        Proto.MSGSTATE -> "ETAT"; Proto.MSGRX -> "MSG"; Proto.STNRX -> "STATION"
        Proto.HELLO -> "HELLO"; Proto.MSGSEND -> "ENVOI"; Proto.RPTSEND -> "REPORT"
        Proto.ACARSTXT -> "ACARSTXT"
        Proto.SARSEND -> "SARSAT"; Proto.DECRX -> "DECODE"; Proto.IMGINFO -> "IMGINFO"
        Proto.IMGREAD -> "IMGLIGNE"; Proto.SHOTINFO -> "IMGETAT"
        Proto.SHOTREAD -> "IMGBLOC"; Proto.SSTVTX -> "SSTVTX"; Proto.MODESET -> "MODE"
        Proto.HFREAD -> "HF"
        else -> "0x%02X".format(type)
    }

    private fun str(p: ByteArray, from: Int, len: Int): String {
        var n = 0
        while (n < len && from + n < p.size && p[from + n].toInt() != 0) n++
        return String(p, from, n, Charsets.ISO_8859_1).trim()
    }

    /** Où va le son reçu du poste (trames AUDIO), s'il est écouté. */
    @Volatile var onAudio: ((ByteArray) -> Unit)? = null

    private fun dispatch(r: Reply) {
        val type = r.type and 0x7F
        // Son reçu par le poste : droit au haut-parleur du téléphone
        if (type == Proto.AUDIO) { onAudio?.invoke(r.payload); return }
        // Un POLL vide (rien en attente) porte l'état du poste : fréquence,
        // RSSI, mode, émission SSTV. On ralentit, pas de log (trop de bruit).
        if (type == Proto.POLL) {
            if (r.payload.size >= 10) {
                decLive = true
                val p = r.payload
                val f = (p[0].toLong() and 0xFF) or ((p[1].toLong() and 0xFF) shl 8) or
                    ((p[2].toLong() and 0xFF) shl 16) or ((p[3].toLong() and 0xFF) shl 24)
                val rs = ((p[4].toInt() and 0xFF) or (p[5].toInt() shl 8))
                val flags = p[7].toInt() and 0xFF
                _state.update { it.copy(status = RadioStatus(
                    freqHz = f, rssi = rs, kind = p[6].toInt() and 0xFF,
                    decoderOn = (flags and 1) != 0, sstvTx = (flags and 2) != 0,
                    sstvState = p[8].toInt() and 0xFF, sstvPct = p[9].toInt() and 0xFF,
                    rxMode = if (p.size >= 11) p[10].toInt() and 0xFF else 0xFF,
                    // l'UV-5R Mini se dit « 1 » (il parle comme un RD-55) : on le
                    // reconnaît à son annonce Bluetooth ; 3 = UV-5R Mini
                    model = (if (p.size >= 12) p[11].toInt() and 0xFF else 1).let { m ->
                        val auto = if (m == 1 && it.radio == RadioChoice.MINI) 3 else m
                        val set = modelOf?.invoke(it.address) ?: 0
                        if (set > 0) set else auto
                    },
                    ssb = if (p.size >= 13) p[12].toInt() and 0xFF else -1,
                    sats = if (p.size >= 18) p[13].toInt() and 0xFF else -1,
                    satMade = if (p.size >= 18) ((p[14].toLong() and 0xFF) or ((p[15].toLong() and 0xFF) shl 8) or
                        ((p[16].toLong() and 0xFF) shl 16) or ((p[17].toLong() and 0xFF) shl 24)) else 0,
                    hf = if (p.size >= 19) p[18].toInt() and 0xFF else -1,
                    vfoDec = if (p.size >= 20) p[19].toInt() and 0xFF else -1,
                    at = System.currentTimeMillis())) }
                /* le modèle est rangé sous l'adresse du module : la prochaine
                 * recherche saura lequel des « walkie-talkie » est lequel */
                val now = _state.value
                /* ce que le poste annonce de lui-même, sans la correction à la
                 * main : c'est cela qu'on retient sous son adresse */
                val said = if (p.size >= 12) (p[11].toInt() and 0xFF) else 1
                if (said > 0 && said != seenModel && now.address.isNotEmpty()) {
                    seenModel = said
                    onRadioSeen?.invoke(now.address, "", said)
                }
            }
            pollFast = false
            return
        }
        // Le poste a pris la position du téléphone
        if (type == Proto.POSSET) {
            if (r.payload.isNotEmpty() && (r.payload[0].toInt() and 0xFF) == Proto.OK)
                _state.update { it.copy(posAck = System.currentTimeMillis()) }
            return
        }
        // Canaux mémoire : nombre, puis résultat et compteur des changements
        if (type == Proto.CHLIST) {
            val p = r.payload
            if (p.size < 6) return
            val n = (p[0].toInt() and 0xFF) or ((p[1].toInt() and 0xFF) shl 8)
            val max = (p[2].toInt() and 0xFF) or ((p[3].toInt() and 0xFF) shl 8)
            val result = p[4].toInt() and 0xFF
            val serial = p[5].toInt() and 0xFF
            val now = System.currentTimeMillis()
            chanSeen = serial
            if (chanWaitUntil != 0L) {
                // un changement est en cours : on attend que le compteur bouge
                // (compteur d'avant inconnu : on laisse une seconde au poste)
                if (chanSerial == -1) {
                    if (now < chanWaitUntil - 5_000) return
                } else if (serial == chanSerial && now < chanWaitUntil) return
                val note = when {
                    chanSerial != -1 && serial == chanSerial -> L("Le poste n'a pas confirmé le changement.")
                    result != Proto.OK -> L("Le poste n'a pas pu enregistrer (mémoire pleine ?).")
                    else -> ""
                }
                chanWaitUntil = 0
                chanSerial = -1
                _state.update { it.copy(channels = it.channels.copy(note = note)) }
            }
            chanListWanted = false
            chanGiveUpAt = 0
            synchronized(chanQueue) {
                chanQueue.clear()
                for (i in 0 until n) chanQueue.addLast(i)
                chanQueue.addLast(MemChannel.APRS)
            }
            _state.update { it.copy(channels = it.channels.copy(count = n, max = max,
                items = emptyMap(), loading = true)) }
            return
        }
        if (type == Proto.CHREAD) {
            val p = r.payload
            if (p.size < 3) return
            val pos = (p[1].toInt() and 0xFF) or ((p[2].toInt() and 0xFF) shl 8)
            val left = synchronized(chanQueue) { chanQueue.remove(pos); chanQueue.size }
            if ((p[0].toInt() and 0xFF) == Proto.OK && p.size >= 3 + 34) {
                val c = MemChannel.parse(pos, p, 3)
                _state.update { it.copy(channels = it.channels.copy(
                    items = it.channels.items + (pos to c), loading = left > 0)) }
            } else _state.update { it.copy(channels = it.channels.copy(loading = left > 0)) }
            return
        }
        // Le récepteur HF du RM-08 : son état, ses messages FT8, son texte
        if (type == Proto.HFREAD) {
            HfParse.reply(r.payload)?.let { hfReply(it) }
            return
        }
        // L'écran satellites du poste, une page à la fois
        if (type == Proto.SATSCR) {
            val p = r.payload
            if (p.size < 2) return
            if (p[0].toInt() == 0) { if (_state.value.sat.at != 0L) _state.update { it.copy(sat = SatScr()) }; return }
            if (p.size < 3) return
            fun u8(a: Int) = p[a].toInt() and 0xFF
            fun u16(a: Int) = u8(a) or (u8(a + 1) shl 8)
            fun s16(a: Int) = u16(a).toShort().toInt()
            fun str(a: Int, n: Int) = String(p, a, n, Charsets.ISO_8859_1).substringBefore('\u0000').trimEnd()
            val page = u8(1); val view = u8(2)
            val old = _state.value.sat.let { if (it.view == view) it else SatScr(view = view) }
            val nw = when {
                page == 0 && p.size >= 3 + 101 -> old.copy(
                    title = str(5, 18), clock = str(23, 10), status = str(33, 40), statusColor = u16(73),
                    nrows = u8(75), sel = u8(76), npts = u8(77), up = u8(78) != 0, az = s16(79),
                    el = p[81].toInt(), rx = u8(82), lit = u8(83), peak = u8(84),
                    sRead = str(85, 8), dbm = str(93, 10), lineBig = u8(103), nheard = u8(104),
                    at = System.currentTimeMillis())
                view == 1 && page == 1 && p.size >= 3 + 128 -> old.copy(
                    lines = (0 until 4).map { str(3 + it * 30, 30) },
                    lineColors = (0 until 4).map { u16(123 + it * 2) })
                view == 1 && page == 2 -> old.copy(
                    pts = (0 until (p.size - 3) / 3).map { s16(3 + it * 3) to p[5 + it * 3].toInt() })
                view == 1 && (page == 3 || page == 4) -> {
                    val got = (0 until (p.size - 3) / 4).map {
                        SatHeard(s16(3 + it * 4), p[5 + it * 4].toInt(), u8(6 + it * 4)) }
                    old.copy(heard = if (page == 3) got + old.heard.drop(45) else old.heard.take(45) + got)
                }
                view == 0 && page in 1..3 -> {
                    val got = (0 until (p.size - 3) / 34).map {
                        val o = 3 + it * 34
                        SatRow(str(o, 12), str(o + 12, 10), str(o + 22, 10), u16(o + 32)) }
                    val a0 = (page - 1) * 5
                    old.copy(rows = old.rows.take(a0) + List((a0 - old.rows.size).coerceAtLeast(0)) {
                        SatRow("", "", "", 0xFFFF) } + got + old.rows.drop(a0 + 5))
                }
                else -> old
            }
            _state.update { it.copy(sat = nw) }
            return
        }
        // L'écran du RM-08 : état commun (13 octets) puis trois emplacements de VFO de 25 octets
        if (type == Proto.PANEL) {
            val p = r.payload
            if (p.size < 13 + 3 * 25) return
            fun u8(a: Int) = p[a].toInt() and 0xFF
            fun u16(a: Int) = u8(a) or (u8(a + 1) shl 8)
            fun u32(a: Int) = (u16(a).toLong()) or (u16(a + 2).toLong() shl 16)
            val vfos = (0 until 3).map { i ->
                val o = 13 + i * 25
                val fl = u8(o + 9)
                PanelVfo(rxHz = u32(o), txOffHz = u32(o + 4).toInt(), mode = u8(o + 8),
                    memory = fl and 1 != 0, wide = fl and 2 != 0, aprs = fl and 4 != 0,
                    hidden = fl and 8 != 0, scanning = fl and 16 != 0,
                    chan = u16(o + 10), power = u8(o + 12).toChar(),
                    name = String(p, o + 13, 12, Charsets.ISO_8859_1).substringBefore('\u0000').trim())
            }
            _state.update { it.copy(panel = RadioPanel(
                active = u8(0).coerceIn(0, 2), status = u8(1), dual = u8(2) and 1 != 0, rxVfo = ((u8(2) shr 4) and 3) - 1,
                sql = u8(3), vbat = u16(4), charge = u8(6), rssi = u16(7).toShort().toInt(),
                stepHz = u32(9), vfo = vfos,
                scanVfo = if (p.size >= 91 && u8(88) <= 2) u8(88) else -1,
                scanAt = if (p.size >= 91) u8(89) else 0, scanN = if (p.size >= 91) u8(90) else 0,
                at = System.currentTimeMillis())) }
            return
        }
        // Une trame vient d'arriver : on interroge plus vite pour vider la file.
        if (type == Proto.STNRX || type == Proto.MSGRX || type == Proto.TRAFFIC ||
            type == Proto.DECRX || type == Proto.ACARSTXT) pollFast = true

        // Le texte entier d'un bloc ACARS, en un ou deux morceaux : clé (4),
        // drapeaux (1), position (1), longueur totale (1), morceau
        if (type == Proto.ACARSTXT) {
            val p = r.payload
            if (p.size < 7) return
            val key = (p[0].toLong() and 0xFF) or ((p[1].toLong() and 0xFF) shl 8) or
                ((p[2].toLong() and 0xFF) shl 16) or ((p[3].toLong() and 0xFF) shl 24)
            val off = p[5].toInt() and 0xFF
            val total = p[6].toInt() and 0xFF
            if (off == 0) { acarsBuf.reset(); acarsKey = key }
            if (key != acarsKey || off != acarsBuf.size()) return      // un morceau a manqué
            acarsBuf.write(p, 7, p.size - 7)
            if (acarsBuf.size() < total) return
            val b = parseAcarsBlock(key, p[4].toInt() and 0xFF,
                String(acarsBuf.toByteArray(), Charsets.ISO_8859_1), System.currentTimeMillis())
            acarsBuf.reset()
            if (b != null) _state.update { st ->
                val m = st.acars + (key to b)
                st.copy(acars = if (m.size <= 200) m
                    else m.entries.sortedBy { it.value.at }.drop(m.size - 200).associate { it.key to it.value })
            }
            log("← ACARS texte ${b?.reg.orEmpty()} ${b?.msgno.orEmpty()} ${total} car.")
            return
        }

        // Miroir des décodeurs : une entrée du journal du poste (btlink DECRX)
        if (type == Proto.DECRX) {
            if (r.payload.size < 19) return
            val p = r.payload
            fun u16(a: Int) = (p[a].toInt() and 0xFF) or ((p[a + 1].toInt() and 0xFF) shl 8)
            fun u32(a: Int) = (p[a].toLong() and 0xFF) or ((p[a + 1].toLong() and 0xFF) shl 8) or
                ((p[a + 2].toLong() and 0xFF) shl 16) or ((p[a + 3].toLong() and 0xFF) shl 24)
            val n = p[18].toInt() and 0xFF
            var pos = 19
            val lines = ArrayList<DecLine>(n)
            for (i in 0 until n) {
                if (pos + 2 > p.size) break
                val c = p[pos].toInt() and 0xFF
                val l = p[pos + 1].toInt() and 0xFF
                if (pos + 2 + l > p.size) break
                lines += DecLine(c, String(p, pos + 2, l, Charsets.ISO_8859_1))
                pos += 2 + l
            }
            val e = DecEntry(
                kind = p[0].toInt() and 0xFF, sub = p[1].toInt() and 0xFF,
                rssi = p[2].toInt(), count = u16(3), key = u32(5),
                hasGeo = p[9].toInt() != 0, brg = u16(10), distM = u32(12),
                symTable = (p[16].toInt() and 0xFF).toChar(),
                symCode = (p[17].toInt() and 0xFF).toChar(),
                lines = lines, at = System.currentTimeMillis())
            _state.update { st ->
                // le poste répète parfois une entrée (réordonnancements de son
                // historique) : même clé, même compteur, mêmes lignes = doublon
                val dup = st.decoded.take(8).any { d ->
                    d.kind == e.kind && d.key == e.key && d.key != 0L &&
                        d.count == e.count && d.lines == e.lines }
                if (dup) st else {
                    // une clé déjà connue est rafraîchie et remonte en tête
                    val rest = if (e.key != 0L)
                        st.decoded.filterNot { d -> d.kind == e.kind && d.key == e.key }
                    else st.decoded
                    // sa nouvelle trame ne porte pas toujours la position (ACARS : un
                    // message sans coordonnées après un autre qui en avait) : le cap
                    // et la distance déjà connus de cette clé sont gardés
                    val old = if (e.key != 0L)
                        st.decoded.firstOrNull { d -> d.kind == e.kind && d.key == e.key } else null
                    val e = e.keepGeo(old)
                    // décodeur d'un VFO (le poste n'est pas sur un écran de décodeur) :
                    // la trame est annoncée, l'APRS excepté (il a sa carte et ses stations)
                    val tell = decLive && st.status.vfoDecOn && e.kind != 1 && e.kind != 12
                    st.copy(decoded = (listOf(e) + rest).take(400),
                            lastGeo = if (e.hasGeo) st.lastGeo + (e.kind to e) else st.lastGeo,
                            decPopup = if (tell) e else st.decPopup)
                }
            }
            log("← DECODE ${RadioStatus.kindName(e.kind)} ${e.lines.firstOrNull()?.text ?: ""}")
            return
        }

        // L'image SSTV du poste : son état, puis ses rangées
        if (type == Proto.IMGINFO) {
            if (r.payload.size < 28) return
            val p = r.payload
            fun u16(a: Int) = (p[a].toInt() and 0xFF) or ((p[a + 1].toInt() and 0xFF) shl 8)
            val stt = p[0].toInt() and 0xFF
            val srcLine = u16(4); val srcHeight = u16(6)
            val lines = (p[8].toLong() and 0xFF) or ((p[9].toLong() and 0xFF) shl 8) or
                ((p[10].toLong() and 0xFF) shl 16) or ((p[11].toLong() and 0xFF) shl 24)
            val images = u16(12)
            val mode = str(p, 14, 14)
            imgInfoAt = System.currentTimeMillis()
            synchronized(imgDirty) {
                if (stt != 0 && imgPixels == null) {       // première vue : tout tirer
                    for (row in 0..127) if (!imgDirty.contains(row)) imgDirty.addLast(row)
                }
                if (lines < imgLastLines) imgLastRow = 0   // nouvelle image commencée
                if (lines != imgLastLines) {
                    val newRow = if (srcHeight > 0)
                        ((srcLine.toLong() * 127L) / srcHeight).toInt().coerceIn(0, 127) else 0
                    for (row in imgLastRow..newRow)
                        if (!imgDirty.contains(row)) imgDirty.addLast(row)
                    imgLastRow = newRow
                    imgLastLines = lines
                }
                if (stt == 2 && imgLastState != 2) {       // finie : une passe complète
                    for (row in 0..127) if (!imgDirty.contains(row)) imgDirty.addLast(row)
                }
                imgLastState = stt
            }
            _state.update { it.copy(sstv = it.sstv.copy(state = stt, mode = mode,
                srcLine = srcLine, srcHeight = srcHeight, images = images,
                pixels = imgPixels, version = imgVersion)) }
            return
        }
        if (type == Proto.SHOTINFO) {
            val p = r.payload
            if (p.size < 31) return
            fun u16(a: Int) = (p[a].toInt() and 0xFF) or ((p[a + 1].toInt() and 0xFF) shl 8)
            val stt = p[0].toInt() and 0xFF
            if (stt != 2) return
            val w = u16(1); val h = u16(3)
            val srcW = u16(6); val srcH = u16(8)
            val rows = u16(10)
            val utc = (p[12].toLong() and 0xFF) or ((p[13].toLong() and 0xFF) shl 8) or
                ((p[14].toLong() and 0xFF) shl 16) or ((p[15].toLong() and 0xFF) shl 24)
            val mode = str(p, 16, 14)
            if (w <= 0 || h <= 0 || w > 640 || h > 512) return
            val key = "$w/$h/$rows/$utc/$mode"
            _state.update { it.copy(sstv = it.sstv.copy(shotW = w, shotH = h, shotMode = mode,
                shotUtc = utc, shotRows = rows, srcHeight = if (srcH > 0) srcH else it.sstv.srcHeight)) }
            if (key == shotKey || key == shotWant) return
            // une image nouvelle : on la tire d'un bloc, sans réduction
            shotWant = key
            shotOff = 0
            shotW = w; shotH = h
            shotPx = IntArray(w * h)
            _state.update { it.copy(sstv = it.sstv.copy(shotPct = 0)) }
            kick.trySend(Unit)
            return
        }
        if (type == Proto.SHOTREAD) {
            val p = r.payload
            if (p.size < 4 || shotWant.isEmpty()) return
            val off = (p[0].toInt() and 0xFF) or ((p[1].toInt() and 0xFF) shl 8) or
                ((p[2].toInt() and 0xFF) shl 16) or ((p[3].toInt() and 0xFF) shl 24)
            val n = p.size - 4
            val px = shotPx
            val total = shotW * shotH * 2
            if (px == null || off != shotOff || n <= 0) {    // réponse en retard, ou plus rien
                if (n <= 0) { shotWant = ""; _state.update { it.copy(sstv = it.sstv.copy(shotPct = -1)) } }
                return
            }
            var i = 0
            var at = off / 2
            while (i + 1 < n && at < px.size) {              // RGB565 petit-boutien → ARGB
                val v = (p[4 + i].toInt() and 0xFF) or ((p[5 + i].toInt() and 0xFF) shl 8)
                val rr = ((v ushr 11) and 0x1F) * 255 / 31
                val gg = ((v ushr 5) and 0x3F) * 255 / 63
                val bb = (v and 0x1F) * 255 / 31
                px[at++] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                i += 2
            }
            shotOff = off + n
            if (shotOff >= total) {
                shotKey = shotWant
                shotWant = ""
                shotVer++
                val st = _state.value.sstv
                _state.update { it.copy(sstv = it.sstv.copy(shotPixels = px, shotPct = -1,
                    shotVersion = shotVer)) }
                onShot?.invoke(px, shotW, shotH, st.shotMode, st.shotUtc)
            } else {
                _state.update { it.copy(sstv = it.sstv.copy(
                    shotPct = (shotOff.toLong() * 100 / total).toInt())) }
                kick.trySend(Unit)
            }
            return
        }
        if (type == Proto.IMGREAD) {
            if (r.payload.size >= 1 + 160) {
                val row = r.payload[0].toInt() and 0xFF
                if (row < 128) {
                    val px = imgPixels ?: IntArray(160 * 128).also { imgPixels = it }
                    val o = row * 160
                    for (i in 0 until 160) {               // RGB332 (RRRGGGBB) → ARGB
                        val v = r.payload[1 + i].toInt() and 0xFF
                        val rr = ((v ushr 5) and 7) * 255 / 7
                        val gg = ((v ushr 2) and 7) * 255 / 7
                        val bb = (v and 3) * 255 / 3
                        px[o + i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
                    }
                    synchronized(imgDirty) { imgDirty.remove(row) }
                    imgVersion++
                    _state.update { it.copy(sstv = it.sstv.copy(pixels = px, version = imgVersion)) }
                    // d'autres lignes attendent : la prochaine requête part tout de suite
                    if (synchronized(imgDirty) { imgDirty.isNotEmpty() }) kick.trySend(Unit)
                }
            } else synchronized(imgDirty) { imgDirty.clear() }   // rien à lire
            return
        }
        // Trafic APRS décodé (toute trame entendue) : on l'ajoute au flux, et
        // on garantit une entrée Station (le trafic est fiable ; un STNRX perdu
        // ne doit pas faire disparaître la station de la liste). Le STNRX, lui,
        // y ajoutera la position et le symbole pour la carte.
        if (type == Proto.TRAFFIC) {
            val line = String(r.payload, Charsets.ISO_8859_1).trim()
            traffic(line)
            if (!line.contains(">")) {                 // pas un message
                // "src KIND content" : on sépare l'indicatif, le type et le texte
                val parts = line.split(" ", limit = 3)
                val src = parts.getOrNull(0)?.trim() ?: ""
                val kind = parts.getOrNull(1) ?: ""
                val content = parts.getOrNull(2)?.trim() ?: ""
                if (src.isNotEmpty()) {
                    val isTlm = kind == "TLM" || content.startsWith("T#")
                    val now = System.currentTimeMillis()
                    _state.update { st ->
                        val old = st.stations[src]
                        val merged = if (old != null) old.copy(
                            at = now, frames = old.frames + 1,
                            telemetry = if (isTlm && content.isNotBlank()) content else old.telemetry,
                            // le texte vient du Trafic (le STNRX ne le porte plus)
                            text = if (!isTlm && content.isNotBlank()) content else old.text,
                        ) else Station(src, false, 0.0, 0.0, '/', ' ', -1, -1,
                            null, null, null, "", if (isTlm) "" else content, now, 1,
                            telemetry = if (isTlm) content else "")
                        st.copy(stations = st.stations + (src to merged))
                    }
                }
            }
            return
        }
        val who = if (type == Proto.STNRX || type == Proto.MSGRX) str(r.payload, 0, 10) else ""
        val sym = if (type == Proto.STNRX && r.payload.size > 19)
            "  sym=${(r.payload[18].toInt() and 0xFF).toChar()}${(r.payload[19].toInt() and 0xFF).toChar()}" else ""
        log("← ${frameName(type)} seq=${r.seq} ${r.payload.size}o${if (who.isNotEmpty()) "  $who" else ""}$sym")
        when (type) {
            Proto.MSGSTATE -> if (r.payload.size >= 14) {
                val a = AckState(
                    state = r.payload[0].toInt() and 0xFF,
                    kind = r.payload[1].toInt() and 0xFF,
                    seq = r.payload[2].toInt() and 0xFF,
                    tries = r.payload[3].toInt() and 0xFF,
                    to = str(r.payload, 4, 10),
                )
                _state.update { it.copy(ack = a, sent = SentMsg.apply(it.sent, a)) }
            }
            Proto.MSGRX -> if (r.payload.size >= 18) {
                val m = RxMsg(
                    src = str(r.payload, 0, 10),
                    no = str(r.payload, 10, 8),
                    text = str(r.payload, 18, r.payload.size - 18),
                    at = System.currentTimeMillis(),
                )
                // une répétition du même message (réessais de l'expéditeur
                // tant que l'ack ne lui est pas parvenu) : ni nouvelle
                // carte, ni nouvelle notification
                val dup = _state.value.received.any {
                    it.src == m.src && it.text == m.text &&
                        (if (m.no.isNotEmpty()) it.no == m.no
                         else m.at - it.at < 120_000)
                }
                if (!dup) {
                    _state.update { it.copy(received = (listOf(m) + it.received).take(50)) }
                    onMessage?.invoke(m)
                }
            }
            Proto.STNRX -> if (r.payload.size >= 35) {
                val p = r.payload
                fun i32(at: Int) = (p[at].toInt() and 0xFF) or
                    ((p[at + 1].toInt() and 0xFF) shl 8) or
                    ((p[at + 2].toInt() and 0xFF) shl 16) or
                    ((p[at + 3].toInt()) shl 24)
                fun i16(at: Int) = ((p[at].toInt() and 0xFF) or
                    ((p[at + 1].toInt()) shl 8)).toShort().toInt()
                val src = str(p, 0, 10)
                if (src.isNotEmpty()) {
                    val alt = i32(24)
                    // octet 60 (ancien firmware : absent) = position présente
                    val hasPos = if (p.size > 60) p[60].toInt() != 0
                                 else (i32(10) != 0 || i32(14) != 0)
                    val old = _state.value.stations[src]
                    // STNRX = géométrie seule ; le texte/la télémétrie viennent
                    // du Trafic (on les garde). Une trame sans position ne doit
                    // pas écraser la position déjà connue.
                    val stn = if (!hasPos && old != null && old.hasPos) {
                        old.copy(
                            via = str(p, 35, 25).ifBlank { old.via },
                            at = System.currentTimeMillis(),
                            // le STNRX ne compte pas les trames (le Trafic le fait) :
                            // la géométrie est émise 2× par le poste pour fiabiliser
                            frames = old.frames,
                        )
                    } else Station(
                        src = src,
                        hasPos = hasPos,
                        lat = i32(10) / 1e5,
                        lon = i32(14) / 1e5,
                        symTable = (p[18].toInt() and 0xFF).toChar(),
                        symCode = (p[19].toInt() and 0xFF).toChar(),
                        course = i16(20),
                        speed = i16(22),
                        alt = if (alt == Int.MIN_VALUE) null else alt,
                        distM = if (p[34].toInt() != 0) (i32(28).toLong() and 0xFFFFFFFFL) else null,
                        brg = if (p[34].toInt() != 0)
                            ((p[32].toInt() and 0xFF) or ((p[33].toInt() and 0xFF) shl 8)) else null,
                        via = str(p, 35, 25),
                        text = old?.text ?: "",
                        at = System.currentTimeMillis(),
                        // le Trafic est l'unique compteur de trames (STNRX émis 2×)
                        frames = old?.frames ?: 0,
                        telemetry = old?.telemetry ?: "",
                    )
                    _state.update { it.copy(stations = it.stations + (src to stn)) }
                }
            }
            Proto.MSGSEND, Proto.RPTSEND, Proto.SARSEND -> if (r.payload.isNotEmpty()) {
                val ok = (r.payload[0].toInt() and 0xFF) == Proto.OK
                _state.update {
                    val sent = if (ok || type != Proto.MSGSEND) it.sent else {
                        val i = it.sent.indexOfFirst { e -> e.state == 0 }
                        if (i < 0) it.sent
                        else it.sent.toMutableList().also { l -> l[i] = l[i].copy(state = 4) }
                    }
                    it.copy(sent = sent, note = if (ok) "" else
                        L("le poste a refusé l'envoi : indicatif (Call) réglé ? mode FM ?"))
                }
            }
            Proto.SSTVTX -> if (r.payload.isNotEmpty()) {
                _state.update { it.copy(note = when (r.payload[0].toInt() and 0xFF) {
                    Proto.OK -> ""
                    Proto.REFUSED -> L("pas de photo dans le poste : envoyez-en une (onglet Photo)")
                    Proto.BUSY -> L("le poste émet déjà une image")
                    else -> L("émission SSTV refusée par le poste")
                }) }
            }
            Proto.MODESET -> if (r.payload.isNotEmpty()) {
                val ok = (r.payload[0].toInt() and 0xFF) == Proto.OK
                if (!ok) _state.update { it.copy(note = L("changement de mode refusé par le poste")) }
            }
        }
    }

    private suspend fun send(type: Int, payload: ByteArray): Boolean {
        val t = link ?: return false
        return runCatching { t.write(Proto.frame(type, nextSeq(), payload)) }.isSuccess
    }

    /** Message libre : destinataire (9 caractères au plus) et texte (67, norme APRS). */
    suspend fun sendMessage(to: String, text: String): Boolean {
        val p = ByteArray(10 + text.length.coerceAtMost(67))
        val tb = to.uppercase().toByteArray(Charsets.ISO_8859_1)
        System.arraycopy(tb, 0, p, 0, tb.size.coerceAtMost(9))
        val xb = text.toByteArray(Charsets.ISO_8859_1)
        System.arraycopy(xb, 0, p, 10, xb.size.coerceAtMost(67))
        val ok = send(Proto.MSGSEND, p)
        if (ok) {
            val now = System.currentTimeMillis()
            _state.update {
                // le poste ne suit qu'un envoi : le précédent encore en attente est abandonné
                val old = it.sent.map { e -> if (e.state <= 1) e.copy(state = 3) else e }
                it.copy(sent = (listOf(SentMsg(now, to.uppercase(), text.take(67), now)) + old).take(30))
            }
        }
        return ok
    }

    /** Renvoie un message de l'historique : il y reprend sa place en tête. */
    suspend fun resend(m: SentMsg): Boolean {
        _state.update { it.copy(sent = it.sent.filter { e -> e.id != m.id }) }
        return sendMessage(m.to, m.text)
    }

    fun removeSent(m: SentMsg) {
        _state.update { it.copy(sent = it.sent.filter { e -> e.id != m.id }) }
    }

    fun clearSent() {
        _state.update { it.copy(sent = emptyList()) }
    }

    /** Report 121 MHz : signal 0-9 (0 = balise pas entendue), cap 0-359. */
    suspend fun sendReport(sig: Int, dir: Int): Boolean {
        val d = if (sig == 0) 0xFFFF else dir.coerceIn(0, 359)
        return send(Proto.RPTSEND, byteArrayOf(sig.coerceIn(0, 9).toByte(),
            d.toByte(), (d shr 8).toByte()))
    }

    /** Report de la dernière balise 406 décodée par le poste. */
    suspend fun sendSarsat(): Boolean = send(Proto.SARSEND, ByteArray(0))

    /** Retire un message reçu de la liste (l'appui sur sa croix). */
    fun removeReceived(m: RxMsg) {
        _state.update { it.copy(received = it.received.filter { r -> r !== m }) }
    }

    /** Vide la liste des messages reçus. */
    fun clearReceived() {
        _state.update { it.copy(received = emptyList()) }
    }
}
