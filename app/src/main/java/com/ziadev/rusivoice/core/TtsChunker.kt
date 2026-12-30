package com.ziadev.rusivoice.core

/**
 * TextToSpeech.speak() and synthesizeToFile() reject input longer than
 * TextToSpeech.getMaxSpeechInputLength() characters. This splits long text on
 * sentence boundaries where possible.
 */
object TtsChunker {

    private val SENTENCE_MARKS = charArrayOf('.', '!', '?', '…', '\n', '؛', '،')

    fun split(text: String, max: Int): List<String> {
        val limit = if (max < 200) 200 else max
        if (text.length <= limit) return listOf(text)

        val out = mutableListOf<String>()
        var rest = text
        while (rest.length > limit) {
            val window = rest.substring(0, limit)
            val sentenceEnd = window.indexOfLast { it in SENTENCE_MARKS }
            val space = window.lastIndexOf(' ')
            val cut = when {
                sentenceEnd > limit / 2 -> sentenceEnd + 1
                space > limit / 2 -> space
                else -> limit
            }
            out += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) out += rest
        return out.filter { it.isNotEmpty() }
    }
}
