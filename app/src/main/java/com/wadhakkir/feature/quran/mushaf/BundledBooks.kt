package com.wadhakkir.feature.quran.mushaf

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.InflaterInputStream

/**
 * A book that lies in the app, as `tools/build_word_books.py` packs it: each different text once, and for every place the number of its
 * text. Only the packed bytes stay in memory; a text is unpacked with the few hundred beside it when it is asked for, and the last
 * [keep] of these blocks stay open.
 */
class BundledBook(private val bytes: ByteArray, private val keep: Int = 3) {
    val places: Int
    val texts: Int
    /** The number of the first text of each block, and where the block begins. One more at the end closes the last. */
    private val first: IntArray
    private val starts: IntArray
    /** For each place 0, or 1 + the number of its text. */
    private val index: IntArray
    private val open = object : LinkedHashMap<Int, List<String>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, List<String>>): Boolean = size > keep
    }

    init {
        val head = ByteBuffer.wrap(bytes)
        if (bytes.size < 16 || ByteArray(4).also { head.get(it) }.toString(Charsets.US_ASCII) != "WZB1") throw IOException("not a book")
        places = head.int
        texts = head.int
        val blocks = head.int
        first = IntArray(blocks + 1)
        val lengths = IntArray(blocks) { i -> first[i] = head.int; head.int }
        first[blocks] = texts
        val indexLength = head.int
        val packedIndex = inflate(head.position(), indexLength)
        starts = IntArray(blocks + 1)
        starts[0] = head.position() + indexLength
        for (i in 0 until blocks) starts[i + 1] = starts[i] + lengths[i]
        if (starts[blocks] != bytes.size) throw IOException("the book is cut off")
        val at = intArrayOf(0)
        index = IntArray(places) { varint(packedIndex, at) }
    }

    private fun inflate(from: Int, length: Int): ByteArray = InflaterInputStream(ByteArrayInputStream(bytes, from, length)).use { it.readBytes() }

    private fun varint(data: ByteArray, at: IntArray): Int {
        var value = 0
        var shift = 0
        while (true) {
            val b = data[at[0]++].toInt()
            value = value or ((b and 127) shl shift)
            if (b and 128 == 0) return value
            shift += 7
        }
    }

    fun has(place: Int): Boolean = index[place] != 0

    /** The text of a place, counted from 0. Null when the book has nothing there. */
    @Synchronized
    fun text(place: Int): String? {
        val number = index[place] - 1
        if (number < 0) return null
        val block = first.binarySearch(number).let { if (it >= 0) it else -it - 2 }
        val texts = open.getOrPut(block) {
            val data = inflate(starts[block], starts[block + 1] - starts[block])
            val at = intArrayOf(0)
            List(first[block + 1] - first[block]) {
                val length = varint(data, at)
                String(data, at[0], length, Charsets.UTF_8).also { at[0] += length }
            }
        }
        return texts[number - first[block]]
    }

    companion object {
        fun assetOf(work: QuranWork): String = "quran/books/${work.id}.bin"
    }
}

/** What the books in the app say about a place of our own text. No server and no internet. */
class BundledTexts(private val layout: MushafLayout, private val open: (QuranWork) -> BundledBook) {
    fun note(work: QuranWork, surah: Int, ayah: Int, word: Int): NoteAnswer {
        val place = when (work.place) {
            QuranWork.Place.WORD -> layout.wordsBefore(surah, ayah) + word - 1
            QuranWork.Place.AYAH -> layout.ayatBefore(surah) + ayah - 1
            QuranWork.Place.SURAH -> surah - 1
            QuranWork.Place.PAGE -> throw IllegalArgumentException("${work.id} has pages")
        }
        val text = open(work).text(place) ?: return NoteAnswer.Nothing
        return NoteAnswer.Found(QuranNote(text, if (work.place == QuranWork.Place.WORD) layout.word(surah, ayah, word).orEmpty() else "", work.book.orEmpty(), "", ""))
    }

    companion object {
        private val kept = ConcurrentHashMap<QuranWork, BundledBook>()

        /** The books are read from the app once, when the first of them is asked. Call it away from the main thread. */
        fun of(context: Context, layout: MushafLayout): BundledTexts = BundledTexts(layout) { work ->
            kept.getOrPut(work) { BundledBook(context.assets.open(BundledBook.assetOf(work)).use { it.readBytes() }) }
        }
    }
}

/** The server and its source number «مَا لِيَ» as two words, in two ayat where our text has one. */
object SourcePlaces {
    fun word(surah: Int, ayah: Int, word: Int): Int = when {
        surah == 27 && ayah == 20 && word > 4 -> word + 1
        surah == 36 && ayah == 22 && word > 1 -> word + 1
        else -> word
    }
}
