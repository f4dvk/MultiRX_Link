package fr.f4dvk.rd55sstv

import fr.f4dvk.rd55sstv.link.DecEntry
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
}
