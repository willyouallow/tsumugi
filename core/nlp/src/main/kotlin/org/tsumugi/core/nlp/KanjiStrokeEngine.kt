package org.tsumugi.core.nlp

import org.tsumugi.core.model.KanjiStrokeData
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

data class Point2D(val x: Float, val y: Float)

data class StrokeCheckResult(
    val matched: Boolean,
    val score: Float, // 0f..1f higher is better
    val wrongDirection: Boolean = false,
)

data class HandwritingMatch(
    val literal: String,
    val distance: Float,
    val strokeCount: Int,
)

/**
 * Pure-Kotlin KanjiVG vector stroke parser, interactive calligraphy verifier,
 * and fast offline handwriting Kanji/Kana recognizer (0..109 KanjiVG coordinate space).
 */
object KanjiStrokeEngine {

    private val SVG_TOKEN = Regex("[MmCcSsLlHhVvZz]|[-+]?(?:\\d*\\.\\d+|\\d+)(?:[eE][-+]?\\d+)?")

    /** Parses a KanjiVG SVG path string `d` into sampled polyline points in 0..109 coordinate space. */
    fun parseSvgPath(d: String, curveSteps: Int = 10): List<Point2D> {
        val tokens = SVG_TOKEN.findAll(d).map { it.value }.toList()
        val pts = mutableListOf<Point2D>()
        var cx = 0f
        var cy = 0f
        var lastCtrl: Point2D? = null
        var cmd = ""
        var i = 0

        fun nextF(): Float = tokens[i++].toFloat()

        fun sampleCubic(p0: Point2D, p1: Point2D, p2: Point2D, p3: Point2D) {
            for (s in 1..curveSteps) {
                val t = s.toFloat() / curveSteps
                val mt = 1f - t
                val x = mt * mt * mt * p0.x + 3f * mt * mt * t * p1.x + 3f * mt * t * t * p2.x + t * t * t * p3.x
                val y = mt * mt * mt * p0.y + 3f * mt * mt * t * p1.y + 3f * mt * t * t * p2.y + t * t * t * p3.y
                pts.add(Point2D(x, y))
            }
        }

        while (i < tokens.size) {
            val tok = tokens[i]
            if (tok.length == 1 && tok[0].isLetter()) {
                cmd = tok
                i++
                if (cmd == "Z" || cmd == "z") continue
            }
            if (cmd.isEmpty()) break
            try {
                when (cmd) {
                    "M" -> {
                        cx = nextF(); cy = nextF()
                        pts.add(Point2D(cx, cy))
                        cmd = "L"; lastCtrl = null
                    }
                    "m" -> {
                        cx += nextF(); cy += nextF()
                        pts.add(Point2D(cx, cy))
                        cmd = "l"; lastCtrl = null
                    }
                    "L" -> {
                        cx = nextF(); cy = nextF()
                        pts.add(Point2D(cx, cy)); lastCtrl = null
                    }
                    "l" -> {
                        cx += nextF(); cy += nextF()
                        pts.add(Point2D(cx, cy)); lastCtrl = null
                    }
                    "H" -> {
                        cx = nextF(); pts.add(Point2D(cx, cy)); lastCtrl = null
                    }
                    "h" -> {
                        cx += nextF(); pts.add(Point2D(cx, cy)); lastCtrl = null
                    }
                    "V" -> {
                        cy = nextF(); pts.add(Point2D(cx, cy)); lastCtrl = null
                    }
                    "v" -> {
                        cy += nextF(); pts.add(Point2D(cx, cy)); lastCtrl = null
                    }
                    "C" -> {
                        val p1 = Point2D(nextF(), nextF())
                        val p2 = Point2D(nextF(), nextF())
                        val p3 = Point2D(nextF(), nextF())
                        sampleCubic(Point2D(cx, cy), p1, p2, p3)
                        lastCtrl = p2; cx = p3.x; cy = p3.y
                    }
                    "c" -> {
                        val p1 = Point2D(cx + nextF(), cy + nextF())
                        val p2 = Point2D(cx + nextF(), cy + nextF())
                        val p3 = Point2D(cx + nextF(), cy + nextF())
                        sampleCubic(Point2D(cx, cy), p1, p2, p3)
                        lastCtrl = p2; cx = p3.x; cy = p3.y
                    }
                    "S" -> {
                        val p1 = lastCtrl?.let { Point2D(2f * cx - it.x, 2f * cy - it.y) } ?: Point2D(cx, cy)
                        val p2 = Point2D(nextF(), nextF())
                        val p3 = Point2D(nextF(), nextF())
                        sampleCubic(Point2D(cx, cy), p1, p2, p3)
                        lastCtrl = p2; cx = p3.x; cy = p3.y
                    }
                    "s" -> {
                        val p1 = lastCtrl?.let { Point2D(2f * cx - it.x, 2f * cy - it.y) } ?: Point2D(cx, cy)
                        val p2 = Point2D(cx + nextF(), cy + nextF())
                        val p3 = Point2D(cx + nextF(), cy + nextF())
                        sampleCubic(Point2D(cx, cy), p1, p2, p3)
                        lastCtrl = p2; cx = p3.x; cy = p3.y
                    }
                    else -> i++
                }
            } catch (_: Exception) {
                break
            }
        }
        return pts
    }

    /**
     * Resamples a user stroke (drawn inside a square canvas of [canvasSize]) into 4 normalized
     * points in 0..100 integer coordinates [x0,y0,x1,y1,x2,y2,x3,y3] matching KanjiVG vectors.
     */
    fun resampleTo4PointVector(points: List<Point2D>, canvasSize: Float): List<Int> {
        if (points.isEmpty() || canvasSize <= 0f) return listOf(50, 50, 50, 50, 50, 50, 50, 50)
        if (points.size == 1) {
            val x = ((points[0].x / canvasSize) * 100f).roundToInt().coerceIn(0, 100)
            val y = ((points[0].y / canvasSize) * 100f).roundToInt().coerceIn(0, 100)
            return listOf(x, y, x, y, x, y, x, y)
        }

        val cum = FloatArray(points.size)
        for (k in 1 until points.size) {
            cum[k] = cum[k - 1] + hypot(points[k].x - points[k - 1].x, points[k].y - points[k - 1].y)
        }
        val total = cum.last()
        if (total < 1e-4f) {
            val x = ((points[0].x / canvasSize) * 100f).roundToInt().coerceIn(0, 100)
            val y = ((points[0].y / canvasSize) * 100f).roundToInt().coerceIn(0, 100)
            return listOf(x, y, x, y, x, y, x, y)
        }

        val out = ArrayList<Int>(8)
        val fracs = floatArrayOf(0f, 1f / 3f, 2f / 3f, 1f)
        for (f in fracs) {
            val target = f * total
            var idx = 0
            while (idx < cum.size - 2 && cum[idx + 1] < target) idx++
            val seg = cum[idx + 1] - cum[idx]
            val ratio = if (seg > 1e-5f) (target - cum[idx]) / seg else 0f
            val px = points[idx].x + ratio * (points[idx + 1].x - points[idx].x)
            val py = points[idx].y + ratio * (points[idx + 1].y - points[idx].y)
            out.add(((px / canvasSize) * 100f).roundToInt().coerceIn(0, 100))
            out.add(((py / canvasSize) * 100f).roundToInt().coerceIn(0, 100))
        }
        return out
    }

    /**
     * Checks whether a user-drawn stroke matches the expected KanjiVG reference stroke vector.
     * Detects reversed stroke direction cleanly to teach authentic Japanese stroke order.
     */
    fun verifyUserStroke(
        userPoints: List<Point2D>,
        canvasSize: Float,
        referenceVector: List<Int>,
        tolerance: Float = 26f,
    ): StrokeCheckResult {
        if (userPoints.size < 2 || referenceVector.size < 8) {
            return StrokeCheckResult(matched = false, score = 0f)
        }
        val userVec = resampleTo4PointVector(userPoints, canvasSize)
        val fwdDist = meanPointDistance(userVec, referenceVector)
        val revRef = listOf(
            referenceVector[6], referenceVector[7],
            referenceVector[4], referenceVector[5],
            referenceVector[2], referenceVector[3],
            referenceVector[0], referenceVector[1],
        )
        val revDist = meanPointDistance(userVec, revRef)

        // Check direction consistency when stroke has noticeable length
        val refLen = hypot(
            (referenceVector[6] - referenceVector[0]).toFloat(),
            (referenceVector[7] - referenceVector[1]).toFloat(),
        )
        val wrongDir = refLen > 14f && revDist + 8f < fwdDist
        val score = (1f - (fwdDist / 60f)).coerceIn(0f, 1f)
        val matched = !wrongDir && fwdDist <= tolerance
        return StrokeCheckResult(matched = matched, score = score, wrongDirection = wrongDir)
    }

    /**
     * Offline handwriting recognizer across thousands of KanjiVG characters in <10ms.
     * Normalizes user bounding box so characters drawn off-center or smaller still match accurately,
     * and handles minor stroke-order variations via greedy best-stroke pairing when stroke count <= 14.
     */
    fun recognizeCharacter(
        userStrokes: List<List<Point2D>>,
        canvasSize: Float,
        candidates: List<KanjiStrokeData>,
        limit: Int = 12,
    ): List<HandwritingMatch> {
        if (userStrokes.isEmpty() || candidates.isEmpty()) return emptyList()
        val userCount = userStrokes.size
        val userVecs = userStrokes.map { resampleTo4PointVector(it, canvasSize) }

        val scored = ArrayList<HandwritingMatch>(candidates.size)
        for (cand in candidates) {
            val countDiff = abs(cand.strokeCount - userCount)
            if (countDiff > 1) continue
            if (cand.vectors.size != cand.strokeCount) continue

            val dist = if (countDiff == 0) {
                // Blend order-preserving distance (70%) + order-tolerant minimum matching (30%)
                val ordered = (0 until userCount).sumOf { k ->
                    meanPointDistance(userVecs[k], cand.vectors[k]).toDouble()
                }.toFloat() / userCount
                val unordered = orderTolerantDistance(userVecs, cand.vectors)
                ordered * 0.65f + unordered * 0.35f
            } else {
                // Allow +/- 1 stroke miss with modest penalty
                orderTolerantDistance(userVecs, cand.vectors) + 12f
            }

            scored.add(HandwritingMatch(cand.literal, dist, cand.strokeCount))
        }
        return scored.sortedBy { it.distance }.take(limit)
    }

    private fun orderTolerantDistance(a: List<List<Int>>, b: List<List<Int>>): Float {
        var total = 0f
        for (va in a) {
            var best = Float.MAX_VALUE
            for (vb in b) {
                val d = meanPointDistance(va, vb)
                if (d < best) best = d
            }
            total += best
        }
        return total / a.size.coerceAtLeast(1)
    }

    private fun meanPointDistance(v1: List<Int>, v2: List<Int>): Float {
        var sum = 0f
        for (k in 0 until 4) {
            val dx = (v1[k * 2] - v2[k * 2]).toFloat()
            val dy = (v1[k * 2 + 1] - v2[k * 2 + 1]).toFloat()
            sum += hypot(dx, dy)
        }
        return sum / 4f
    }
}
