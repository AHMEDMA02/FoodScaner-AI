package com.example.domain

import java.text.Normalizer
import java.util.Locale

object FoodNameDeduplicator {

    private val stopWords = setOf(
        "with", "and", "of", "the", "a", "an", "in", "on", "for",
        "de", "du", "des", "la", "le", "les", "avec", "et", "au", "aux",
        "و", "مع", "من", "في", "على", "عن"
    )

    private val arabicDiacriticsRegex = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonWordRegex = Regex("[^\\p{L}\\p{Nd}\\s]+")
    private val multiSpaceRegex = Regex("\\s+")

    fun normalizeKey(rawName: String): String {
        return tokenize(rawName).joinToString(" ")
    }

    fun tokenize(rawName: String): List<String> {
        if (rawName.isBlank()) return emptyList()
        var text = Normalizer.normalize(rawName.trim(), Normalizer.Form.NFKD)
        text = combiningMarksRegex.replace(text, "")
        text = arabicDiacriticsRegex.replace(text, "")
        text = normalizeArabicLetters(text)
        text = text.lowercase(Locale.ROOT)
        text = nonWordRegex.replace(text, " ")
        text = multiSpaceRegex.replace(text, " ").trim()
        if (text.isEmpty()) return emptyList()

        return text.split(' ')
            .asSequence()
            .map { token -> stripTokenAffixes(token) }
            .filter { token ->
                token.isNotBlank() &&
                    token !in stopWords &&
                    !token.all { it.isDigit() }
            }
            .distinct()
            .toList()
    }

    fun isDuplicateOverlap(candidateName: String, existingNames: Collection<String>): Boolean {
        val candidateTokens = tokenize(candidateName)
        if (candidateTokens.isEmpty()) return true
        val candidateSet = candidateTokens.toSet()
        val candidateJoined = candidateTokens.joinToString(" ")

        for (existing in existingNames) {
            val existingTokens = tokenize(existing)
            if (existingTokens.isEmpty()) continue
            val existingJoined = existingTokens.joinToString(" ")
            if (candidateJoined == existingJoined) return true

            val existingSet = existingTokens.toSet()
            if (candidateSet.containsAll(existingSet) || existingSet.containsAll(candidateSet)) {
                return true
            }
        }
        return false
    }

    private fun normalizeArabicLetters(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun stripTokenAffixes(token: String): String {
        var out = token
        // Strip Arabic definite article "ال" when root has at least 2 characters
        if (out.startsWith("ال") && out.length >= 4 && out.all { it in '\u0600'..'\u06FF' }) {
            out = out.substring(2)
        }
        // Normalize simple English/French plural trailing 's' (e.g. "eggs" -> "egg")
        if (out.length > 3 && out.endsWith('s') && out.all { it in 'a'..'z' } && !out.endsWith("ss")) {
            out = out.dropLast(1)
        }
        return out
    }
}
