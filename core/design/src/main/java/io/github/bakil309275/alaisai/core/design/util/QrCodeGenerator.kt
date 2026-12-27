package io.github.bakil309275.alaisai.core.design.util

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure Kotlin QR Code generator ported 1:1 from `src/qr.js`.
 * Supports byte-mode UTF-8, error correction level M, versions 1–10 (up to 213 bytes).
 * Zero external dependencies.
 */
object QrCodeGenerator {
    private data class EcInfo(val ecn: Int, val g1: Int, val d1: Int, val g2: Int, val d2: Int)

    private val EC = arrayOf(
        null,
        EcInfo(10, 1, 16, 0, 0),
        EcInfo(16, 1, 28, 0, 0),
        EcInfo(26, 1, 44, 0, 0),
        EcInfo(18, 2, 32, 0, 0),
        EcInfo(24, 2, 43, 0, 0),
        EcInfo(16, 4, 27, 0, 0),
        EcInfo(18, 4, 31, 0, 0),
        EcInfo(22, 2, 38, 2, 39),
        EcInfo(22, 3, 36, 2, 37),
        EcInfo(26, 4, 43, 1, 44),
    )

    private val ALIGN = arrayOf(
        intArrayOf(),
        intArrayOf(),
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
        intArrayOf(6, 34),
        intArrayOf(6, 22, 38),
        intArrayOf(6, 24, 42),
        intArrayOf(6, 26, 46),
        intArrayOf(6, 28, 50),
    )

    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x
            LOG[x] = i
            x = x shl 1
            if ((x and 256) != 0) x = x xor 0x11d
        }
        for (i in 255 until 512) {
            EXP[i] = EXP[i - 255]
        }
    }

    private fun mul(a: Int, b: Int): Int =
        if (a != 0 && b != 0) EXP[LOG[a] + LOG[b]] else 0

    private fun rs(data: IntArray, n: Int): IntArray {
        var g = intArrayOf(1)
        for (i in 0 until n) {
            val ng = IntArray(g.size + 1)
            for (j in g.indices) {
                val c = g[j]
                ng[j] = ng[j] xor c
                ng[j + 1] = ng[j + 1] xor mul(c, EXP[i])
            }
            g = ng
        }
        val r = IntArray(n)
        for (d in data) {
            val f = d xor r[0]
            for (k in 0 until n - 1) r[k] = r[k + 1]
            r[n - 1] = 0
            if (f != 0) {
                for (j in 1 until g.size) {
                    r[j - 1] = r[j - 1] xor mul(g[j], f)
                }
            }
        }
        return r
    }

    private fun bch(v: Int, g: Int, gl: Int): Int {
        var r = v shl (gl - 1)
        val top = if (r == 0) -1 else 31 - Integer.numberOfLeadingZeros(r)
        for (i in top downTo gl - 1) {
            if (((r ushr i) and 1) != 0) {
                r = r xor (g shl (i - (gl - 1)))
            }
        }
        return (v shl (gl - 1)) or r
    }

    private fun buildCodewords(bytes: ByteArray, ver: Int): IntArray {
        val info = EC[ver] ?: error("Unsupported QR version $ver")
        val cap = info.g1 * info.d1 + info.g2 * info.d2
        val bits = ArrayList<Int>(cap * 8 + 16)
        fun put(v: Int, n: Int) {
            for (i in n - 1 downTo 0) bits.add((v ushr i) and 1)
        }
        put(4, 4) // Byte mode
        put(bytes.size, if (ver < 10) 8 else 16)
        for (b in bytes) put(b.toInt() and 0xFF, 8)
        var term = 0
        while (term < 4 && bits.size < cap * 8) {
            bits.add(0)
            term++
        }
        while (bits.size % 8 != 0) bits.add(0)

        val cw = ArrayList<Int>(cap)
        var idx = 0
        while (idx < bits.size) {
            var byteVal = 0
            for (k in 0 until 8) byteVal = (byteVal shl 1) or bits[idx + k]
            cw.add(byteVal)
            idx += 8
        }
        var pad = 0
        while (cw.size < cap) {
            cw.add(if (pad % 2 == 1) 0x11 else 0xEC)
            pad++
        }

        val totalBlocks = info.g1 + info.g2
        val blocks = ArrayList<IntArray>(totalBlocks)
        var offset = 0
        for (b in 0 until totalBlocks) {
            val len = if (b < info.g1) info.d1 else info.d2
            val block = IntArray(len) { cw[offset + it] }
            blocks.add(block)
            offset += len
        }
        val ecs = blocks.map { rs(it, info.ecn) }
        val maxD = max(info.d1, info.d2)
        val out = ArrayList<Int>(cap + totalBlocks * info.ecn)
        for (i in 0 until maxD) {
            for (b in blocks) {
                if (i < b.size) out.add(b[i])
            }
        }
        for (i in 0 until info.ecn) {
            for (e in ecs) out.add(e[i])
        }
        return out.toIntArray()
    }

    fun matrix(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        var ver = 0
        for (v in 1..10) {
            val info = EC[v] ?: continue
            val cap = info.g1 * info.d1 + info.g2 * info.d2
            val overhead = if (v < 10) 2 else 3
            if (bytes.size + overhead <= cap) {
                ver = v
                break
            }
        }
        require(ver != 0) { "النص أطول من أن يُحوَّل إلى رمز QR" }

        val n = 17 + 4 * ver
        val data = buildCodewords(bytes, ver)
        val m = Array(n) { BooleanArray(n) }
        val reserved = Array(n) { BooleanArray(n) }

        fun set(x: Int, y: Int, v: Boolean) {
            m[y][x] = v
            reserved[y][x] = true
        }

        fun finder(cx: Int, cy: Int) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x < 0 || y < 0 || x >= n || y >= n) continue
                    val on = dx in 0..6 && dy in 0..6 && (
                        dx == 0 || dx == 6 || dy == 0 || dy == 6 || (dx in 2..4 && dy in 2..4)
                    )
                    set(x, y, on)
                }
            }
        }

        finder(0, 0)
        finder(n - 7, 0)
        finder(0, n - 7)

        for (i in 8 until n - 8) {
            set(i, 6, i % 2 == 0)
            set(6, i, i % 2 == 0)
        }

        val al = ALIGN[ver]
        for (cy in al) {
            for (cx in al) {
                if ((cx < 9 && cy < 9) || (cx < 9 && cy > n - 10) || (cx > n - 10 && cy < 9)) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        set(cx + dx, cy + dy, max(abs(dx), abs(dy)) != 1)
                    }
                }
            }
        }

        set(8, n - 8, true)
        for (i in 0..8) {
            if (!reserved[8][i]) set(i, 8, false)
            if (!reserved[i][8]) set(8, i, false)
        }
        for (i in 0 until 8) {
            if (!reserved[8][n - 1 - i]) set(n - 1 - i, 8, false)
            if (!reserved[n - 1 - i][8]) set(8, n - 1 - i, false)
        }

        if (ver >= 7) {
            val vi = bch(ver, 0x1f25, 13)
            for (i in 0 until 18) {
                val b = ((vi ushr i) and 1) == 1
                val a = i / 3
                val c = (i % 3) + n - 11
                set(c, a, b)
                set(a, c, b)
            }
        }

        val bitsArr = BooleanArray(data.size * 8)
        var bp = 0
        for (d in data) {
            for (i in 7 downTo 0) bitsArr[bp++] = ((d ushr i) and 1) == 1
        }

        val place = ArrayList<IntArray>(n * n)
        var up = true
        var bi = 0
        var x = n - 1
        while (x > 0) {
            if (x == 6) x--
            for (k in 0 until n) {
                val y = if (up) n - 1 - k else k
                for (dx in 0..1) {
                    val xx = x - dx
                    if (!reserved[y][xx]) {
                        val bit = if (bi < bitsArr.size && bitsArr[bi++]) 1 else 0
                        place.add(intArrayOf(xx, y, bit))
                    }
                }
            }
            up = !up
            x -= 2
        }

        fun maskBit(mask: Int, px: Int, py: Int): Boolean = when (mask) {
            0 -> (px + py) % 2 == 0
            1 -> py % 2 == 0
            2 -> px % 3 == 0
            3 -> (px + py) % 3 == 0
            4 -> ((py / 2) + (px / 3)) % 2 == 0
            5 -> ((px * py) % 2) + ((px * py) % 3) == 0
            6 -> (((px * py) % 2) + ((px * py) % 3)) % 2 == 0
            else -> (((px + py) % 2) + ((px * py) % 3)) % 2 == 0
        }

        fun withMask(mask: Int): Array<BooleanArray> {
            val g = Array(n) { r -> m[r].clone() }
            for (p in place) {
                val v = p[2] == 1
                g[p[1]][p[0]] = v != maskBit(mask, p[0], p[1])
            }
            val f = bch(mask, 0x537, 11) xor 0x5412
            fun fb(i: Int): Boolean = ((f ushr i) and 1) == 1
            for (i in 0..5) g[i][8] = fb(i)
            g[7][8] = fb(6)
            g[8][8] = fb(7)
            g[8][7] = fb(8)
            for (i in 9..14) g[8][14 - i] = fb(i)
            for (i in 0 until 8) g[8][n - 1 - i] = fb(i)
            for (i in 8..14) g[n - 15 + i][8] = fb(i)
            g[n - 8][8] = true
            return g
        }

        fun penalty(g: Array<BooleanArray>): Int {
            var pen = 0
            for (a in 0 until n) {
                var runH = 1
                var runV = 1
                for (b in 1 until n) {
                    if (g[a][b] == g[a][b - 1]) runH++ else {
                        if (runH >= 5) pen += runH - 2
                        runH = 1
                    }
                    if (g[b][a] == g[b - 1][a]) runV++ else {
                        if (runV >= 5) pen += runV - 2
                        runV = 1
                    }
                }
                if (runH >= 5) pen += runH - 2
                if (runV >= 5) pen += runV - 2
            }
            for (y in 0 until n - 1) {
                for (xx in 0 until n - 1) {
                    val v = g[y][xx]
                    if (v == g[y][xx + 1] && v == g[y + 1][xx] && v == g[y + 1][xx + 1]) pen += 3
                }
            }
            val pat = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
            for (a in 0 until n) {
                for (b in 0..n - 11) {
                    var h1 = true; var h2 = true; var v1 = true; var v2 = true
                    for (k in 0 until 11) {
                        val hv = g[a][b + k]
                        val vv = g[b + k][a]
                        if (hv != pat[k]) h1 = false
                        if (hv != pat[10 - k]) h2 = false
                        if (vv != pat[k]) v1 = false
                        if (vv != pat[10 - k]) v2 = false
                    }
                    if (h1 || h2) pen += 40
                    if (v1 || v2) pen += 40
                }
            }
            var dark = 0
            for (row in g) for (v in row) if (v) dark++
            pen += (abs(dark * 100 / (n * n) - 50) / 5) * 10
            return pen
        }

        var best = withMask(0)
        var bestPenalty = penalty(best)
        for (mask in 1..7) {
            val cand = withMask(mask)
            val p = penalty(cand)
            if (p < bestPenalty) {
                bestPenalty = p
                best = cand
            }
        }
        return best
    }

    fun toBitmap(text: String, scale: Int = 8, margin: Int = 3): Bitmap {
        val m = matrix(text)
        val n = m.size
        val sizePx = (n + margin * 2) * scale
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(sizePx * sizePx) { AndroidColor.WHITE }
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (m[y][x]) {
                    val startX = (x + margin) * scale
                    val startY = (y + margin) * scale
                    for (dy in 0 until scale) {
                        val rowOffset = (startY + dy) * sizePx + startX
                        for (dx in 0 until scale) {
                            pixels[rowOffset + dx] = AndroidColor.BLACK
                        }
                    }
                }
            }
        }
        bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        return bmp
    }
}

@Composable
fun QrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    marginModules: Int = 3,
) {
    val grid = remember(content) {
        runCatching { QrCodeGenerator.matrix(content) }.getOrNull()
    }
    if (grid != null) {
        Canvas(
            modifier = modifier
                .size(size)
                .background(Color.White),
        ) {
            val total = grid.size + marginModules * 2
            val cell = this.size.minDimension / total.toFloat()
            for (y in grid.indices) {
                for (x in grid[y].indices) {
                    if (grid[y][x]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset((x + marginModules) * cell, (y + marginModules) * cell),
                            size = Size(cell + 0.5f, cell + 0.5f),
                        )
                    }
                }
            }
        }
    }
}
