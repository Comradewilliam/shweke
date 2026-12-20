package com.example.domain

data class SmsSegmentInfo(
    val unitCount: Int,
    val currentLimit: Int,
    val segmentCount: Int,
    val isUnicode: Boolean
)

object SmsSegmentCalculator {

    private val gsmBasicChars: Set<Char> = (
        "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?" +
            "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
        ).toSet()

    private val gsmExtensionChars: Set<Char> = setOf('^', '{', '}', '\\', '[', '~', ']', '|', '€')

    fun calculate(message: String): SmsSegmentInfo {
        if (message.isEmpty()) {
            return SmsSegmentInfo(
                unitCount = 0,
                currentLimit = 160,
                segmentCount = 1,
                isUnicode = false
            )
        }

        var isUnicode = false
        var gsmSeptets = 0
        for (ch in message) {
            when {
                ch in gsmBasicChars -> gsmSeptets += 1
                ch in gsmExtensionChars -> gsmSeptets += 2
                else -> {
                    isUnicode = true
                    break
                }
            }
        }

        return if (!isUnicode) {
            val segments = if (gsmSeptets <= 160) {
                1
            } else {
                (gsmSeptets + 152) / 153
            }
            val limit = if (segments == 1) 160 else segments * 153
            SmsSegmentInfo(
                unitCount = gsmSeptets,
                currentLimit = limit,
                segmentCount = segments,
                isUnicode = false
            )
        } else {
            val chars = message.length
            val segments = if (chars <= 70) {
                1
            } else {
                (chars + 66) / 67
            }
            val limit = if (segments == 1) 70 else segments * 67
            SmsSegmentInfo(
                unitCount = chars,
                currentLimit = limit,
                segmentCount = segments,
                isUnicode = true
            )
        }
    }
}
