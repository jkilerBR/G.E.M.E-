package com.example.data

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Lossless GZIP compression and SHA-256 deduplication utilities for the
 * Compact Local Memory Database (CLMD).
 */
object MemoryCompression {

    private const val COMPRESS_THRESHOLD_BYTES = 280

    fun compressIfBeneficial(raw: String): String? {
        val bytes = raw.toByteArray(Charsets.UTF_8)
        if (bytes.size < COMPRESS_THRESHOLD_BYTES) return null
        return runCatching {
            val out = ByteArrayOutputStream()
            GZIPOutputStream(out).use { gzip ->
                gzip.write(bytes)
            }
            val compressed = out.toByteArray()
            val encoded = Base64.encodeToString(compressed, Base64.NO_WRAP)
            if (encoded.toByteArray(Charsets.UTF_8).size < bytes.size) {
                encoded
            } else {
                null
            }
        }.getOrNull()
    }

    fun decompress(encoded: String): String? {
        if (encoded.isBlank()) return null
        return runCatching {
            val compressed = Base64.decode(encoded, Base64.NO_WRAP)
            GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
                gzip.readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun dedupKey(namespace: String, text: String): String {
        val normalized = text
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
        return sha256Hex("$namespace|$normalized").take(24)
    }

    fun compressedSizeEstimateBytes(encoded: String?): Long {
        if (encoded.isNullOrBlank()) return 0L
        return (encoded.length * 3L) / 4L
    }
}
