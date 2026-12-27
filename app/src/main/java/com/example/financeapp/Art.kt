package com.example.financeapp

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Flat inks used by the drawings. The theme decides the actual colours. */
enum class Ink { FG, ACCENT, CUT, NIGHT, PAPER, MARK, MID, RED }

/** One flat shape: a polygon (x, y pairs) or, when [radius] is above zero, a disc centred on the first point. */
class Mark(val ink: Ink, val points: FloatArray, val radius: Float = 0f)

/**
 * Pictures for the shop signs on the street, drawn on a 24 by 24 grid. Each is a short list of shapes:
 * `r x y w h` rectangle, `c x y radius` disc, `p x y x y ...` polygon. A leading `a` uses the accent ink
 * and a leading `b` cuts through to the background.
 */
object Pictures {
    private val art: Map<String, String> = mapOf(
        // spending: a steel tumbler of filter coffee in its bowl, an auto, and so on
        "Food & Dining" to "p 6 4 18 4 16 15 8 15;a r 7 6 10 3;p 3 15 21 15 19 20 5 20",
        "Groceries" to "p 3 10 21 10 19 21 5 21;b r 8 13 2 5;b r 14 13 2 5;a c 8 7 3;a c 15 6 4;r 2 9 20 2",
        "Transport" to "p 4 5 17 5 21 12 21 18 3 18 3 12;a r 4 5 13 3;b p 13 9 16 9 18 12 13 12;b r 6 9 5 5;c 7 19 3;c 17 19 3;b c 7 19 1;b c 17 19 1",
        "Travel" to "r 3 8 18 12;b r 6 8 2 12;b r 16 8 2 12;r 9 4 6 2;r 8 4 2 4;r 14 4 2 4;a r 10 12 4 4",
        "Shopping" to "p 4 8 20 8 21 21 3 21;r 8 3 8 2;r 7 3 2 7;r 15 3 2 7;a r 7 13 10 4",
        "Bills & Utilities" to "a c 12 9 7;p 13 4 8 11 12 11 11 15 16 8 12 8;r 9 16 6 2;r 9 19 6 2",
        "Entertainment" to "r 3 9 18 11;p 3 5 20 2 21 5 4 8;b p 7 4.4 10 3.8 11 6.6 8 7.2;b p 14 3 17 2.6 18 5.4 15 6;a p 10 11 16 14.5 10 18",
        "Health" to "r 3 3 18 18;b r 10 6 4 12;b r 6 10 12 4;a r 11 11 2 2",
        "Education" to "p 2 5 11 7 11 20 2 18;p 22 5 13 7 13 20 22 18;a r 11 7 2 13;b p 4 9 9 10 9 11.5 4 10.5;b p 20 9 15 10 15 11.5 20 10.5",
        "Rent & Housing" to "p 12 2 22 11 2 11;r 4 11 16 10;a r 10 14 4 7;b r 6 13 2.5 3;b r 15.5 13 2.5 3",
        "Insurance" to "p 12 2 19 6 22 13 2 13 5 6;a p 12 2 15 13 9 13;r 11 13 2 7;r 7 19 6 2;r 7 17 2 3",
        "Cash Withdrawal" to "r 3 3 18 6;b r 5 5 14 2;a r 6 7 12 13;c 12 13.5 3;r 7 8 2 1.5;r 15 17 2 1.5",
        "Bank Charges" to "p 12 2 22 8 2 8;r 4 10 3 8;a r 10.5 10 3 8;r 17 10 3 8;r 2 19 20 3",
        "Transfers" to "r 3 6 12 3;p 14 3 21 7.5 14 12;a r 9 15 12 3;a p 10 12 3 16.5 10 21",
        "Investment" to "r 11 9 2 9;p 12 11 3 9 4 3 11 5;a p 12 9 21 7 20 1 13 3;r 5 18 14 3",
        "Income" to "r 2 9 20 12;b c 12 15 3.5;c 12 15 1.5;a r 10.5 1 3 4;a p 7 4 17 4 12 8.5",
        "Refund" to "p 9 2 9 12 2 7;r 8 5.5 12 3;r 17 5.5 3 13;a r 6 15.5 14 3",
        "Interest" to "c 7 7 4;b c 7 7 1.5;a c 17 17 4;b c 17 17 1.5;p 17 3 21 3 7 21 3 21",
        "Other" to "p 3 3 12 3 21 12 12 21 3 12;b c 7.5 7.5 1.8;a p 12 9 15 12 12 15 9 12"
    )

    private val parsed: Map<String, List<Mark>> = art.mapValues { (_, s) -> parse(s) }

    val names: Set<String> get() = art.keys

    /** Null for categories the user made up; those show their first letter instead. */
    fun of(name: String): List<Mark>? = parsed[if (name == "Salary") "Income" else name]

    private fun parse(text: String): List<Mark> = text.split(';').map { part ->
        val t = part.trim().split(' ')
        val ink = when (t[0]) { "a" -> Ink.ACCENT; "b" -> Ink.CUT; else -> Ink.FG }
        val k = if (ink == Ink.FG) 0 else 1
        val n = t.drop(k + 1).map { it.toFloat() }
        when (t[k]) {
            "r" -> rect(ink, n[0], n[1], n[2], n[3])
            "c" -> Mark(ink, floatArrayOf(n[0], n[1]), n[2])
            else -> Mark(ink, n.toFloatArray())
        }
    }

    internal fun rect(ink: Ink, x: Float, y: Float, w: Float, h: Float) =
        Mark(ink, floatArrayOf(x, y, x + w, y, x + w, y + h, x, y + h))
}

/** A spending category standing on the street. [share] is its spending against the biggest one, 0 to 1. */
class Shop(val category: String, val share: Float)

/**
 * The street on the Today tab. Every shop is one category, and the floors above it grow in proportion
 * to what was spent there. Units are dp.
 */
object Street {
    const val HEIGHT = 208f
    private const val ROAD = 16f
    private const val SHOP = 62f
    private const val SKY = 34f
    const val EDGE = 8f
    private const val WIDEST = 92f

    fun shopWidth(width: Float, count: Int): Float =
        minOf((width - EDGE * 2) / count.coerceAtLeast(1), WIDEST)

    /** Alternates large and small so the skyline has a rhythm instead of stepping down like stairs. */
    fun <T> arrange(largestFirst: List<T>): List<T> = when (largestFirst.size) {
        5 -> listOf(0, 3, 1, 4, 2).map { largestFirst[it] }
        4 -> listOf(0, 2, 3, 1).map { largestFirst[it] }
        3 -> listOf(1, 2, 0).map { largestFirst[it] }
        else -> largestFirst
    }

    /** Which shop is at [x], or null. */
    fun hit(x: Float, width: Float, count: Int): Int? =
        ((x - EDGE) / shopWidth(width, count)).toInt().takeIf { x >= EDGE && it in 0 until count }

    fun build(width: Float, shops: List<Shop>, night: Boolean, grow: Float): List<Mark> {
        val out = ArrayList<Mark>()
        val ground = HEIGHT - ROAD
        fun r(i: Ink, x: Float, y: Float, w: Float, h: Float) { if (w > 0 && h > 0) out += Pictures.rect(i, x, y, w, h) }
        fun p(i: Ink, vararg v: Float) { out += Mark(i, v) }
        fun c(i: Ink, x: Float, y: Float, rad: Float) { out += Mark(i, floatArrayOf(x, y), rad) }

        // sky: a sun by day, a cut moon by night, hung over the lowest roof so nothing collides
        val sw = shopWidth(width, shops.size)
        val end = EDGE + shops.size * sw
        val low = shops.indices.sortedBy { shops[it].share }
        fun over(n: Int) = EDGE + (low[n] + 0.5f) * sw
        val open = width - end > 60f
        val sx = if (open || low.size < 2) width - 34f else over(0)
        if (night) { c(Ink.PAPER, sx, 28f, 13f); c(Ink.CUT, sx - 6f, 24f, 12f) } else c(Ink.MARK, sx, 28f, 13f)
        if (night) {
            for ((a, b) in listOf(0.08f to 18f, 0.27f to 32f, 0.44f to 12f, 0.62f to 24f, 0.76f to 10f)) r(Ink.PAPER, width * a, b, 2f, 2f)
        } else {
            // a paper kite and two birds
            val kx = if (open || low.size < 3) width * 0.62f else over(1)
            p(Ink.RED, kx, 8f, kx + 9f, 18f, kx, 30f, kx - 9f, 18f)
            p(Ink.PAPER, kx, 8f, kx + 9f, 18f, kx, 18f)
            p(Ink.PAPER, kx, 30f, kx + 3f, 37f, kx - 3f, 37f)
            for (b in listOf(0.12f to 20f, 0.2f to 12f)) {
                val bx = width * b.first
                p(Ink.PAPER, bx, b.second, bx + 6f, b.second + 4f, bx + 12f, b.second, bx + 6f, b.second + 7f)
            }
        }

        // trees on the empty plot when there are only a few categories
        var tx = end + 14f
        var tall = true
        while (tx + 24f < width) {
            val h = if (tall) 58f else 40f
            r(Ink.PAPER, tx + 10f, ground - h + 12f, 4f, h - 12f)
            p(Ink.MID, tx + 12f, ground - h - 12f, tx + 26f, ground - h + 20f, tx - 2f, ground - h + 20f)
            p(Ink.MID, tx + 12f, ground - h + 4f, tx + 28f, ground - 14f, tx - 4f, ground - 14f)
            tx += 38f
            tall = !tall
        }

        val w = sw
        val room = HEIGHT - ROAD - SHOP - SKY
        shops.forEachIndexed { i, s ->
            val x = EDGE + i * w
            val bw = w - 3f
            val wall = when (i % 4) { 0 -> Ink.PAPER; 1 -> Ink.MARK; 2 -> Ink.MID; else -> Ink.PAPER }
            val h = SHOP + room * s.share.coerceIn(0f, 1f) * grow.coerceIn(0f, 1f)
            val top = ground - h
            roof(i, x, bw, top, { k, a, b, cc, d -> r(k, a, b, cc, d) }, { k, v -> out += Mark(k, v) }, { k, a, b, rad -> c(k, a, b, rad) })
            r(wall, x, top, bw, h)
            r(if (wall == Ink.MID) Ink.PAPER else Ink.MID, x, top, bw, 4f)

            // windows on the floors above the shop
            var y = top + 11f
            var floor = 0
            val cols = if (bw >= 54f) 3 else 2
            val gap = (bw - cols * 11f) / (cols + 1)
            while (y + 13f <= ground - SHOP + 1f) {
                for (k in 0 until cols) {
                    val wx = x + gap + k * (11f + gap)
                    val lit = night && (i * 5 + floor * 3 + k * 2) % 3 != 0
                    r(if (lit) (if (wall == Ink.MARK) Ink.PAPER else Ink.MARK) else Ink.NIGHT, wx, y, 11f, 13f)
                    r(wall, wx + 5f, y, 1.2f, 13f)
                    r(if (wall == Ink.MID) Ink.PAPER else Ink.MID, wx - 1.5f, y + 13f, 14f, 2f)
                }
                y += 21f
                floor++
            }

            // sign board with the category's picture
            val sy = ground - SHOP + 5f
            r(Ink.NIGHT, x + 5f, sy, bw - 10f, 22f)
            Pictures.of(s.category)?.forEach { m ->
                val k = 18f / 24f
                val ox = x + bw / 2f - 9f
                val pts = FloatArray(m.points.size) { n -> m.points[n] * k + if (n % 2 == 0) ox else sy + 2f }
                val ink = when (m.ink) { Ink.ACCENT -> Ink.MARK; Ink.CUT -> Ink.NIGHT; else -> Ink.PAPER }
                out += Mark(ink, pts, m.radius * k)
            }

            // open shopfront, counter and people's goods, then a striped awning on top
            val ay = sy + 25f
            r(if (night && wall != Ink.MARK) Ink.MARK else Ink.NIGHT, x + 5f, ay, bw - 10f, ground - ay)
            val inside = if (night && wall != Ink.MARK) Ink.NIGHT else Ink.MARK
            for (k in 0 until 3) {
                val gx = x + 9f + k * (bw - 18f) / 3f
                r(inside, gx, ground - 14f - (k + i) % 2 * 3f, (bw - 18f) / 3f - 3f, 6f + (k + i) % 2 * 3f)
            }
            r(if (i % 2 == 0) Ink.RED else Ink.MID, x + 5f, ground - 8f, bw - 10f, 8f)
            val stripes = 6
            val stw = bw / stripes
            for (k in 0 until stripes) {
                val ink = if (k % 2 == 0) (if (i % 3 == 2) Ink.MARK else Ink.RED) else Ink.PAPER
                val ax = x + k * stw
                p(ink, ax, ay, ax + stw, ay, ax + stw, ay + 9f, ax + stw / 2f, ay + 12.5f, ax, ay + 9f)
            }
        }

        // pavement and road
        r(Ink.MID, 0f, ground, width, 3f)
        r(Ink.NIGHT, 0f, ground + 3f, width, ROAD - 3f)
        var d = 6f
        while (d < width) { r(Ink.PAPER, d, ground + 9f, 12f, 1.6f); d += 26f }
        return out
    }

    private fun roof(
        i: Int, x: Float, w: Float, top: Float,
        r: (Ink, Float, Float, Float, Float) -> Unit,
        p: (Ink, FloatArray) -> Unit,
        c: (Ink, Float, Float, Float) -> Unit
    ) {
        when (i % 5) {
            0 -> { // black water tank on a stand
                r(Ink.MID, x + 9f, top - 5f, 2f, 5f); r(Ink.MID, x + 23f, top - 5f, 2f, 5f)
                r(Ink.NIGHT, x + 7f, top - 17f, 20f, 12f); r(Ink.MID, x + 7f, top - 13f, 20f, 1.5f); r(Ink.NIGHT, x + 13f, top - 20f, 8f, 3f)
            }
            1 -> { // dish antenna
                r(Ink.PAPER, x + w - 16f, top - 11f, 2f, 11f); c(Ink.PAPER, x + w - 17f, top - 14f, 7f); c(Ink.MID, x + w - 15f, top - 15f, 4f)
            }
            2 -> { // washing on a line
                r(Ink.PAPER, x + 5f, top - 15f, 1.5f, 15f); r(Ink.PAPER, x + w - 7f, top - 15f, 1.5f, 15f); r(Ink.PAPER, x + 5f, top - 15f, w - 11f, 1f)
                r(Ink.RED, x + 11f, top - 14f, 9f, 10f); r(Ink.MARK, x + 24f, top - 14f, 7f, 8f); r(Ink.PAPER, x + 35f, top - 14f, 9f, 9f)
            }
            3 -> { // stair room and a flag
                r(Ink.MID, x + 6f, top - 14f, 20f, 14f); r(Ink.NIGHT, x + 12f, top - 9f, 7f, 9f)
                r(Ink.PAPER, x + w - 14f, top - 19f, 1.5f, 19f); p(Ink.RED, floatArrayOf(x + w - 12.5f, top - 19f, x + w - 2f, top - 15.5f, x + w - 12.5f, top - 12f))
            }
            else -> { // potted plants
                for (k in 0..2) {
                    val px = x + 7f + k * 16f
                    r(Ink.RED, px, top - 6f, 8f, 6f); p(Ink.MARK, floatArrayOf(px + 4f, top - 17f, px + 9f, top - 6f, px - 1f, top - 6f))
                }
            }
        }
    }
}

/** Draws the shapes, scaled so that one drawing unit is [unit] pixels. */
internal fun DrawScope.drawMarks(marks: List<Mark>, unit: Float, color: (Ink) -> Color) {
    for (m in marks) {
        val c = color(m.ink)
        val p = m.points
        if (m.radius > 0f) {
            drawCircle(c, m.radius * unit, Offset(p[0] * unit, p[1] * unit))
        } else {
            val path = Path()
            path.moveTo(p[0] * unit, p[1] * unit)
            for (i in 2 until p.size step 2) path.lineTo(p[i] * unit, p[i + 1] * unit)
            path.close()
            drawPath(path, c)
        }
    }
}
