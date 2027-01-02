package fr.f4dvk.rd55sstv

import fr.f4dvk.rd55sstv.link.DecEntry
import fr.f4dvk.rd55sstv.link.DecLine
import fr.f4dvk.rd55sstv.link.geoFrom
import fr.f4dvk.rd55sstv.link.geoTo
import fr.f4dvk.rd55sstv.link.keepGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepGeoTest {
    private fun e(geo: Boolean, brg: Int, dist: Long) =
        DecEntry(6, 0, -90, 1, 42, geo, brg, dist, ' ', ' ', emptyList(), 0)

    @Test fun gardeLeCapDeLaTramePrecedente() {
        val n = e(false, 0, 0).keepGeo(e(true, 123, 45000))
        assertTrue(n.hasGeo); assertEquals(123, n.brg); assertEquals(45000L, n.distM)
    }
    @Test fun laNouvellePositionLEmporte() {
        val n = e(true, 10, 500).keepGeo(e(true, 123, 45000))
        assertEquals(10, n.brg); assertEquals(500L, n.distM)
    }
    @Test fun rienAGarder() {
        assertFalse(e(false, 0, 0).keepGeo(null).hasGeo)
        assertFalse(e(false, 0, 0).keepGeo(e(false, 0, 0)).hasGeo)
    }

    @Test fun capEtDistanceDepuisLeTelephone() {
        // Paris (Notre-Dame) vers Lyon (Fourvière) : environ 392 km au sud-sud-est
        val (b, d) = geoTo(48.8530, 2.3499, 45.7623, 4.8226)
        assertTrue(d in 388_000L..396_000L); assertTrue(b in 148..154)
        assertEquals(0, geoTo(10.0, 5.0, 11.0, 5.0).first)
        assertEquals(90, geoTo(0.0, 5.0, 0.0, 6.0).first)
        val e = DecEntry(7, 0, -90, 1, 42, false, 0, 0, ' ', ' ',
            listOf(DecLine(1, "F-GKXA AF1"), DecLine(2, "45.76230 4.82260")), 0)
        val g = e.geoFrom(48.8530, 2.3499)
        assertTrue(g.hasGeo); assertEquals(b, g.brg); assertEquals(d, g.distM)
        // ce que le poste a donné n'est pas remplacé ; sans position, rien
        assertEquals(123, e(true, 123, 45000).geoFrom(48.0, 2.0).brg)
        assertFalse(e(false, 0, 0).geoFrom(48.0, 2.0).hasGeo)
    }
}
