package fr.f4dvk.rd55sstv

import fr.f4dvk.rd55sstv.link.AcarsBlock
import fr.f4dvk.rd55sstv.link.DecEntry
import fr.f4dvk.rd55sstv.link.acarsGroups
import fr.f4dvk.rd55sstv.link.acarsJoin
import fr.f4dvk.rd55sstv.link.acarsMessage
import fr.f4dvk.rd55sstv.link.acmsHead
import fr.f4dvk.rd55sstv.link.acmsLayout
import fr.f4dvk.rd55sstv.link.acmsTitle
import fr.f4dvk.rd55sstv.link.parseAcarsBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AcarsTextTest {
    private fun b(key: Long, reg: String, no: String, at: Long, label: String = "H1") =
        AcarsBlock(key, reg, "PK0785", label, no, true, "t$key", at)

    @Test fun lectureDUnBloc() {
        val x = parseAcarsBlock(5, 1, "AP-BGK\tPK0785\tH1\tD47A\t#DFB73133 -02\tfin", 9)!!
        assertEquals("AP-BGK", x.reg); assertEquals("PK0785", x.flight); assertEquals("H1", x.label)
        assertEquals("D47A", x.msgno); assertTrue(x.more)
        assertEquals("#DFB73133 -02\tfin", x.text)          // le texte garde ses tabulations
        assertNull(parseAcarsBlock(5, 0, "AP-BGK\tPK0785\tH1", 9))
        val up = parseAcarsBlock(6, 2, "AP-BGK\t\t_d\t\t", 9)!!   // montant : ni vol ni numéro
        assertEquals("", up.msgno); assertEquals("", up.text); assertTrue(!up.more)
    }

    @Test fun blocsDUnMessageDansLOrdre() {
        val all = listOf(b(3, "AP-BGK", "D47C", 3000), b(1, "AP-BGK", "D47A", 1000),
            b(2, "AP-BGK", "D47B", 2000), b(4, "AP-BGK", "D48A", 4000),
            b(5, "F-GKXA", "D47A", 1500), b(6, "AP-BGK", "D47A", 1000, "Q0"),
            b(7, "AP-BGK", "D47D", 3000 + 700_000))
        assertEquals(listOf(1L, 2L, 3L), acarsMessage(all, all[2]).map { it.key })
        assertEquals(listOf(4L), acarsMessage(all, all[3]).map { it.key })
    }

    @Test fun blocRepeteOuSansNumero() {
        val a = b(1, "AP-BGK", "D47A", 1000); val again = b(9, "AP-BGK", "D47A", 5000)
        assertEquals(1, acarsMessage(listOf(a, again), a).size)       // répétition : une seule fois
        val solo = b(2, "AP-BGK", "", 1000)
        assertEquals(listOf(solo), acarsMessage(listOf(a, solo), solo))
    }

    private fun t(no: String, text: String) = AcarsBlock(1, "N804NW", "DL0267", "H1", no, true, text, 0)

    @Test fun rapportAirbusRecolleEtLu() {
        val msg = listOf(
            t("D47A", "#DFB191032400301011776245 R19/A33019,1,1 C1,.N804NW,27JAN02,15.09.36,LFPG,KJFK,DAL267 ,0000,007 C2,006,06.0 C3,-27.0,33943,0.819,111,2.34 C5,733"),
            t("D47B", "#DFB578,03020,00641 C6,733582,03020 REASON,PME TRENDING E1,XXX.XX,XXX.X"))
        val whole = acarsJoin(msg)
        assertTrue(whole.contains("C5,733578,03020"))                  // la valeur coupée est recollée
        assertEquals(1, Regex("#DFB").findAll(whole).count())
        val h = acmsHead(whole)!!
        assertEquals("19", h.report); assertEquals("A330", h.type); assertEquals("N804NW", h.reg)
        assertEquals("DAL267", h.flight); assertEquals("LFPG", h.from); assertEquals("KJFK", h.to)
        assertEquals("02", h.day); assertEquals("JAN", h.month); assertEquals("27", h.year)
        assertEquals("15:09:36", h.time); assertEquals("-27.0", h.tat); assertEquals("33943", h.altFt)
        assertEquals("0.819", h.mach); assertEquals("PME TRENDING", h.reason)
        val lines = acmsLayout(whole).split('\n')
        assertTrue(lines.any { it.startsWith("C1,.N804NW") }); assertTrue(lines.any { it == "REASON,PME TRENDING" })
        assertTrue(lines.any { it.startsWith("E1,") })
        assertTrue(lines.any { it.contains("DAL267 ,0000") })         // pas de coupure devant « ,0000 »
    }

    @Test fun autresTextesInchanges() {
        val a = t("D47A", "#DFB73133 -0227325965"); val b = t("D47B", "SUITE")
        assertEquals("#DFB73133 -0227325965\nSUITE", acarsJoin(listOf(a, b)))
        assertNull(acmsHead("#DFB73133 -0227325965")); assertNull(acmsHead("POSN38338W076584"))
        assertEquals("#CFB.1/WRN/WN27 C1 X", acmsLayout("#CFB.1/WRN/WN27 C1 X"))
    }

    @Test fun historiqueParMessage() {
        fun e(key: Long, at: Long) = DecEntry(7, 0, -90, 1, key, false, 0, 0, ' ', ' ', emptyList(), at)
        val blocks = listOf(b(1, "AP-BGK", "D47A", 1000), b(2, "AP-BGK", "D47B", 2000),
            b(3, "AP-BGK", "D47C", 3000), b(4, "F-GKXA", "M01A", 2500)).associateBy { it.key }
        // récentes en tête ; la 9 vient d'un firmware qui ne donne pas le texte entier
        val g = acarsGroups(listOf(e(3, 3000), e(4, 2500), e(2, 2000), e(9, 1500), e(1, 1000)), blocks)
        assertEquals(3, g.size)
        assertEquals(listOf(1L, 2L, 3L), g[0].blocks.map { it.key })
        assertEquals(3L, g[0].head.key); assertEquals(1L, g[0].info.key)   // heure du dernier, en-tête du premier
        assertEquals(listOf(4L), g[1].blocks.map { it.key })
        assertTrue(g[2].blocks.isEmpty()); assertEquals(9L, g[2].head.key)
    }

    @Test fun rapportA320() {
        val x = "#DFBA01/A32001,1,1/CCN112US,NOV30,231533,KSAT,KPHX,2252/C106,12345,3000/CEN270,33943,280,819,6500,250,C12345/EC1,2"
        val h = acmsHead(x)!!
        assertEquals("01", h.report); assertEquals("A320", h.type); assertEquals("N112US", h.reg)
        assertEquals("30", h.day); assertEquals("NOV", h.month); assertEquals("", h.year)
        assertEquals("23:15:33", h.time); assertEquals("KSAT", h.from); assertEquals("KPHX", h.to)
        assertEquals("2252", h.flight); assertEquals("-27.0", h.tat); assertEquals("33943", h.altFt)
        assertEquals("0.819", h.mach)
        assertEquals("croisière moteur", acmsTitle(h.type, h.report)); assertNull(acmsTitle("A330", "19"))
        val lines = acmsLayout(x).split('\n')
        assertEquals("#DFBA01/A32001,1,1", lines[0]); assertTrue(lines[1].startsWith("CCN112US"))
        assertTrue(lines.any { it.startsWith("CEN270") })
    }

    @Test fun rangeesGardeesParLePoste() {
        // le poste garde les retours à la ligne : le rapport s'affiche tel quel,
        // son en-tête se lit comme avant
        val x = "#DFB191032400301011776245 R19/A33019,1,1\nC1,.N804NW,27JAN02,15.09.36,LFPG,KJFK,DAL267 ,0000,007\nC3,-27.0,33943,0.819,111"
        assertEquals(x, acmsLayout(x))
        val h = acmsHead(x)!!
        assertEquals("N804NW", h.reg); assertEquals("LFPG", h.from); assertEquals("33943", h.altFt)
        val a = AcarsBlock(1, "F-X", "AF1", "H1", "D01A", true, "#DFBABC\n", 0)
        val b = AcarsBlock(2, "F-X", "AF1", "H1", "D01B", false, "#DFBDEF\n", 1)
        assertEquals("#DFBABC\nDEF", acarsJoin(listOf(a, b)))
    }
}
