package com.commercialbreakbreak.app

import android.graphics.Bitmap
import android.graphics.Color

/**
 * A small QR code encoder (byte mode, versions 1 to 40, error correction L or M), so the TV can show
 * a link for the phone to scan without a library or the network. It follows the QR Code
 * specification (ISO/IEC 18004) as laid out in Project Nayuki's QR Code generator (MIT licence,
 * https://www.nayuki.io/page/qr-code-generator-library), written again here in Kotlin.
 *
 * [encode] gives the modules (true: dark), [bitmap] draws them with a quiet zone.
 */
object QrCode {

    /** Error correction: L recovers about 7 % of the code, M about 15 %. */
    enum class Ecc(val formatBits: Int, val row: Int) { LOW(1, 0), MEDIUM(0, 1) }

    /** The modules of a QR code for [text] (UTF-8), in the smallest version that holds it. */
    fun encode(text: String, ecc: Ecc = Ecc.MEDIUM): Array<BooleanArray> {
        val data = text.toByteArray(Charsets.UTF_8)
        val version = (1..40).firstOrNull { dataBits(data.size, it) <= dataCodewords(it, ecc) * 8 }
            ?: throw IllegalArgumentException("too long for a QR code: ${data.size} bytes")
        return Symbol(version, ecc).apply { draw(codewords(data, version, ecc)) }.modules
    }

    /** Draws [modules] [scale] pixels each, with a 4-module light border all round. */
    fun bitmap(modules: Array<BooleanArray>, scale: Int): Bitmap {
        val size = modules.size + 8
        val pixels = IntArray(size * scale * size * scale) { Color.WHITE }
        for (y in modules.indices) for (x in modules.indices) {
            if (!modules[y][x]) continue
            for (dy in 0 until scale) {
                val row = ((y + 4) * scale + dy) * size * scale + (x + 4) * scale
                pixels.fill(Color.BLACK, row, row + scale)
            }
        }
        return Bitmap.createBitmap(pixels, size * scale, size * scale, Bitmap.Config.RGB_565)
    }

    /** The bits byte mode takes for [bytes] bytes in [version]: mode, count and the bytes. */
    private fun dataBits(bytes: Int, version: Int): Int = 4 + (if (version <= 9) 8 else 16) + bytes * 8

    /** The data codewords and error correction codewords of [data], interleaved as they are placed. */
    internal fun codewords(data: ByteArray, version: Int, ecc: Ecc): IntArray {
        val capacity = dataCodewords(version, ecc)
        val bits = BitList()
        bits.add(0b0100, 4)
        bits.add(data.size, if (version <= 9) 8 else 16)
        for (b in data) bits.add(b.toInt() and 0xFF, 8)
        bits.add(0, minOf(4, capacity * 8 - bits.size))
        bits.add(0, (8 - bits.size % 8) % 8)
        val codewords = IntArray(capacity)
        for (i in 0 until bits.size / 8) codewords[i] = bits.byteAt(i)
        var pad = 0xEC
        for (i in bits.size / 8 until capacity) {
            codewords[i] = pad
            pad = pad xor (0xEC xor 0x11)
        }
        return interleave(codewords, version, ecc)
    }

    private fun interleave(data: IntArray, version: Int, ecc: Ecc): IntArray {
        val blocks = BLOCKS[ecc.row][version]
        val eccLength = ECC_PER_BLOCK[ecc.row][version]
        val raw = rawDataModules(version) / 8
        val shortBlocks = blocks - raw % blocks
        val shortLength = raw / blocks
        val divisor = reedSolomonDivisor(eccLength)
        val all = ArrayList<IntArray>()
        var k = 0
        for (i in 0 until blocks) {
            val dataLength = shortLength - eccLength + if (i < shortBlocks) 0 else 1
            val block = data.copyOfRange(k, k + dataLength)
            k += dataLength
            val check = reedSolomonRemainder(block, divisor)
            // A short block gets a placeholder where the long ones have their last data byte.
            all.add(if (i < shortBlocks) block + 0 + check else block + check)
        }
        val result = IntArray(raw)
        var n = 0
        for (i in all[0].indices) for (j in all.indices) {
            if (i != shortLength - eccLength || j >= shortBlocks) result[n++] = all[j][i]
        }
        return result
    }

    /** The data codewords a symbol of [version] holds at [ecc]. */
    internal fun dataCodewords(version: Int, ecc: Ecc): Int =
        rawDataModules(version) / 8 - ECC_PER_BLOCK[ecc.row][version] * BLOCKS[ecc.row][version]

    /** The modules left for data and error correction once the function patterns are drawn. */
    internal fun rawDataModules(version: Int): Int {
        var result = (16 * version + 128) * version + 64
        if (version >= 2) {
            val align = version / 7 + 2
            result -= (25 * align - 10) * align - 55
            if (version >= 7) result -= 36
        }
        return result
    }

    private fun reedSolomonDivisor(degree: Int): IntArray {
        val result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in result.indices) {
                result[j] = multiply(result[j], root)
                if (j + 1 < result.size) result[j] = result[j] xor result[j + 1]
            }
            root = multiply(root, 0x02)
        }
        return result
    }

    private fun reedSolomonRemainder(data: IntArray, divisor: IntArray): IntArray {
        val result = IntArray(divisor.size)
        for (b in data) {
            val factor = b xor result[0]
            System.arraycopy(result, 1, result, 0, result.size - 1)
            result[result.size - 1] = 0
            for (i in result.indices) result[i] = result[i] xor multiply(divisor[i], factor)
        }
        return result
    }

    /** Multiplication in GF(2^8) modulo x^8 + x^4 + x^3 + x^2 + 1. */
    private fun multiply(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private class BitList {
        private val bits = ArrayList<Boolean>()
        val size get() = bits.size
        fun add(value: Int, count: Int) { for (i in count - 1 downTo 0) bits.add((value ushr i) and 1 != 0) }
        fun byteAt(index: Int): Int = (0 until 8).fold(0) { acc, i -> (acc shl 1) or if (bits[index * 8 + i]) 1 else 0 }
    }

    /** One symbol being drawn: its modules and which of them are function patterns. */
    internal class Symbol(private val version: Int, private val ecc: Ecc) {
        val size = version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        private val function = Array(size) { BooleanArray(size) }

        fun draw(codewords: IntArray) {
            drawFunctionPatterns()
            placeCodewords(codewords)
            // The mask with the lowest penalty (the specification's four rules).
            var best = 0
            var bestPenalty = Int.MAX_VALUE
            for (mask in 0 until 8) {
                applyMask(mask)
                drawFormatBits(mask)
                val penalty = penalty()
                if (penalty < bestPenalty) {
                    best = mask
                    bestPenalty = penalty
                }
                applyMask(mask) // undo (masking is its own inverse)
            }
            applyMask(best)
            drawFormatBits(best)
        }

        private fun set(x: Int, y: Int, dark: Boolean) {
            modules[y][x] = dark
            function[y][x] = true
        }

        private fun drawFunctionPatterns() {
            for (i in 0 until size) {
                set(6, i, i % 2 == 0)
                set(i, 6, i % 2 == 0)
            }
            drawFinder(3, 3)
            drawFinder(size - 4, 3)
            drawFinder(3, size - 4)
            val positions = alignmentPositions()
            val n = positions.size
            for (i in 0 until n) for (j in 0 until n) {
                if ((i == 0 && j == 0) || (i == 0 && j == n - 1) || (i == n - 1 && j == 0)) continue
                drawAlignment(positions[i], positions[j])
            }
            drawFormatBits(0)
            drawVersion()
        }

        private fun drawFinder(x: Int, y: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val distance = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val xx = x + dx
                val yy = y + dy
                if (xx in 0 until size && yy in 0 until size) set(xx, yy, distance != 2 && distance != 4)
            }
        }

        private fun drawAlignment(x: Int, y: Int) {
            for (dy in -2..2) for (dx in -2..2) set(x + dx, y + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
        }

        private fun alignmentPositions(): IntArray {
            if (version == 1) return IntArray(0)
            val count = version / 7 + 2
            val step = if (version == 32) 26 else (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2
            val result = IntArray(count)
            result[0] = 6
            var position = size - 7
            for (i in count - 1 downTo 1) {
                result[i] = position
                position -= step
            }
            return result
        }

        private fun drawFormatBits(mask: Int) {
            val data = ecc.formatBits shl 3 or mask
            var remainder = data
            repeat(10) { remainder = (remainder shl 1) xor ((remainder ushr 9) * 0x537) }
            val bits = (data shl 10 or remainder) xor 0x5412
            fun bit(i: Int) = (bits ushr i) and 1 != 0
            for (i in 0..5) set(8, i, bit(i))
            set(8, 7, bit(6))
            set(8, 8, bit(7))
            set(7, 8, bit(8))
            for (i in 9 until 15) set(14 - i, 8, bit(i))
            for (i in 0 until 8) set(size - 1 - i, 8, bit(i))
            for (i in 8 until 15) set(8, size - 15 + i, bit(i))
            set(8, size - 8, true)
        }

        private fun drawVersion() {
            if (version < 7) return
            var remainder = version
            repeat(12) { remainder = (remainder shl 1) xor ((remainder ushr 11) * 0x1F25) }
            val bits = version shl 12 or remainder
            for (i in 0 until 18) {
                val dark = (bits ushr i) and 1 != 0
                val a = size - 11 + i % 3
                val b = i / 3
                set(a, b, dark)
                set(b, a, dark)
            }
        }

        private fun placeCodewords(data: IntArray) {
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vertical in 0 until size) for (j in 0..1) {
                    val x = right - j
                    val upward = (right + 1) and 2 == 0
                    val y = if (upward) size - 1 - vertical else vertical
                    if (!function[y][x] && i < data.size * 8) {
                        modules[y][x] = (data[i ushr 3] ushr (7 - (i and 7))) and 1 != 0
                        i++
                    }
                }
                right -= 2
            }
        }

        private fun applyMask(mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                if (function[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (invert) modules[y][x] = !modules[y][x]
            }
        }

        /** The specification's penalty: runs, 2x2 blocks, finder-like patterns and the dark share. */
        private fun penalty(): Int {
            var result = 0
            for (horizontal in listOf(true, false)) {
                for (a in 0 until size) {
                    var runColor = false
                    var run = 0
                    val line = BooleanArray(size) { b -> if (horizontal) modules[a][b] else modules[b][a] }
                    for (b in 0 until size) {
                        if (b > 0 && line[b] == runColor) {
                            run++
                            if (run == 5) result += 3 else if (run > 5) result++
                        } else {
                            runColor = line[b]
                            run = 1
                        }
                    }
                    result += 40 * finderLike(line)
                }
            }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = modules[y][x]
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) result += 3
            }
            val dark = modules.sumOf { row -> row.count { it } }
            val total = size * size
            val k = (kotlin.math.abs(dark * 20 - total * 10) + total - 1) / total - 1
            return result + k * 10
        }

        /** Counts 1:1:3:1:1 dark patterns with 4 light modules (or the edge) on one side. */
        private fun finderLike(line: BooleanArray): Int {
            val pattern = booleanArrayOf(true, false, true, true, true, false, true)
            var count = 0
            for (start in 0..line.size - 7) {
                if ((0 until 7).any { line[start + it] != pattern[it] }) continue
                val before = (start - 4 until start).all { it < 0 || !line[it] }
                val after = (start + 7 until start + 11).all { it >= line.size || !line[it] }
                if (before || after) count++
            }
            return count
        }
    }

    // Error correction codewords per block, and blocks, by level (L, M) and version (index 0 unused).
    private val ECC_PER_BLOCK = arrayOf(
        intArrayOf(-1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
        intArrayOf(-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28),
    )
    private val BLOCKS = arrayOf(
        intArrayOf(-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25),
        intArrayOf(-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49),
    )
}
