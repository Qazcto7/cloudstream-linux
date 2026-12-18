package android.util

import java.util.Base64 as JBase64

/** `android.util.Base64` backed by `java.util.Base64`. */
object Base64 {
    const val DEFAULT = 0
    const val NO_PADDING = 1
    const val NO_WRAP = 2
    const val CRLF = 4
    const val URL_SAFE = 8
    const val NO_CLOSE = 16

    @JvmStatic
    fun encodeToString(input: ByteArray?, flags: Int): String {
        if (input == null) return ""
        val encoder = if (flags and URL_SAFE != 0) {
            JBase64.getUrlEncoder()
        } else {
            JBase64.getEncoder()
        }.let { if (flags and NO_PADDING != 0) it.withoutPadding() else it }
        val encoded = encoder.encodeToString(input)
        if (flags and NO_WRAP != 0) return encoded
        val separator = if (flags and CRLF != 0) "\r\n" else "\n"
        return buildString {
            var index = 0
            while (index + 76 < encoded.length) {
                append(encoded, index, index + 76).append(separator)
                index += 76
            }
            append(encoded, index, encoded.length).append(separator)
        }
    }

    @JvmStatic
    fun encode(input: ByteArray?, flags: Int): ByteArray? {
        if (input == null) return null
        return encodeToString(input, flags).toByteArray(Charsets.US_ASCII)
    }

    @JvmStatic
    fun decode(str: String?, flags: Int): ByteArray = decodeString(
        str ?: throw NullPointerException("Base64 input is null"),
        flags,
    )

    @JvmStatic
    fun decode(input: ByteArray?, flags: Int): ByteArray = decodeBytes(
        input ?: throw NullPointerException("Base64 input is null"),
        flags,
    )

    private fun decodeBytes(bytes: ByteArray, flags: Int): ByteArray =
        decodeString(String(bytes, Charsets.US_ASCII), flags)

    private fun decodeString(input: String, flags: Int): ByteArray {
        val cleaned = buildString(input.length) {
            for (char in input) {
                if (!char.isWhitespace()) append(char)
            }
        }
        val decoder = if (flags and URL_SAFE != 0) {
            JBase64.getUrlDecoder()
        } else {
            JBase64.getDecoder()
        }
        return decoder.decode(cleaned)
    }
}
