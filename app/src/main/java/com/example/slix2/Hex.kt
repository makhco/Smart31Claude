package com.example.slix2

/** Small hex utilities used throughout the app. */
object Hex {

    /** Parse a hex string like "CF8B1B78" (spaces/colons allowed) into bytes. */
    fun parse(s: String): ByteArray {
        val clean = s.replace(" ", "").replace(":", "").trim()
        require(clean.length % 2 == 0) { "Hex string must have an even length: $s" }
        return ByteArray(clean.length / 2) { i ->
            val hi = clean[i * 2].digitToInt(16)
            val lo = clean[i * 2 + 1].digitToInt(16)
            ((hi shl 4) or lo).toByte()
        }
    }

    /** Bytes -> upper-case hex string, no separators. */
    fun toHex(b: ByteArray): String =
        b.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
}
