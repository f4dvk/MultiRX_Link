package fr.f4dvk.rd55sstv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class I18nTest {
    private val slot = Regex("""\{\d?\}""")
    private val fmt = Regex("""%[-+0-9.,]*[a-zA-Z%]""")

    @Test fun `la traduction garde les parties variables du texte francais`() {
        for ((fr, en) in EN) {
            assertEquals(fr, slot.findAll(fr).count(), slot.findAll(en).count())
            assertEquals(fr, fmt.findAll(fr).map { it.value }.toList(), fmt.findAll(en).map { it.value }.toList())
        }
    }

    @Test fun `le francais est rendu tel quel et les variables sont placees`() {
        assertEquals("Canal 3", L("Canal {}", 3))
        assertEquals("Annuler", L("Annuler"))
        assertEquals("texte inconnu 1 2", L("texte inconnu {} {}", 1, 2))
    }

    /** Un texte français accentué resté hors de L() dans un écran serait montré tel quel en anglais. */
    @Test fun `les textes passes a L ont une traduction`() {
        val dir = listOf("src/main/java", "app/src/main/java").map { File(it) }.first { it.isDirectory }
        val call = Regex("""\bL\("((?:[^"\\]|\\.)*)"""")
        val same = setOf("Français")
        val missing = dir.walkTopDown().filter { it.extension == "kt" && it.name != "I18n.kt" }
            .flatMap { f -> call.findAll(f.readText()).map { it.groupValues[1].replace("\\n", "\n") } }
            .filter { it !in EN && it !in same }.toSet()
        assertTrue("sans traduction : $missing", missing.isEmpty())
    }
}

class RadioTextTest {
    @Test fun `le francais du poste est laisse tel quel en francais`() {
        assertEquals("EN VUE   fin dans 4:12   max 38", radioText("EN VUE   fin dans 4:12   max 38"))
    }
}
