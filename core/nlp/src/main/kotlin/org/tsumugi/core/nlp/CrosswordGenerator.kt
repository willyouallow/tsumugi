package org.tsumugi.core.nlp

import kotlin.random.Random

/**
 * Generates authentic Japanese Hiragana Crossword puzzles (J-Crosswords, inspired by Renshuu)
 * directly from any pool of user vocabulary (FSRS / JLPT / textbook list).
 */
object CrosswordGenerator {

    enum class Direction { ACROSS, DOWN }

    data class WordSeed(
        val expression: String,
        val reading: String,
        val clueRu: String,
        val clueEn: String,
    )

    data class PlacedWord(
        val number: Int,
        val direction: Direction,
        val row: Int,
        val col: Int,
        val reading: String,
        val expression: String,
        val clueRu: String,
        val clueEn: String,
    )

    data class CrosswordPuzzle(
        val rows: Int,
        val cols: Int,
        /** Target Hiragana character per cell, or null if black/empty cell. */
        val solutionGrid: List<List<Char?>>,
        /** Clue numbers displayed at word start cells (row, col) -> number. */
        val startNumbers: Map<Pair<Int, Int>, Int>,
        val cluesAcross: List<PlacedWord>,
        val cluesDown: List<PlacedWord>,
        /** Shuffled Hiragana tile bank so users can solve without a Japanese keyboard. */
        val tileBank: List<Char>,
    )

    fun generate(
        seeds: List<WordSeed>,
        maxWords: Int = 6,
        rng: Random = Random.Default,
    ): CrosswordPuzzle? {
        val cleaned = seeds
            .map {
                it.copy(
                    reading = KanaUtils.katakanaToHiragana(it.reading)
                        .filter { ch -> KanaUtils.isHiragana(ch) }
                )
            }
            .filter { it.reading.length in 2..6 }
            .distinctBy { it.reading }
            .shuffled(rng)
            .sortedByDescending { it.reading.length }
            .take(40)

        if (cleaned.size < 2) return null

        // Virtual coordinate grid: (row, col) -> Char
        val board = LinkedHashMap<Pair<Int, Int>, Char>()
        val placed = mutableListOf<PlacedWord>()

        // Place anchor word horizontally at row 0
        val anchor = cleaned.first()
        for (i in anchor.reading.indices) {
            board[0 to i] = anchor.reading[i]
        }
        placed.add(
            PlacedWord(
                number = 0,
                direction = Direction.ACROSS,
                row = 0,
                col = 0,
                reading = anchor.reading,
                expression = anchor.expression,
                clueRu = anchor.clueRu,
                clueEn = anchor.clueEn,
            )
        )

        val remaining = cleaned.drop(1).toMutableList()
        var progress = true
        while (placed.size < maxWords && progress && remaining.isNotEmpty()) {
            progress = false
            val iter = remaining.iterator()
            while (iter.hasNext() && placed.size < maxWords) {
                val cand = iter.next()
                val placement = findValidPlacement(board, cand)
                if (placement != null) {
                    val (dir, r0, c0) = placement
                    for (i in cand.reading.indices) {
                        val rr = if (dir == Direction.DOWN) r0 + i else r0
                        val cc = if (dir == Direction.ACROSS) c0 + i else c0
                        board[rr to cc] = cand.reading[i]
                    }
                    placed.add(
                        PlacedWord(
                            number = 0,
                            direction = dir,
                            row = r0,
                            col = c0,
                            reading = cand.reading,
                            expression = cand.expression,
                            clueRu = cand.clueRu,
                            clueEn = cand.clueEn,
                        )
                    )
                    iter.remove()
                    progress = true
                }
            }
        }

        if (placed.size < 2) return null

        // Normalize bounding box to 0..rows-1, 0..cols-1
        val minRow = board.keys.minOf { it.first }
        val maxRow = board.keys.maxOf { it.first }
        val minCol = board.keys.minOf { it.second }
        val maxCol = board.keys.maxOf { it.second }
        val rows = maxRow - minRow + 1
        val cols = maxCol - minCol + 1

        val grid = List(rows) { r ->
            List(cols) { c ->
                board[(r + minRow) to (c + minCol)]
            }
        }

        val shifted = placed.map {
            it.copy(row = it.row - minRow, col = it.col - minCol)
        }

        // Standard crossword numbering (top-to-bottom, left-to-right)
        val startCells = shifted.map { it.row to it.col }.distinct()
            .sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        val numberMap = startCells.mapIndexed { idx, coord -> coord to (idx + 1) }.toMap()

        val numbered = shifted.map { w -> w.copy(number = numberMap[w.row to w.col] ?: 1) }
        val across = numbered.filter { it.direction == Direction.ACROSS }.sortedBy { it.number }
        val down = numbered.filter { it.direction == Direction.DOWN }.sortedBy { it.number }

        val uniqueChars = board.values.toList().shuffled(rng)

        return CrosswordPuzzle(
            rows = rows,
            cols = cols,
            solutionGrid = grid,
            startNumbers = numberMap,
            cluesAcross = across,
            cluesDown = down,
            tileBank = uniqueChars,
        )
    }

    private fun findValidPlacement(
        board: Map<Pair<Int, Int>, Char>,
        seed: WordSeed,
    ): Triple<Direction, Int, Int>? {
        val word = seed.reading
        val candidates = mutableListOf<Triple<Direction, Int, Int>>()

        for ((coord, boardCh) in board) {
            val (br, bc) = coord
            for (i in word.indices) {
                if (word[i] != boardCh) continue
                // Try placing vertically through (br, bc)
                val downR = br - i
                if (canPlace(board, word, Direction.DOWN, downR, bc)) {
                    candidates.add(Triple(Direction.DOWN, downR, bc))
                }
                // Try placing horizontally through (br, bc)
                val acrossC = bc - i
                if (canPlace(board, word, Direction.ACROSS, br, acrossC)) {
                    candidates.add(Triple(Direction.ACROSS, br, acrossC))
                }
            }
        }
        return candidates.firstOrNull()
    }

    private fun canPlace(
        board: Map<Pair<Int, Int>, Char>,
        word: String,
        dir: Direction,
        startR: Int,
        startC: Int,
    ): Boolean {
        var intersections = 0
        // Cell immediately before start and after end must be empty
        val before = if (dir == Direction.ACROSS) startR to (startC - 1) else (startR - 1) to startC
        val after = if (dir == Direction.ACROSS) startR to (startC + word.length) else (startR + word.length) to startC
        if (board.containsKey(before) || board.containsKey(after)) return false

        for (i in word.indices) {
            val r = if (dir == Direction.DOWN) startR + i else startR
            val c = if (dir == Direction.ACROSS) startC + i else startC
            val existing = board[r to c]
            if (existing != null) {
                if (existing != word[i]) return false
                intersections += 1
            } else {
                // Non-intersecting cells must not touch parallel letters on either side
                val side1 = if (dir == Direction.ACROSS) (r - 1) to c else r to (c - 1)
                val side2 = if (dir == Direction.ACROSS) (r + 1) to c else r to (c + 1)
                if (board.containsKey(side1) || board.containsKey(side2)) return false
            }
        }

        // Reject completely overlapping or non-intersecting placements, and keep grid compact (<= 9x9)
        if (intersections == 0 || intersections == word.length) return false
        val allRows = board.keys.map { it.first } + listOf(startR, if (dir == Direction.DOWN) startR + word.lastIndex else startR)
        val allCols = board.keys.map { it.second } + listOf(startC, if (dir == Direction.ACROSS) startC + word.lastIndex else startC)
        if ((allRows.max() - allRows.min() + 1) > 9 || (allCols.max() - allCols.min() + 1) > 9) return false
        return true
    }
}
