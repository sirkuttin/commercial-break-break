package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class QrCodeTest {

    @Test
    fun capacitiesMatchTheSpecification() {
        // Data codewords from ISO/IEC 18004 table 7.
        val expected = mapOf(
            (1 to QrCode.Ecc.LOW) to 19, (1 to QrCode.Ecc.MEDIUM) to 16,
            (10 to QrCode.Ecc.LOW) to 274, (10 to QrCode.Ecc.MEDIUM) to 216,
            (20 to QrCode.Ecc.LOW) to 861, (20 to QrCode.Ecc.MEDIUM) to 669,
            (25 to QrCode.Ecc.LOW) to 1276, (25 to QrCode.Ecc.MEDIUM) to 1000,
            (30 to QrCode.Ecc.LOW) to 1735, (30 to QrCode.Ecc.MEDIUM) to 1373,
            (40 to QrCode.Ecc.LOW) to 2956, (40 to QrCode.Ecc.MEDIUM) to 2334,
        )
        for ((key, codewords) in expected) assertEquals("version ${key.first} ${key.second}", codewords, QrCode.dataCodewords(key.first, key.second))
    }

    @Test
    fun smallestVersionThatHoldsTheText() {
        assertEquals(21, QrCode.encode("HELLO WORLD").size) // version 1
        assertEquals(4 * 10 + 17, QrCode.encode("x".repeat(213)).size) // version 10-M holds 213 bytes
        assertEquals(4 * 11 + 17, QrCode.encode("x".repeat(214)).size)
    }

    @Test
    fun finderPatternsAndTimingAreInPlace() {
        val m = QrCode.encode("https://github.com/sirkuttin/commercial-break-break/issues/new?title=Test")
        val n = m.size
        for ((x0, y0) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
            for (i in 0 until 7) {
                assertTrue(m[y0][x0 + i] && m[y0 + 6][x0 + i] && m[y0 + i][x0] && m[y0 + i][x0 + 6])
            }
            assertTrue(m[y0 + 3][x0 + 3])
        }
        for (i in 8 until n - 8) assertEquals(i % 2 == 0, m[6][i])
        assertTrue("the dark module", m[n - 8][8])
    }

    /** Writes sample codes to app/build/qr/ for checking with a real decoder (see docs/development.md). */
    @Test
    fun writesSamplesForADecoder() {
        val dir = File("build/qr").apply { mkdirs() }
        val samples = mapOf(
            "short" to "https://github.com/sirkuttin/commercial-break-break/issues/new",
            "long" to "https://github.com/sirkuttin/commercial-break-break/issues/new?title=" + "Report%20".repeat(30) +
                "&body=" + (1..25).joinToString("%0A") { "line%20$it%20CB2player%3A%20something%20happened" },
        )
        val sized = listOf(100, 500).associate { n -> "n$n" to "https://example.com/" + "a1b2c3d4e5".repeat(n / 10) }
        for ((name, text) in samples + sized) {
            val m = QrCode.encode(text)
            val scale = 8
            val size = (m.size + 8) * scale
            val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
            for (y in 0 until size) for (x in 0 until size) {
                val mx = x / scale - 4
                val my = y / scale - 4
                val dark = mx in m.indices && my in m.indices && m[my][mx]
                image.setRGB(x, y, if (dark) 0 else 0xFFFFFF)
            }
            ImageIO.write(image, "png", File(dir, "$name.png"))
            File(dir, "$name.txt").writeText(text)
        }
    }
}
