package com.example.domain

import com.example.model.EmergencyContact

object PhoneNumberNormalizer {

    /**
     * Strips whitespace, dashes, parentheses, and dots while preserving a single leading '+'.
     */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLeadingPlus = trimmed.startsWith("+")
        val digitsOnly = buildString {
            trimmed.forEach { ch ->
                if (ch.isDigit()) append(ch)
            }
        }
        if (digitsOnly.isEmpty()) return ""
        return if (hasLeadingPlus) "+$digitsOnly" else digitsOnly
    }

    /**
     * Validates that a normalized phone number contains 7 to 16 digits.
     */
    fun isValid(rawOrNormalized: String): Boolean {
        val normalized = normalize(rawOrNormalized)
        val digitsCount = normalized.count { it.isDigit() }
        return digitsCount in 7..16
    }

    /**
     * Checks whether the normalized candidate already exists in the saved contacts list.
     */
    fun isDuplicate(existing: List<EmergencyContact>, candidateRaw: String): Boolean {
        val candidate = normalize(candidateRaw)
        if (candidate.isEmpty()) return false
        return existing.any { normalize(it.phone) == candidate }
    }
}
