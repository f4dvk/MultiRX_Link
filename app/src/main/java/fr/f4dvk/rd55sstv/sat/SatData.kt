package fr.f4dvk.rd55sstv.sat

import fr.f4dvk.rd55sstv.L

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate

/**
 * Les satellites : éléments képlériens (TLE de CelesTrak, groupe
 * « amateur »), fréquences (base SatNOGS), et la table envoyée au poste
 * (core/sattable.h du firmware : en-tête de 16 octets, puis 168 octets par
 * satellite, petit-boutiste).
 */

/** Un émetteur, tel qu'il part au poste. */
data class SatTx(
    val downHz: Long,
    val upHz: Long = 0,
    /** CTCSS de la montée, en 0,1 Hz (0 = aucun). */
    val ctcss: Int = 0,
    val mode: Int = SatData.MODE_FM,
    val narrow: Boolean = false,
    val label: String = "",
    /** Le décodeur du poste qui va avec (SatData.DEC_*), 0 aucun. */
    val dec: Int = SatData.DEC_NONE,
) {
    fun toJson(): JSONObject = JSONObject().put("d", downHz).put("u", upHz).put("c", ctcss)
        .put("m", mode).put("n", narrow).put("l", label).put("x", dec)

    companion object {
        /** Les fréquences enregistrées avant le champ : le décodeur se déduit. */
        fun fromJson(o: JSONObject): SatTx {
            val mode = o.optInt("m")
            val label = o.optString("l")
            val dec = if (o.has("x")) o.optInt("x") else SatData.decOf(mode, label, "")
            return SatTx(o.optLong("d"), o.optLong("u"), o.optInt("c"), mode,
                o.optBoolean("n"), label, dec)
        }
    }
}

/** Un jeu de deux lignes, et ses éléments. */
data class Tle(val name: String, val norad: Int, val line1: String, val line2: String) {
    /** Époque, en secondes UTC depuis 1970. */
    val epoch: Double get() {
        val yy = line1.substring(18, 20).trim().toInt()
        val year = if (yy < 57) 2000 + yy else 1900 + yy
        val doy = line1.substring(20, 32).trim().toDouble()
        return (LocalDate.of(year, 1, 1).toEpochDay() + doy - 1.0) * 86400.0
    }
    val bstar: Double get() = SatData.expField(line1.substring(53, 61))
    val inclination: Double get() = line2.substring(8, 16).trim().toDouble()
    val raan: Double get() = line2.substring(17, 25).trim().toDouble()
    val eccentricity: Double get() = ("0." + line2.substring(26, 33).trim()).toDouble()
    val argPerigee: Double get() = line2.substring(34, 42).trim().toDouble()
    val meanAnomaly: Double get() = line2.substring(43, 51).trim().toDouble()
    val meanMotion: Double get() = line2.substring(52, 63).trim().toDouble()
}

/** Un satellite de la liste de l'appli. */
data class SatEntry(
    val tle: Tle,
    /** Nom court pour l'écran du poste (16 caractères au plus). */
    val short: String,
    /** Les émetteurs que SatNOGS donne, reçus par le poste. */
    val satnogs: List<SatTx>,
    /** Ceux qui partent au poste : ceux de l'utilisateur, sinon les meilleurs de SatNOGS. */
    val txs: List<SatTx>,
    val edited: Boolean,
    val selected: Boolean,
    /** Ajouté à la main par son numéro NORAD (CelesTrak). */
    val manual: Boolean = false,
) {
    val norad: Int get() = tle.norad
}

object SatData {
    const val MODE_FM = 0
    const val MODE_APRS = 1
    const val MODE_CW = 2
    const val MODE_DATA = 3
    const val MODE_LINEAR = 4
    const val MODE_OTHER = 5

    /*
     * Le décodeur du poste qu'un émetteur demande. Il part dans les bits 3:1
     * des drapeaux de la table (core/sattable.h) : le poste d'aujourd'hui n'y
     * lit que le bit 0 (canal étroit) et laisse le reste, la table reste donc
     * bonne pour lui comme pour celui qui saura basculer de décodeur.
     */
    const val DEC_NONE = 0
    const val DEC_APRS = 1          /* AFSK 1200 AX.25 : APRS et télémétrie  */
    const val DEC_SSTV = 2
    const val DEC_CW = 3
    const val DEC_TLM9K6 = 4        /* AX.25 en FSK 9600 Bd G3RUH            */
    const val DEC_TLM4K8 = 5        /* AX.25 en GFSK 4800 Bd                 */
    const val DEC_TLM1K2 = 6        /* AX.25 en FSK 1200 Bd (bande de base)  */
    const val DEC_OTHER = 7         /* hors de portée du poste (voir decOf)  */
    val DEC_NAMES get() = listOf(L("aucun"), "APRS", "SSTV", "CW",
                           "TLM 9k6", "TLM 4k8", "TLM 1k2", L("hors portée"))
    const val FLAG_NARROW = 0x01
    const val FLAG_DEC_SHIFT = 1

    /**
     * Le décodeur qui va avec un émetteur, d'après le mode de SatNOGS et son
     * débit. Le poste démodule la sortie du discriminateur FM : il lit donc
     * l'AFSK 1200 (APRS), le FSK/GFSK/GMSK jusqu'à 9600 bauds porté par de
     * l'AX.25, la CW et la SSTV. La BLU lui manque pour le BPSK des FUNcube,
     * et la réponse en fréquence pour le DUV des Fox-1 ou la LoRa : ces
     * émetteurs partent marqués « hors portée », ce que l'écran satellite
     * voit pour ne pas proposer un décodeur qui n'aboutirait pas.
     */
    fun decOf(mode: Int, label: String, description: String,
              modeTxt: String = "", baud: Double = 0.0): Int {
        if (label.contains("SSTV", true) || description.contains("SSTV", true) ||
            modeTxt.equals("SSTV", true)) return DEC_SSTV
        if (modeTxt.equals("CW", true) || mode == MODE_CW) return DEC_CW
        val m = modeTxt.uppercase()
        // la BLU, la mise en forme ou la bande leur manquent
        if (m.startsWith("BPSK") || m.startsWith("QPSK") || m.contains("LORA") ||
            m.startsWith("DUV") || m.startsWith("APT") || m.startsWith("DSTAR") ||
            m.startsWith("DMR") || m.startsWith("C4FM") || m.contains("OFDM")) return DEC_OTHER
        if (m.startsWith("AFSK")) {
            // Bell-202 : le décodeur APRS, quel que soit le contenu des trames
            return if (baud == 0.0 || baud <= 1200.0) DEC_APRS else DEC_OTHER
        }
        if (m.startsWith("FSK") || m.startsWith("GFSK") || m.startsWith("GMSK") ||
            m.startsWith("MSK") || m.startsWith("F1D") || m.startsWith("FM ")) {
            // le poste échantillonne à 48 kHz : cinq points par symbole à
            // 9600 bauds, c'est son plafond ; les débits intermédiaires
            // (2400, 19200) n'ont pas de place dans les trois bits de la
            // table et partent « hors portée »
            return when {
                baud in 9000.0..10000.0 -> DEC_TLM9K6
                baud in 4500.0..5000.0  -> DEC_TLM4K8
                baud in 1000.0..1300.0  -> DEC_TLM1K2
                baud == 0.0             -> DEC_TLM9K6   // le débit le plus courant
                else                    -> DEC_OTHER
            }
        }
        if (mode == MODE_APRS) return DEC_APRS
        return DEC_NONE
    }

    /** Version de la lecture de SatNOGS : une autre fait retélécharger les fréquences. */
    const val TX_VERSION = 4

    const val MAX_SATS = 64
    const val MAX_TX = 4
    const val HEADER = 16
    const val RECORD = 168

    val MODE_NAMES get() = listOf("FM", "APRS", "CW", L("Données"), L("Linéaire"), L("Autre"))

    /** Le poste reçoit de 108 à 660 MHz et émet sur 136-174 et 400-520 MHz. */
    fun receivable(hz: Long) = hz in 108_000_000L..660_000_000L
    fun transmittable(hz: Long) = hz in 136_000_000L..174_000_000L || hz in 400_000_000L..520_000_000L

    /** Champ « 12345-3 » d'un TLE : 0.12345e-3. */
    fun expField(f: String): Double {
        val s = f.trim()
        if (s.isEmpty()) return 0.0
        val neg = s.startsWith("-")
        val body = s.trimStart('+', '-')
        val k = body.indexOfAny(charArrayOf('-', '+'), 1)
        if (k < 0) return 0.0
        val m = ("0." + body.substring(0, k)).toDoubleOrNull() ?: return 0.0
        val e = body.substring(k).toIntOrNull() ?: return 0.0
        val v = m * Math.pow(10.0, e.toDouble())
        return if (neg) -v else v
    }

    /**
     * Le numéro du catalogue d'un champ de TLE, Alpha-5 compris (« A0741 » =
     * 100741, I et O sautées), null quand le champ est illisible.
     */
    fun noradOf(field: String): Int? {
        val s = field.trim()
        if (s.isEmpty()) return null
        if (s[0].isDigit()) return s.toIntOrNull()
        val k = "ABCDEFGHJKLMNPQRSTUVWXYZ".indexOf(s[0].uppercaseChar())
        if (k < 0) return null
        val rest = s.substring(1).toIntOrNull() ?: return null
        if (rest < 0) return null
        return (k + 10) * 10000 + rest
    }

    private fun checksumOk(l: String): Boolean {
        if (l.length < 69) return false
        var sum = 0
        for (i in 0 until 68) {
            val c = l[i]
            if (c.isDigit()) sum += c - '0' else if (c == '-') sum += 1
        }
        return (sum % 10) == (l[68] - '0')
    }

    /**
     * Les éléments de toutes les sources réunis : pour chaque satellite, le
     * jeu le plus récent, sous le nom que donne la première source qui le
     * connaît (les listes sont données de la plus sûre à la moins sûre) ; et
     * les noms de l'AMSAT (désignations OSCAR).
     */
    fun merge(lists: List<List<Tle>>, amsat: List<Tle>): Pair<List<Tle>, Map<Int, String>> {
        val best = LinkedHashMap<Int, Tle>()
        for (l in lists) for (t in l) {
            val cur = best[t.norad]
            if (cur == null) best[t.norad] = t
            else if (runCatching { t.epoch > cur.epoch }.getOrDefault(false))
                best[t.norad] = t.copy(name = cur.name)
        }
        return best.values.toList() to amsat.associate { it.norad to it.name }
    }

    /** Un fichier de TLE (CelesTrak, AMSAT) : trois lignes par satellite. */
    fun parseTle(text: String): List<Tle> {
        val lines = text.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }
        val out = ArrayList<Tle>()
        var i = 0
        while (i + 2 < lines.size) {
            val n = lines[i]; val l1 = lines[i + 1]; val l2 = lines[i + 2]
            if (l1.startsWith("1 ") && l2.startsWith("2 ") && checksumOk(l1) && checksumOk(l2) &&
                l1.substring(2, 7) == l2.substring(2, 7)) {
                val id = noradOf(l1.substring(2, 7))
                if (id != null && runCatching { Tle(n, id, l1, l2).meanMotion }.isSuccess)
                    out += Tle(n.trim(), id, l1, l2)
                i += 3
            } else i++
        }
        return out
    }

    /**
     * Les éléments de SatNOGS (api/tle, JSON) : le satellite est pris sous le
     * numéro de ses deux lignes et non sous celui de la base, provisoire
     * (9xxxx) tant que l'objet n'est pas identifié. La correspondance rendue,
     * numéro provisoire vers numéro du catalogue, sert à retrouver ses
     * fréquences, que la base range sous le numéro provisoire.
     */
    fun parseSatnogsTle(json: String, names: Map<Int, String> = emptyMap()):
        Pair<List<Tle>, Map<Int, Int>> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList<Tle>() to emptyMap()
        val out = ArrayList<Tle>()
        val alias = HashMap<Int, Int>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val l1 = o.optString("tle1").trimEnd()
            val l2 = o.optString("tle2").trimEnd()
            if (!l1.startsWith("1 ") || !l2.startsWith("2 ")) continue
            if (!checksumOk(l1) || !checksumOk(l2)) continue
            if (l1.substring(2, 7) != l2.substring(2, 7)) continue
            val id = noradOf(l1.substring(2, 7)) ?: continue
            val db = o.optInt("norad_cat_id", 0)
            val nm = names[db] ?: names[id] ?: o.optString("tle0").removePrefix("0 ").trim()
            if (nm.isEmpty()) continue
            if (runCatching { Tle(nm, id, l1, l2).meanMotion }.isFailure) continue
            out += Tle(nm.take(32), id, l1, l2)
            if ((db != 0) && (db != id)) alias[db] = id
        }
        return out to alias
    }

    /** Un indicatif (RS90S) ou une désignation OSCAR (SO-50). */
    private val CALL_RE = Regex("[A-Z]{1,2}\\d{1,2}[A-Z]{1,3}|[A-Z]{1,3}-\\d{1,3}")

    /**
     * Les noms de SatNOGS (api/satellites) : le nom, et l'indicatif ou la
     * désignation OSCAR de ses autres noms, « Luca (RS90S) ». Les éléments de
     * api/tle n'en portent pas toujours un (« OBJECT AR » pour Luca).
     */
    fun parseSatnogsNames(json: String): Map<Int, String> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyMap()
        val out = HashMap<Int, String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optInt("norad_cat_id", 0)
            if (id == 0) continue
            val name = o.optString("name").trim()
            if (name.isEmpty()) continue
            val alt = o.optString("names").split(',').map { it.trim() }
                .firstOrNull { CALL_RE.matchEntire(it) != null && !name.equals(it, true) }
            out[id] = if (alt != null) "$name ($alt)" else name
        }
        return out
    }

    /**
     * Les satellites dont SatNOGS donne au moins un émetteur du service
     * amateur : de quoi écarter de sa base les satellites qui ne nous
     * regardent pas (météo, observation, étages de lanceur).
     */
    fun amateurIds(json: String, alias: Map<Int, Int> = emptyMap()): Set<Int> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptySet()
        val out = HashSet<Int>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("service") != "Amateur") continue
            val id = o.optInt("norad_cat_id", 0)
            if (id != 0) out += alias[id] ?: id
        }
        return out
    }

    /**
     * Nom court : la désignation OSCAR entre parenthèses quand il y en a une
     * (« SAUDISAT 1C (SO-50) » → « SO-50 »), « ISS » pour la station.
     */
    fun shortName(name: String, norad: Int): String {
        if (norad == 25544) return "ISS"
        val par = Regex("\\(([A-Z]{1,3}-\\d{1,3})\\)").find(name)?.groupValues?.get(1)
        val s = par ?: name.substringBefore(" (").trim()
        return s.take(16)
    }

    private val CTCSS_RE = Regex("(?:CTCSS|PL|tone)\\s*:?\\s*(\\d{2,3}(?:[.,]\\d)?)\\s*(?:Hz)?", RegexOption.IGNORE_CASE)

    /** Tons de montée que la description de SatNOGS ne donne pas. */
    private val KNOWN_TONES = mapOf(43678 to 1413)      // PO-101 (Diwata-2) : 141,3 Hz

    fun ctcssOf(description: String): Int {
        val m = CTCSS_RE.find(description) ?: return 0
        val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0
        return if (v in 60.0..260.0) (v * 10 + 0.5).toInt() else 0
    }

    private fun bandCode(desc: String): String =
        Regex("Mode\\s+([A-Z](?:/[A-Z])?)\\b").find(desc)?.groupValues?.get(1) ?: ""

    /** Un émetteur de SatNOGS, ou null s'il n'intéresse pas le poste. */
    fun txOf(o: JSONObject): SatTx? {
        if (!o.optBoolean("alive", false) || o.optString("status") != "active") return null
        val down = if (o.isNull("downlink_low")) 0L else o.optLong("downlink_low")
        if (!receivable(down)) return null
        val desc0 = o.optString("description")
        // les canaux de l'équipage de l'ISS (contacts ARISS planifiés) : écoute seule
        val crew = desc0.contains("crew", true)
        val up = if (o.isNull("uplink_low") || crew) 0L else o.optLong("uplink_low")
        val modeTxt = if (o.isNull("mode")) "" else o.optString("mode")
        val desc = o.optString("description")
        val baud = if (o.isNull("baud")) 0.0 else o.optDouble("baud", 0.0)
        val mode = when {
            modeTxt == "FM" || modeTxt == "FMN" || modeTxt == "SSTV" -> MODE_FM
            modeTxt.startsWith("AFSK") && (baud == 0.0 || baud == 1200.0) -> MODE_APRS
            modeTxt == "CW" -> MODE_CW
            modeTxt == "USB" || modeTxt == "LSB" || o.optString("type") == "Transponder" -> MODE_LINEAR
            modeTxt.isEmpty() -> MODE_OTHER
            else -> MODE_DATA
        }
        val band = bandCode(desc)
        val kind = when {
            modeTxt == "SSTV" -> "SSTV"
            mode == MODE_FM && up != 0L -> "relais"
            crew -> "equipage"
            mode == MODE_FM -> "voix"
            mode == MODE_APRS && (desc.contains("APRS", true) || up != 0L) -> "APRS"
            mode == MODE_APRS -> "TLM 1k2"
            mode == MODE_CW -> "balise"
            mode == MODE_LINEAR -> "transp."
            baud >= 1000.0 -> "TLM %dk%d".format((baud / 1000).toInt(), ((baud % 1000) / 100).toInt())
            else -> "TLM"
        }
        val label = (if (band.isNotEmpty()) "$band $kind" else kind).take(11)
        return SatTx(down, up, ctcssOf(desc), mode, modeTxt == "FMN", label,
                     decOf(mode, kind, desc, modeTxt, baud))
    }

    /** L'ordre de préférence pour le poste : ce qu'il peut faire d'abord. */
    private fun rank(t: SatTx): Int = when {
        t.mode == MODE_FM && t.upHz != 0L && transmittable(t.upHz) -> 0
        t.mode == MODE_APRS && t.upHz != 0L && transmittable(t.upHz) -> 1
        t.mode == MODE_FM -> 2
        t.mode == MODE_APRS -> 3
        t.mode == MODE_CW -> 4
        t.mode == MODE_DATA -> 5
        else -> 6
    }

    /**
     * La réponse de SatNOGS (tous les émetteurs vivants) : pour chaque
     * satellite de [ids], ou pour tous quand [ids] est null, ses émetteurs
     * reçus par le poste, du plus utile au moins utile, sans doublon. [alias]
     * ramène un numéro provisoire de la base au numéro du catalogue.
     */
    fun parseSatnogs(json: String, ids: Set<Int>?, alias: Map<Int, Int> = emptyMap()):
        Map<Int, List<SatTx>> {
        val arr = JSONArray(json)
        val out = HashMap<Int, MutableList<SatTx>>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id0 = o.optInt("norad_cat_id", -1)
            val id = alias[id0] ?: id0
            if (id < 0) continue
            if ((ids != null) && (id !in ids)) continue
            var t = txOf(o) ?: continue
            if (t.ctcss == 0 && t.upHz != 0L) KNOWN_TONES[id]?.let { t = t.copy(ctcss = it) }
            val l = out.getOrPut(id) { ArrayList() }
            /* même fréquence, même mode : un seul émetteur, mais celui que le
             * poste sait décoder l'emporte -- un satellite qui annonce du
             * GMSK 2k4 et du 9k6 sur la même descente donne le 9k6 (19/12) */
            val j = l.indexOfFirst { it.downHz == t.downHz && it.upHz == t.upHz && it.mode == t.mode }
            if (j < 0) l += t
            else if (decodable(t.dec) && !decodable(l[j].dec)) l[j] = t
        }
        return out.mapValues { (_, l) -> l.sortedBy { rank(it) } }
    }

    /** Clé du fichier des fréquences qui garde les satellites amateurs. */
    const val AM_KEY = "#am"

    fun txsToJson(m: Map<Int, List<SatTx>>, amateur: Set<Int> = emptySet()): String {
        val o = JSONObject()
        for ((k, l) in m) o.put(k.toString(), JSONArray().apply { l.forEach { put(it.toJson()) } })
        if (amateur.isNotEmpty()) o.put(AM_KEY, JSONArray().apply { amateur.forEach { put(it) } })
        return o.toString()
    }

    /** Les satellites amateurs gardés dans le fichier des fréquences. */
    fun amFromJson(s: String): Set<Int> {
        val o = runCatching { JSONObject(s) }.getOrNull() ?: return emptySet()
        val a = o.optJSONArray(AM_KEY) ?: return emptySet()
        return (0 until a.length()).map { a.optInt(it) }.filter { it > 0 }.toSet()
    }

    fun txsFromJson(s: String): Map<Int, List<SatTx>> {
        val o = runCatching { JSONObject(s) }.getOrNull() ?: return emptyMap()
        val out = HashMap<Int, List<SatTx>>()
        for (k in o.keys()) {
            val a = o.optJSONArray(k) ?: continue
            val id = k.toIntOrNull() ?: continue
            out[id] = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(SatTx::fromJson) }
        }
        return out
    }

    /** Choisi d'office : un relais FM ou un digipeater APRS que le poste peut contacter. */
    fun workable(txs: List<SatTx>): Boolean =
        txs.any { (it.mode == MODE_FM || it.mode == MODE_APRS) && it.upHz != 0L && transmittable(it.upHz) }

    /** Vrai quand le poste a un décodeur pour cet émetteur. */
    fun decodable(dec: Int) = (dec != DEC_NONE) && (dec != DEC_OTHER)

    /** Le genre d'un émetteur, pour en garder un de chaque. */
    private fun genreOf(t: SatTx): Int = when {
        t.dec == DEC_SSTV   -> 2
        t.dec == DEC_APRS   -> 1
        t.mode == MODE_FM   -> 0
        /* une balise de télémétrie que le poste sait lire vaut mieux qu'un
         * émetteur qu'il ne peut que recevoir en bruit */
        t.dec == DEC_TLM9K6 || t.dec == DEC_TLM4K8 || t.dec == DEC_TLM1K2 -> 3
        t.mode == MODE_DATA -> 4
        else                -> 5
    }

    /**
     * Ce qui part au poste pour un satellite : quatre émetteurs au plus, un
     * de chaque genre d'abord (voix ou relais FM, APRS, SSTV, télémétrie),
     * pour que le poste ait de quoi changer de décodeur, puis les suivants
     * par ordre d'utilité. L'ordre de la liste est gardé : le poste accorde
     * le premier émetteur qu'il peut recevoir.
     */
    fun pick(satnogs: List<SatTx>): List<SatTx> {
        if (satnogs.size <= MAX_TX) return satnogs
        val keep = LinkedHashSet<Int>()
        for (g in 0..5) {
            if (keep.size >= MAX_TX) break
            satnogs.indices.firstOrNull { genreOf(satnogs[it]) == g }?.let { keep += it }
        }
        for (i in satnogs.indices) {
            if (keep.size >= MAX_TX) break
            keep += i
        }
        return keep.sorted().map { satnogs[it] }
    }

    /** La table pour le poste (core/sattable.h). */
    fun build(entries: List<SatEntry>, made: Long): ByteArray {
        val sel = entries.filter { it.selected && it.txs.isNotEmpty() }.take(MAX_SATS)
        val b = ByteBuffer.allocate(HEADER + sel.size * RECORD).order(ByteOrder.LITTLE_ENDIAN)
        b.put("SATS".toByteArray(Charsets.US_ASCII))
        b.put(1)
        b.put(sel.size.toByte())
        b.putShort(RECORD.toShort())
        b.putInt(made.toInt())
        b.putInt(0)
        for (e in sel) {
            val at = b.position()
            val name = e.short.toByteArray(Charsets.ISO_8859_1).copyOf(16)
            b.put(name)
            b.putInt(e.norad)
            b.putInt(0)
            val t = e.tle
            b.putDouble(t.epoch)
            b.putDouble(t.meanMotion)
            b.putFloat(t.inclination.toFloat())
            b.putFloat(t.raan.toFloat())
            b.putFloat(t.eccentricity.toFloat())
            b.putFloat(t.argPerigee.toFloat())
            b.putFloat(t.meanAnomaly.toFloat())
            b.putFloat(t.bstar.toFloat())
            val txs = e.txs.take(MAX_TX)
            b.put(txs.size.toByte())
            b.put(ByteArray(7))
            for (k in 0 until MAX_TX) {
                val x = txs.getOrNull(k)
                if (x == null) { b.put(ByteArray(24)); continue }
                b.putInt(x.downHz.toInt())
                b.putInt(x.upHz.toInt())
                b.putShort(x.ctcss.toShort())
                b.put(x.mode.toByte())
                b.put((((if (x.narrow) FLAG_NARROW else 0)) or
                       ((x.dec and 0x07) shl FLAG_DEC_SHIFT)).toByte())
                b.put(x.label.toByteArray(Charsets.ISO_8859_1).copyOf(12))
            }
            check(b.position() - at == RECORD)
        }
        return b.array()
    }
}
