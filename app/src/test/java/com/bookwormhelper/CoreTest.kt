package com.bookwormhelper

import com.bookwormhelper.capture.BoardMonitor
import com.bookwormhelper.data.RejectedWords
import com.bookwormhelper.ocr.PixelImage
import com.bookwormhelper.ocr.TemplateStore
import com.bookwormhelper.ocr.TileRecognizer
import com.bookwormhelper.solver.Dictionary
import com.bookwormhelper.solver.WordSolver
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CoreTest {
    private val assets = File("src/main/assets")
    private fun solver(vararg words: String) = WordSolver(Dictionary(words.asSequence()))
    private fun tiles(s: String) = s.map { if (it == '_') null else if (it == 'Q') "QU" else it.toString() }

    private fun store(file: File? = null) =
        TemplateStore(File(assets, "glyphs.txt").readLines().asSequence(), file)

    /** Reads a binary PPM: "P6\n<w> <h>\n255\n" then RGB bytes. */
    private fun image(name: String): PixelImage {
        val bytes = javaClass.getResource("/$name.ppm")!!.readBytes()
        val header = String(bytes, 0, 30, Charsets.ISO_8859_1).split('\n').take(3)
        val (w, h) = header[1].split(' ').map { it.toInt() }
        val start = header.sumOf { it.length + 1 }
        fun at(i: Int) = bytes[start + i].toInt() and 255
        return PixelImage(w, h, IntArray(w * h) { at(it * 3) shl 16 or (at(it * 3 + 1) shl 8) or at(it * 3 + 2) })
    }

    private fun crop(im: PixelImage, dx: Int = 0, dy: Int = 0, grow: Int = 0): PixelImage {
        val w = im.width + 2 * grow
        val h = im.height + 2 * grow
        return PixelImage(w, h, IntArray(w * h) {
            val x = it % w + dx - grow
            val y = it / w + dy - grow
            if (x in 0 until im.width && y in 0 until im.height) im.argb[y * im.width + x] else 0xFF302010.toInt()
        })
    }

    @Test fun solverUsesEachTileOnce() {
        assertEquals(listOf("tat"), solver("tat", "tatt", "attar").solve(tiles("TAT")))
    }

    @Test fun solverSortsLongestThenAlphabetical() {
        assertEquals(listOf("stone", "tones", "nest", "one"),
            solver("one", "tones", "nest", "stone").solve(tiles("STONE")))
        assertEquals(listOf("stone"), solver("one", "stone").solve(tiles("STONE"), limit = 1))
    }

    @Test fun quIsOneTile() {
        val s = solver("queue", "quit", "qat", "suq")
        assertEquals(listOf("quit"), s.solve(tiles("QIT")))
        assertEquals(emptyList<String>(), s.solve(tiles("QEE")))
        assertEquals(listOf("queue"), s.solve(tiles("QEUE")))
        assertEquals(emptyList<String>(), s.solve(tiles("QATUS")))
    }

    @Test fun wildcardAndMissingTiles() {
        val s = solver("cat", "cute", "quit")
        assertEquals(listOf("cute", "cat"), s.solve(tiles("CT?E_A")))
        assertEquals(emptyList<String>(), s.solve(tiles("?IT")))
        assertEquals(listOf("quit"), s.solve(tiles("QI?")))
        assertEquals(emptyList<String>(), s.solve(tiles("____")))
    }

    @Test fun fullDictionaryMatchesBruteForceAndIsFast() {
        val dictionary = Dictionary((list("common") + list("rare")).asSequence())
        assertEquals(171_496, dictionary.words.size)
        val s = WordSolver(dictionary)
        for (board in BOARDS) {
            val counts = board.groupingBy { it.lowercaseChar() }.eachCount()
            val expected = dictionary.words.filter { w ->
                w.groupingBy { it }.eachCount().all { (c, n) -> n <= (counts[c] ?: 0) }
            }
            assertEquals(expected, s.solve(tiles(board), 200_000))
            println("$board -> ${expected.take(5)}")
        }
        val start = System.nanoTime()
        repeat(20) { s.solve(tiles(BOARDS[0])) }
        println("solve: ${(System.nanoTime() - start) / 20_000_000.0} ms")
    }

    private fun list(name: String) = File(assets, "words_$name.txt").readLines()

    @Test fun wordListsAreSortedAndSeparate() {
        for (name in listOf("common", "rare")) {
            assertEquals("$name must be pre-sorted", list(name), Dictionary(list(name).asSequence()).words.toList())
        }
        val common = list("common").toSet()
        val rare = list("rare").toSet()
        assertTrue(common.intersect(rare).isEmpty())
        assertTrue(common.containsAll(listOf("carriage", "musicology", "amputations", "croupier")))
        assertTrue(rare.containsAll(listOf("pirarucu", "ascogonium", "caliginous", "simoniacal")))
    }

    @Test fun excludedWordsAreReplacedByTheNextBest() {
        val s = solver("stone", "tones", "nest", "one")
        assertEquals(listOf("tones", "nest"), s.solve(tiles("STONE"), limit = 2, excluded = setOf("stone")))
    }

    @Test fun rejectedWordsPersistUndoAndClear() {
        val file = File.createTempFile("rejected", ".txt")
        try {
            RejectedWords(file).apply { add("stone"); add("nest"); add("nest"); remove("stone") }
            assertEquals(setOf("nest"), RejectedWords(file).all())
            RejectedWords(file).clear()
            assertEquals(emptySet<String>(), RejectedWords(file).all())
        } finally { file.delete() }
    }

    @Test fun readsEveryTileInRealScreenshots() {
        val r = TileRecognizer(store())
        for (board in BOARDS) {
            val read = r.read(crop(image(board)))
            assertEquals(board, read.joinToString("") { it.label ?: "_" })
            assertTrue("uncertain tiles in $board", read.all { it.certain })
        }
    }

    @Test fun toleratesImpreciseCalibration() {
        val r = TileRecognizer(store())
        for (board in BOARDS) {
            val im = image(board)
            for (percent in listOf(2, 3, 4)) {
                val d = im.width * percent / 100
                for ((dx, dy, g) in listOf(Triple(d, 0, 0), Triple(-d, 0, 0), Triple(0, d, 0), Triple(0, -d, 0),
                    Triple(d, d, 0), Triple(-d, -d, 0), Triple(0, 0, d), Triple(0, 0, -d))) {
                    val read = r.read(crop(im, dx, dy, g)).joinToString("") { it.label ?: "_" }
                    if (percent <= 3) assertEquals("off by $percent% ($dx,$dy,$g)", board, read)
                    else println("off by $percent% ($dx,$dy,$g): $board read as $read")
                }
            }
        }
    }

    @Test fun blankBoardReadsAsEmpty() {
        val blank = PixelImage(200, 200, IntArray(40_000) { 0xFFF0E0B0.toInt() })
        assertTrue(TileRecognizer(store()).read(blank).all { it.label == null })
    }

    @Test fun correctionsAreLearnedPersistedAndReplaceable() {
        val file = File.createTempFile("learned", ".txt")
        try {
            val board = crop(image(BOARDS[0]))
            val glyph = TileRecognizer(store(file)).read(board)[0].glyph!!
            store(file).learn("X", glyph)
            assertEquals("X", TileRecognizer(store(file)).read(board)[0].label)
            store(file).learn("V", glyph)
            assertEquals("V", TileRecognizer(store(file)).read(board)[0].label)
        } finally { file.delete() }
    }

    @Test fun monitorWaitsForSettledNewBoards() {
        val m = BoardMonitor()
        val a = tiles("ABCD"); val b = tiles("ABXY")
        assertFalse(m.accept(a)); assertTrue(m.accept(a)); assertFalse(m.accept(a))
        assertFalse(m.accept(b)); assertFalse(m.accept(a)) // flicker
        assertFalse(m.accept(b)); assertTrue(m.accept(b))
    }

    @Test fun monitorKeepsBoardWhileTilesArePicked() {
        val m = BoardMonitor()
        m.force(tiles("ABCD"))
        repeat(3) { assertFalse(m.accept(tiles("A__D"))) }
        assertFalse(m.accept(tiles("AXYD"))); assertTrue(m.accept(tiles("AXYD")))
    }

    private companion object {
        val BOARDS = listOf("VLSOCGUMIINAWOYI", "PETNEMAOTAENSUIW", "AAUPERWRGEIWCUOJ")
    }
}
