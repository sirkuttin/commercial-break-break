package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyTemplateTest {

    @Test
    fun remoteAndControllerKeys() {
        assertEquals(
            listOf(KeyPart.Text("Press "), KeyPart.Key("OK", listOf(PadKey.A)), KeyPart.Text(" to tick")),
            KeyTemplate.parse("Press [OK|A] to tick"),
        )
    }

    @Test
    fun severalButtonsForOneKey() {
        assertEquals(
            listOf(KeyPart.Key("◀ ▶", listOf(PadKey.L1, PadKey.R1)), KeyPart.Text(" Back / forward")),
            KeyTemplate.parse("[◀ ▶|L1 R1] Back / forward"),
        )
    }

    @Test
    fun remoteOnlyKey() {
        assertEquals(
            listOf(KeyPart.Key("OK", emptyList()), KeyPart.Text(" open    Hold "), KeyPart.Key("OK", emptyList())),
            KeyTemplate.parse(ButtonHints.PICKER_REMOTE).take(3),
        )
    }

    @Test
    fun unknownButtonStaysText() {
        assertEquals(listOf(KeyPart.Text("a [OK|Z] b")), KeyTemplate.parse("a [OK|Z] b").let { parts ->
            listOf(KeyPart.Text(parts.joinToString("") { (it as KeyPart.Text).text }))
        })
    }

    @Test
    fun plainText() {
        assertEquals(listOf(KeyPart.Text("No keys here.")), KeyTemplate.parse("No keys here."))
        assertEquals(emptyList<KeyPart>(), KeyTemplate.parse(""))
    }

    @Test
    fun everyTemplateInTheAppNamesRealButtons() {
        val templates = listOf(
            ButtonHints.PICKER_REMOTE,
            "[OK|X] Pause     [◀ ▶|L1 R1] Back / forward (hold to scan)     [▼|Y] Subtitles & audio     [BACK|B] Close",
            "[OK|A] choose   [BACK|B] close",
            "Press [OK|A] to tick or untick. The picker will show only these.",
        )
        for (template in templates) {
            assert(KeyTemplate.parse(template).none { it is KeyPart.Text && '[' in it.text }) { template }
        }
    }
}
