package fr.f4dvk.rd55sstv

import fr.f4dvk.rd55sstv.link.Proto
import fr.f4dvk.rd55sstv.sat.SatData
import fr.f4dvk.rd55sstv.sat.SatEntry
import fr.f4dvk.rd55sstv.sat.SatTx
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate

/** Les satellites : lecture des TLE et de SatNOGS, table du poste (core/sattable.h). */
class SatDataTest {
    private val tleText = """
OSCAR 7 (AO-7)          
1 07530U 74089B   26340.52923763 -.00000030  00000+0  10235-3 0  9992
2 07530 101.9855 355.5406 0012327 161.5768   4.9073 12.53700915382114
ISS (ZARYA)             
1 25544U 98067A   26340.87495859  .00009517  00000+0  17591-3 0  9997
2 25544  51.6298 165.4565 0007368 102.6523 257.5290 15.49758380598527
SAUDISAT 1C (SO-50)     
1 27607U 02058C   26338.94303169  .00001003  00000+0  13563-3 0  9998
2 27607  64.5525 320.5445 0066259 230.7916 128.7296 14.83382634289781
DIWATA-2B               
1 43678U 18084H   26340.92604372  .00003071  00000+0  24534-3 0  9998
2 43678  98.1190 184.7439 0011147 324.6898  35.3586 15.01023307442123
BROKEN
1 99999U 98067A   26340.87495859  .00009517  00000+0  17591-3 0  9990
2 99999  51.6298 165.4565 0007368 102.6523 257.5290 15.49758380598527
""".trimIndent()

    @Test
    fun tle() {
        val l = SatData.parseTle(tleText)
        assertEquals(listOf(7530, 25544, 27607, 43678), l.map { it.norad })    // checksum faux : écarté
        val iss = l[1]
        val day0 = LocalDate.of(2026, 1, 1).toEpochDay()
        assertEquals((day0 + 339.87495859) * 86400.0, iss.epoch, 1e-3)
        assertEquals(0.17591e-3, iss.bstar, 1e-12)
        assertEquals(51.6298, iss.inclination, 1e-9)
        assertEquals(0.0007368, iss.eccentricity, 1e-12)
        assertEquals(15.49758380, iss.meanMotion, 1e-8)
        assertEquals(-3.0e-6, SatData.expField("-30000-5"), 1e-15)
        assertEquals(0.0, SatData.expField(" 00000+0"), 0.0)
    }

    @Test
    fun merge() {
        // l'AMSAT (fin de ligne Windows, « 00000-0 ») : ISS plus ancienne, PO-101 plus ancienne,
        // un satellite qu'elle est seule à donner
        val amsat = "ISS\r\n" +
            "1 25544U 98067A   26340.68150793  .00008806  00000-0  16342-3 0  9995\r\n" +
            "2 25544  51.6301 166.4151 0007316 101.7920 258.3889 15.49753518598495\r\n" +
            "PO-101\r\n" +
            "1 43678U 18084H   26340.79271929  .00002963  00000-0  23687-3 0  9999\r\n" +
            "2 43678  98.1190 184.6045 0011157 325.2020  34.8472 15.01022136442105\r\n" +
            "AO-07\r\n" +
            "1 07530U 74089B   26340.52923763 -.00000030  00000-0  10235-3 0  9993\r\n" +
            "2 07530 101.9855 355.5406 0012328 161.5768   4.9073 12.53700915382115\r\n"
        val a = SatData.parseTle(amsat)
        assertEquals(listOf(25544, 43678, 7530), a.map { it.norad })
        val c = SatData.parseTle(tleText).filter { it.norad != 7530 }
        val (m, names) = SatData.merge(listOf(c, a), a)
        assertEquals(setOf(25544, 27607, 43678, 7530), m.map { it.norad }.toSet())
        assertEquals("ISS (ZARYA)", m.first { it.norad == 25544 }.name)       // CelesTrak, plus récent
        assertEquals("PO-101", names[43678])
        assertEquals("PO-101", SatData.shortName(names[43678]!!, 43678))
        assertEquals("UmKA 1", SatData.shortName("UmKA 1 (RS40S)", 1))
    }

    @Test
    fun names() {
        assertEquals("ISS", SatData.shortName("ISS (ZARYA)", 25544))
        assertEquals("SO-50", SatData.shortName("SAUDISAT 1C (SO-50)", 27607))
        assertEquals("AO-7", SatData.shortName("OSCAR 7 (AO-7)", 7530))
        assertEquals("DIWATA-2B", SatData.shortName("DIWATA-2B", 43678))
    }

    @Test
    fun satnogs() {
        assertEquals(670, SatData.ctcssOf("Mode V/U FM - Voice Repeater CTCSS 67.0 Hz"))
        assertEquals(0, SatData.ctcssOf("Mode U/V FM Voice (no CTCSS any longer)"))
        val json = """[
 {"norad_cat_id":25544,"alive":true,"status":"active","mode":"FM","type":"Transceiver","description":"Mode V/U FM - Voice Repeater CTCSS 67.0 Hz","uplink_low":145990000,"downlink_low":437800000,"baud":null},
 {"norad_cat_id":25544,"alive":true,"status":"active","mode":"AFSK","type":"Transceiver","description":"Mode V APRS","uplink_low":145825000,"downlink_low":145825000,"baud":1200.0},
 {"norad_cat_id":25544,"alive":true,"status":"active","mode":"QPSK","type":"Transmitter","description":"ISS CCSDS","uplink_low":null,"downlink_low":2265000000,"baud":null},
 {"norad_cat_id":25544,"alive":false,"status":"active","mode":"FM","type":"Transmitter","description":"dead","uplink_low":null,"downlink_low":145800000,"baud":null},
 {"norad_cat_id":43678,"alive":true,"status":"active","mode":"FM","type":"Transceiver","description":"FM VOICE","uplink_low":437500000,"downlink_low":145900000,"baud":null},
 {"norad_cat_id":43678,"alive":true,"status":"active","mode":"CW","type":"Transmitter","description":"CW Beacon","uplink_low":null,"downlink_low":145900000,"baud":null},
 {"norad_cat_id":11111,"alive":true,"status":"active","mode":"FM","type":"Transmitter","description":"x","uplink_low":null,"downlink_low":145900000,"baud":null}
]"""
        val m = SatData.parseSatnogs(json, setOf(25544, 43678))
        assertEquals(setOf(25544, 43678), m.keys)
        val iss = m[25544]!!
        assertEquals(2, iss.size)                               // 2,2 GHz et l'émetteur mort écartés
        assertEquals(SatTx(437800000, 145990000, 670, SatData.MODE_FM, false, "V/U relais"), iss[0])
        assertEquals(SatData.MODE_APRS, iss[1].mode)
        assertEquals("V APRS", iss[1].label)
        assertEquals(1413, m[43678]!![0].ctcss)                 // PO-101 : ton connu
        assertTrue(SatData.workable(iss))
        assertNull(SatData.txOf(JSONObject("""{"alive":true,"status":"active","mode":"FM","downlink_low":null}""")))
    }

    /**
     * La base SatNOGS : ses éléments (api/tle), ses noms (api/satellites) et
     * ses satellites amateurs. LUCA (RS90S, 67287), lancée fin 2025, n'est ni
     * dans le groupe amateur de CelesTrak ni chez l'AMSAT : c'est elle que
     * cette source sert à trouver (utilisateur, 2026-12-19).
     */
    @Test
    fun satnogsSource() {
        val names = SatData.parseSatnogsNames("""[
 {"norad_cat_id":67287,"name":"Luca","names":"Luča, RS90S","status":"in orbit"},
 {"norad_cat_id":25544,"name":"ISS","names":"ZARYA, International Space Station","status":"in orbit"},
 {"norad_cat_id":98875,"name":"Cute Sat","names":"","status":"in orbit"},
 {"norad_cat_id":0,"name":"sans numero","names":""}
]""")
        assertEquals("Luca (RS90S)", names[67287])
        assertEquals("ISS", names[25544])                       // aucun autre nom n'est un indicatif
        assertEquals("Cute Sat", names[98875])
        assertEquals(3, names.size)

        // api/tle : LUCA sous son vrai numéro, un satellite sous un numéro
        // provisoire (98875, ses lignes disent 60235) et un jeu abîmé
        val tleJson = """[
 {"tle0":"0 OBJECT AR","norad_cat_id":67287,
  "tle1":"1 67287U 25313AR  26352.64931993  .00004132  00000+0  15685-3 0  9993",
  "tle2":"2 67287  97.3769  65.3993 0010245  68.7189 291.5143 15.27351549 54106"},
 {"tle0":"0 OBJECT A","norad_cat_id":98875,
  "tle1":"1 60235U 24128A   26340.87495859  .00009517  00000+0  17591-3 0  9990",
  "tle2":"2 60235  51.6298 165.4565 0007368 102.6523 257.5290 15.49758380598523"},
 {"tle0":"0 CASSE","norad_cat_id":44444,
  "tle1":"1 44444U 98067A   26340.87495859  .00009517  00000+0  17591-3 0  9990",
  "tle2":"2 44444  51.6298 165.4565 0007368 102.6523 257.5290 15.49758380598527"}
]"""
        val (sn, alias) = SatData.parseSatnogsTle(tleJson, names)
        assertEquals(listOf(67287, 60235), sn.map { it.norad })  // checksum faux : écarté
        assertEquals("Luca (RS90S)", sn[0].name)                 // api/tle ne nomme pas LUCA
        assertEquals("Cute Sat", sn[1].name)
        assertEquals(mapOf(98875 to 60235), alias)               // numéro provisoire -> catalogue

        // les fréquences, rangées sous le numéro provisoire, reviennent au bon
        // satellite ; le service dit lesquels sont amateurs
        val txJson = """[
 {"norad_cat_id":67287,"alive":true,"status":"active","mode":"SSTV","type":"Transmitter","service":"Amateur","description":"Mode U Robot 36 SSTV","uplink_low":null,"downlink_low":437180000,"baud":null},
 {"norad_cat_id":98875,"alive":true,"status":"active","mode":"GMSK","type":"Transmitter","service":"Amateur","description":"9k6 GMSK","uplink_low":null,"downlink_low":435500000,"baud":9600.0},
 {"norad_cat_id":40069,"alive":true,"status":"active","mode":"LRPT","type":"Transmitter","service":"Meteorological","description":"LRPT","uplink_low":null,"downlink_low":137100000,"baud":72000.0}
]"""
        val am = SatData.amateurIds(txJson, alias)
        assertEquals(setOf(67287, 60235), am)                    // la météo reste dehors
        val all = SatData.parseSatnogs(txJson, null, alias)
        assertEquals(setOf(67287, 60235, 40069), all.keys)       // sans filtre : tout ce qui est reçu
        assertEquals(437180000L, all[67287]!![0].downHz)
        assertEquals("U SSTV", all[67287]!![0].label)
        val keep = SatData.parseSatnogs(txJson, am, alias)
        assertEquals(setOf(67287, 60235), keep.keys)
        assertEquals(am, SatData.amFromJson(SatData.txsToJson(all, am)))
        assertEquals(all.keys, SatData.txsFromJson(SatData.txsToJson(all, am)).keys)

        // réunion des sources : LUCA arrive par SatNOGS
        val (m, _) = SatData.merge(listOf(SatData.parseTle(tleText), sn.filter { it.norad in am }),
            emptyList())
        assertTrue(m.any { it.norad == 67287 })
        assertEquals("Luca", SatData.shortName(m.first { it.norad == 67287 }.name, 67287))

        // Alpha-5 : les numéros au-dessus de 99999 dans les TLE
        assertEquals(100741, SatData.noradOf("A0741"))
        assertEquals(148493, SatData.noradOf("E8493"))
        assertEquals(25544, SatData.noradOf("25544"))
        assertNull(SatData.noradOf("I0001"))                     // I et O ne servent pas
        assertNull(SatData.noradOf(""))
    }

    /**
     * Le décodeur conseillé par émetteur (utilisateur, 2026-12-19 : basculer
     * sur SSTV ou la télémétrie depuis l'écran satellite) : déduit de
     * SatNOGS, rangé dans les bits 3:1 des drapeaux de la table, que le poste
     * d'aujourd'hui laisse de côté ; et le choix des quatre émetteurs, qui
     * garde un genre de chaque.
     */
    @Test
    fun decoders() {
        // LUCA : deux télémétries GMSK et une SSTV, rien d'autre
        val luca = """[
 {"norad_cat_id":67287,"alive":true,"status":"active","mode":"GMSK","type":"Transmitter","service":"Amateur","description":"2k4 GMSK USP","uplink_low":null,"downlink_low":437180000,"baud":2400.0},
 {"norad_cat_id":67287,"alive":true,"status":"active","mode":"GMSK","type":"Transmitter","service":"Amateur","description":"9k6 GMSK USP","uplink_low":null,"downlink_low":437180000,"baud":9600.0},
 {"norad_cat_id":67287,"alive":true,"status":"active","mode":"SSTV","type":"Transmitter","service":"Amateur","description":"Mode U Robot 36 SSTV","uplink_low":null,"downlink_low":437180000,"baud":null}
]"""
        val m = SatData.parseSatnogs(luca, null)[67287]!!
        assertEquals(2, m.size)                                  // les deux GMSK : même fréquence, même genre
        assertEquals(SatData.DEC_SSTV, m[0].dec)                 // la SSTV passe devant
        assertEquals(SatData.MODE_FM, m[0].mode)                 // le poste l'écoute en FM
        // GMSK : le 9k6 que le poste sait lire remplace le 2k4 (19/12/2026)
        assertEquals(SatData.DEC_TLM9K6, m[1].dec)
        assertEquals("U SSTV", m[0].label)

        // déduction et reprise des fréquences enregistrées avant le champ
        assertEquals(SatData.DEC_APRS, SatData.decOf(SatData.MODE_APRS, "V TLM 1k2", ""))
        assertEquals(SatData.DEC_CW, SatData.decOf(SatData.MODE_CW, "U balise", ""))
        assertEquals(SatData.DEC_SSTV, SatData.decOf(SatData.MODE_FM, "U voix", "Mode U SSTV"))
        assertEquals(SatData.DEC_NONE, SatData.decOf(SatData.MODE_FM, "V/U relais", "FM repeater"))

        // les modes de télémétrie, d'après le mode et le débit de SatNOGS
        assertEquals(SatData.DEC_TLM9K6, SatData.decOf(SatData.MODE_DATA, "U TLM 9k6", "", "FSK", 9600.0))
        assertEquals(SatData.DEC_TLM9K6, SatData.decOf(SatData.MODE_DATA, "U TLM", "", "GMSK", 9600.0))
        assertEquals(SatData.DEC_TLM4K8, SatData.decOf(SatData.MODE_DATA, "U TLM 4k8", "", "GFSK", 4800.0))
        assertEquals(SatData.DEC_TLM1K2, SatData.decOf(SatData.MODE_DATA, "U TLM 1k2", "", "FSK", 1200.0))
        assertEquals(SatData.DEC_APRS, SatData.decOf(SatData.MODE_APRS, "V APRS", "", "AFSK", 1200.0))
        // hors de portée du poste : la BLU, la bande ou la mise en forme manquent
        assertEquals(SatData.DEC_OTHER, SatData.decOf(SatData.MODE_DATA, "U TLM", "", "BPSK", 1200.0))
        assertEquals(SatData.DEC_OTHER, SatData.decOf(SatData.MODE_DATA, "U TLM", "", "GMSK", 2400.0))
        assertEquals(SatData.DEC_OTHER, SatData.decOf(SatData.MODE_DATA, "U TLM", "", "LoRa", 0.0))
        assertEquals(SatData.DEC_OTHER, SatData.decOf(SatData.MODE_DATA, "U TLM", "", "DUV", 200.0))
        assertEquals(SatData.DEC_CW, SatData.decOf(SatData.MODE_CW, "U balise", "", "CW", 0.0))
        val old = JSONObject("""{"d":145825000,"u":145825000,"c":0,"m":1,"n":false,"l":"V APRS"}""")
        assertEquals(SatData.DEC_APRS, SatTx.fromJson(old).dec)
        val round = SatTx.fromJson(JSONObject(SatTx(437180000, 0, 0, SatData.MODE_FM, false,
            "U SSTV", SatData.DEC_SSTV).toJson().toString()))
        assertEquals(SatData.DEC_SSTV, round.dec)

        // quatre places, cinq émetteurs : un de chaque genre, dans l'ordre
        val many = listOf(
            SatTx(437800000, 145990000, 670, SatData.MODE_FM, false, "V/U relais"),
            SatTx(145825000, 145825000, 0, SatData.MODE_APRS, false, "V APRS", SatData.DEC_APRS),
            SatTx(145800000, 0, 0, SatData.MODE_FM, false, "V SSTV", SatData.DEC_SSTV),
            SatTx(437550000, 0, 0, SatData.MODE_DATA, false, "U TLM 9k6"),
            SatTx(437025000, 0, 0, SatData.MODE_CW, false, "U balise", SatData.DEC_CW))
        val p = SatData.pick(many)
        assertEquals(4, p.size)
        assertEquals(listOf("V/U relais", "V APRS", "V SSTV", "U TLM 9k6"), p.map { it.label })
        assertEquals(many.take(4), SatData.pick(many.take(4)))   // quatre ou moins : rien à choisir

        // les drapeaux de la table : bit 0 le canal étroit, bits 3:1 le décodeur
        val tles = SatData.parseTle(tleText)
        val e = tles.filter { it.norad == 25544 }.map { t ->
            SatEntry(t, "ISS", p, p, false, true)
        }
        val b = SatData.build(e, 0)
        val at = SatData.HEADER + 72
        assertEquals(0, b[at + 11].toInt())                                  // relais : aucun
        assertEquals(SatData.DEC_APRS shl 1, b[at + 24 + 11].toInt())        // APRS
        assertEquals(SatData.DEC_SSTV shl 1, b[at + 48 + 11].toInt())        // SSTV
        val narrow = SatData.build(listOf(SatEntry(tles[1], "ISS",
            listOf(SatTx(145800000, 0, 0, SatData.MODE_FM, true, "V SSTV", SatData.DEC_SSTV)),
            listOf(SatTx(145800000, 0, 0, SatData.MODE_FM, true, "V SSTV", SatData.DEC_SSTV)),
            false, true)), 0)
        assertEquals(SatData.FLAG_NARROW or (SatData.DEC_SSTV shl 1), narrow[at + 11].toInt())
    }

    @Test
    fun table() {
        val tles = SatData.parseTle(tleText)
        val txs = mapOf(
            25544 to listOf(SatTx(437800000, 145990000, 670, SatData.MODE_FM, false, "V/U relais"),
                            SatTx(145825000, 145825000, 0, SatData.MODE_APRS, false, "V APRS")),
            27607 to listOf(SatTx(436795000, 145850000, 670, SatData.MODE_FM, false, "V/U relais")),
            43678 to listOf(SatTx(145900000, 437500000, 1413, SatData.MODE_FM, true, "U/V relais")),
            7530 to emptyList())
        val entries = tles.map { t ->
            SatEntry(t, SatData.shortName(t.name, t.norad), txs[t.norad]!!, txs[t.norad]!!, false, true)
        }
        val made = 1796600000L
        val b = SatData.build(entries, made)
        assertEquals(SatData.HEADER + 3 * SatData.RECORD, b.size)          // AO-7 sans fréquence : pas envoyé
        val r = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("SATS", String(b, 0, 4))
        assertEquals(1, b[4].toInt()); assertEquals(3, b[5].toInt())
        assertEquals(SatData.RECORD, r.getShort(6).toInt())
        assertEquals(made.toInt(), r.getInt(8))
        val iss = SatData.HEADER
        assertEquals("ISS", String(b, iss, 3)); assertEquals(0, b[iss + 3].toInt())
        assertEquals(25544, r.getInt(iss + 16))
        assertEquals(tles[1].epoch, r.getDouble(iss + 24), 0.0)
        assertEquals(15.4975838, r.getDouble(iss + 32), 1e-12)
        assertEquals(51.6298f, r.getFloat(iss + 40), 1e-5f)
        assertEquals(2, b[iss + 64].toInt())
        assertEquals(437800000, r.getInt(iss + 72))
        assertEquals(145990000, r.getInt(iss + 76))
        assertEquals(670, r.getShort(iss + 80).toInt())
        assertEquals(SatData.MODE_APRS, b[iss + 72 + 24 + 10].toInt())
        val po = SatData.HEADER + 2 * SatData.RECORD
        assertEquals(1, b[po + 72 + 11].toInt())                            // 12,5 kHz
        // pour le banc du firmware : la table et sa somme de contrôle du lien
        System.getenv("SAT_TABLE_OUT")?.let { out ->
            File(out).writeBytes(b)
            File("$out.crc").writeText(Proto.pictureCrc(b).toString())
        }
    }
}

class PathPointsTest {
    private fun st(src: String, lat: Double, lon: Double, via: String = "", pos: Boolean = true,
                   dist: Long? = null, brg: Int? = null) =
        fr.f4dvk.rd55sstv.link.Station(src, pos, lat, lon, '/', '>', -1, -1, null, dist, brg, via, "", 0L)

    @org.junit.Test fun cheminComplet() {
        val a = st("F4XYZ-9 ", 48.0, 2.0, "F1ZRE-3,F5ZAB-2")
        val all = mapOf("a" to a, "b" to st("F1ZRE-3", 48.2, 2.2), "c" to st("f5zab-2 ", 48.4, 2.4))
        val p = pathPoints(a, all, 48.5 to 2.5)!!
        org.junit.Assert.assertEquals(listOf(48.0 to 2.0, 48.2 to 2.2, 48.4 to 2.4, 48.5 to 2.5), p)
    }
    @org.junit.Test fun relaisSansPosition() {
        val a = st("F4XYZ-9", 48.0, 2.0, "F1ZRE-3,F5ZAB-2")
        val all = mapOf("a" to a, "b" to st("F1ZRE-3", 48.2, 2.2), "c" to st("F5ZAB-2", 0.0, 0.0, pos = false))
        org.junit.Assert.assertNull(pathPoints(a, all, 48.5 to 2.5))
    }
    @org.junit.Test fun receptionParDistanceEtCap() {
        // station à 111,2 km plein nord du poste : le poste est 1 degré au sud
        val a = st("F4XYZ-9", 49.0, 2.0, "", dist = 111_195, brg = 0)
        val p = pathPoints(a, mapOf("a" to a), null)!!
        org.junit.Assert.assertEquals(2, p.size)
        org.junit.Assert.assertEquals(48.0, p[1].first, 0.01)
        org.junit.Assert.assertEquals(2.0, p[1].second, 0.01)
        org.junit.Assert.assertNull(pathPoints(st("X", 49.0, 2.0), mapOf(), null))
    }
}
