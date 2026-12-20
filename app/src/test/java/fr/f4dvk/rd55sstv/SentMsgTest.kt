package fr.f4dvk.rd55sstv

import fr.f4dvk.rd55sstv.link.AckState
import fr.f4dvk.rd55sstv.link.SentMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SentMsgTest {
    private val m = SentMsg(1, "S0205-7", "Bonne soiree", 1)

    @Test fun suitLEnvoiPuisLAck() {
        var l = listOf(m)
        // un ancien état acquitté d'un autre message ne touche pas le nouveau
        l = SentMsg.apply(l, AckState(2, 2, 7, 1, "S0205-7"))
        assertEquals(0, l[0].state)
        l = SentMsg.apply(l, AckState(1, 2, 8, 0, "S0205-7  "))
        assertEquals(1, l[0].state); assertEquals(8, l[0].seq)
        assertTrue(l[0].label.contains("attente d'émission"))
        l = SentMsg.apply(l, AckState(1, 2, 8, 2, "S0205-7"))
        assertEquals(2, l[0].tries)
        l = SentMsg.apply(l, AckState(2, 2, 9, 1, "S0205-7"))     // autre numéro : ignoré
        assertEquals(1, l[0].state)
        l = SentMsg.apply(l, AckState(3, 2, 8, 3, "S0205-7"))
        assertEquals(3, l[0].state); assertTrue(l[0].canResend)
    }

    @Test fun ignoreLesReportsEtLesAutresDestinataires() {
        val l = listOf(m)
        assertEquals(l, SentMsg.apply(l, AckState(1, 0, 3, 1, "S0205-7")))
        assertEquals(l, SentMsg.apply(l, AckState(1, 2, 3, 1, "F1ABC")))
    }
}
