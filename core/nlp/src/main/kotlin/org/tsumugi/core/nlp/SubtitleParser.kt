package org.tsumugi.core.nlp

import org.tsumugi.core.model.SubtitleCue

/**
 * Pure-Kotlin parser for `.srt` and `.ass`/`.ssa` Japanese subtitle files.
 * Strips styling override blocks (`{\an8}`, `{\pos(...)}`) and HTML tags cleanly.
 */
object SubtitleParser {

    private val SRT_TIME_RE = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val ASS_TIME_RE = Regex("""(\d+):(\d{2}):(\d{2})\.(\d{2})""")
    private val ASS_TAGS_RE = Regex("""\{[^}]*\}""")
    private val HTML_TAGS_RE = Regex("""<[^>]*>""")

    fun parse(rawText: String, fileName: String = ""): List<SubtitleCue> {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()
        val isAss = fileName.endsWith(".ass", true) ||
            fileName.endsWith(".ssa", true) ||
            cleaned.contains("[Events]")
        return if (isAss) parseAss(cleaned) else parseSrt(cleaned)
    }

    fun parseSrt(text: String): List<SubtitleCue> {
        val blocks = text.replace("\r\n", "\n").split(Regex("\n{2,}"))
        val cues = mutableListOf<SubtitleCue>()
        var idx = 0

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            val timeLineIdx = lines.indexOfFirst { SRT_TIME_RE.containsMatchIn(it) }
            if (timeLineIdx < 0) continue

            val m = SRT_TIME_RE.find(lines[timeLineIdx]) ?: continue
            val startMs = toMillis(
                m.groupValues[1].toLong(),
                m.groupValues[2].toLong(),
                m.groupValues[3].toLong(),
                m.groupValues[4].padEnd(3, '0').toLong(),
            )
            val endMs = toMillis(
                m.groupValues[5].toLong(),
                m.groupValues[6].toLong(),
                m.groupValues[7].toLong(),
                m.groupValues[8].padEnd(3, '0').toLong(),
            )
            val body = lines.drop(timeLineIdx + 1)
                .joinToString("\n")
                .replace(HTML_TAGS_RE, "")
                .trim()

            if (body.isNotEmpty()) {
                cues.add(SubtitleCue(index = idx++, startMs = startMs, endMs = endMs, text = body))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun parseAss(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        var idx = 0
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("Dialogue:")) continue
            val payload = line.removePrefix("Dialogue:").trim()
            // Standard ASS Dialogue has 9 commas before Text field:
            // Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            val parts = payload.split(',', limit = 10)
            if (parts.size < 10) continue

            val startMs = parseAssTimestamp(parts[1].trim()) ?: continue
            val endMs = parseAssTimestamp(parts[2].trim()) ?: continue
            val body = parts[9]
                .replace(ASS_TAGS_RE, "")
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ")
                .trim()

            if (body.isNotEmpty()) {
                cues.add(SubtitleCue(index = idx++, startMs = startMs, endMs = endMs, text = body))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun activeCueAt(cues: List<SubtitleCue>, positionMs: Long): SubtitleCue? =
        cues.firstOrNull { positionMs in it.startMs..it.endMs }

    private fun parseAssTimestamp(ts: String): Long? {
        val m = ASS_TIME_RE.find(ts) ?: return null
        val h = m.groupValues[1].toLong()
        val min = m.groupValues[2].toLong()
        val s = m.groupValues[3].toLong()
        val cs = m.groupValues[4].toLong() * 10L
        return toMillis(h, min, s, cs)
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long =
        ((h * 60L + m) * 60L + s) * 1000L + ms
}
