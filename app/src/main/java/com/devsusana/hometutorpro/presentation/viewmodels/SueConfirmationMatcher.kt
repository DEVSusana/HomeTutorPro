package com.devsusana.hometutorpro.presentation.viewmodels

import java.text.Normalizer

/**
 * Accent-insensitive whole-word matcher for SUE user confirmation responses ("sí" / "no").
 */
internal object SueConfirmationMatcher {

    private val AFFIRMATIVE_WORDS = setOf(
        "sí", "si", "yes", "confirmar", "confirmo", "ok", "vale", "correcto", "adelante", "de acuerdo",
        "claro", "por supuesto", "sisi", "sísí", "efectivamente", "acepto", "aceptar", "okey", "okay"
    )
    private val NEGATIVE_WORDS = setOf(
        "no", "nope", "negativo", "olvídalo", "olvida", "déjalo", "dejalo",
        "cancelar", "cancela", "abortar", "aborta", "nada"
    )

    fun isAffirmative(text: String): Boolean = containsWord(text, AFFIRMATIVE_WORDS)

    fun isNegative(text: String): Boolean = containsWord(text, NEGATIVE_WORDS)

    private fun stripAccents(str: String): String {
        val normalized = Normalizer.normalize(str, Normalizer.Form.NFD)
        return normalized.replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
    }

    private fun containsWord(text: String, words: Set<String>): Boolean {
        val normalizedText = stripAccents(text.lowercase())
        val textTokens = normalizedText.split("\\s+".toRegex())
            .map { it.trim(',', '.', '!', '?', ';', ':', '¿', '¡', '«', '»') }
        return words.any { word ->
            val normalizedWord = stripAccents(word.lowercase())
            if (normalizedWord.contains(' ')) {
                normalizedWord in normalizedText
            } else {
                normalizedWord in textTokens
            }
        }
    }
}
