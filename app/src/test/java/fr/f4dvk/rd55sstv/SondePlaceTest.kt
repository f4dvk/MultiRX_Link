package fr.f4dvk.rd55sstv

import fr.f4dvk.rd55sstv.link.DecEntry
import fr.f4dvk.rd55sstv.link.DecLine
import fr.f4dvk.rd55sstv.link.place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SondePlaceTest {
    private fun e(vararg l: DecLine) = DecEntry(3, 0, 0, 1, 1, false, 0, 0, ' ', ' ', l.toList(), 0)

    @Test fun position() {
        val p = e(DecLine(1, "M10 912"), DecLine(2, "48.80512 -2.21733")).place()!!
        assertEquals(48.80512, p.first, 1e-9)
        assertEquals(-2.21733, p.second, 1e-9)
    }

    @Test fun none() {
        assertNull(e(DecLine(1, "RS41"), DecLine(5, "position unknown")).place())
        assertNull(e(DecLine(2, "0.00000 0.00000")).place())
        assertNull(e(DecLine(2, "4851.23N 00213.45E")).place())
    }
}
