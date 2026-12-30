package com.ziadev.rusivoice

import com.ziadev.rusivoice.core.TtsChunker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsChunkerTest {

    @Test
    fun shortTextStaysWhole() {
        val text = "Привет, как дела?"
        assertEquals(listOf(text), TtsChunker.split(text, 100))
    }

    @Test
    fun longTextIsSplitUnderTheLimit() {
        val text = buildString {
            repeat(40) { append("Это длинное предложение для проверки. ") }
        }
        val parts = TtsChunker.split(text, 200)
        assertTrue(parts.size > 1)
        parts.forEach { assertTrue(it.length <= 200) }
        assertEquals(
            text.replace(" ", ""),
            parts.joinToString("").replace(" ", "")
        )
    }

    @Test
    fun tinyLimitIsRaisedToASafeMinimum() {
        val parts = TtsChunker.split("a".repeat(500), 10)
        assertTrue(parts.all { it.length <= 200 })
    }
}
