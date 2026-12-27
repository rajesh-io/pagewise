package app.pagewise.core.readium

import app.pagewise.core.model.PublicationError
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Security hardening checks performed before opening or importing untrusted EPUB archives:
 * - Prevents zip-slip / path traversal entries (e.g., `../`, absolute paths, null bytes).
 * - Enforces maximum entry count, single-entry size, total uncompressed size, and compression ratio
 *   to neutralize zip-bomb archives.
 */
object EpubSecurityValidator {
    const val MAX_ENTRY_COUNT = 20_000
    const val MAX_SINGLE_ENTRY_BYTES = 128L * 1024L * 1024L // 128 MB
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 750L * 1024L * 1024L // 750 MB
    const val MAX_COMPRESSION_RATIO = 120.0

    data class ValidationResult(
        val isSafe: Boolean,
        val error: PublicationError? = null,
        val entryCount: Int = 0,
        val totalUncompressedBytes: Long = 0L,
    )

    fun isSafeZipEntryPath(entryName: String): Boolean {
        if (entryName.isBlank() || entryName.contains('\u0000')) return false
        if (entryName.startsWith("/") || entryName.startsWith("\\")) return false
        // Reject Windows drive prefixes like C:\ or C:/
        if (entryName.length >= 2 && entryName[1] == ':') return false
        val normalized = entryName.replace('\\', '/')
        return normalized.split('/').none { segment -> segment == ".." }
    }

    fun validateEpubFile(file: File): ValidationResult {
        if (!file.exists() || !file.isFile) {
            return ValidationResult(false, PublicationError.MissingFile("File missing: ${file.name}"))
        }
        return FileInputStream(file).use { validateEpubStream(it) }
    }

    fun validateEpubStream(inputStream: InputStream): ValidationResult {
        var entryCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(16 * 1024)

        return try {
            ZipInputStream(inputStream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRY_COUNT) {
                        return ValidationResult(
                            false,
                            PublicationError.SecurityBlocked("Archive exceeded max entry count ($MAX_ENTRY_COUNT)"),
                            entryCount = entryCount,
                            totalUncompressedBytes = totalBytes,
                        )
                    }
                    if (!isSafeZipEntryPath(entry.name)) {
                        return ValidationResult(
                            false,
                            PublicationError.SecurityBlocked("Unsafe archive path detected: ${entry.name}"),
                            entryCount = entryCount,
                            totalUncompressedBytes = totalBytes,
                        )
                    }

                    var entryBytes = 0L
                    while (true) {
                        val read = zip.read(buffer)
                        if (read == -1) break
                        entryBytes += read
                        totalBytes += read
                        if (entryBytes > MAX_SINGLE_ENTRY_BYTES) {
                            return ValidationResult(
                                false,
                                PublicationError.SecurityBlocked("Archive entry exceeded size limit: ${entry.name}"),
                                entryCount = entryCount,
                                totalUncompressedBytes = totalBytes,
                            )
                        }
                        if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            return ValidationResult(
                                false,
                                PublicationError.SecurityBlocked("Archive exceeded total uncompressed limit"),
                                entryCount = entryCount,
                                totalUncompressedBytes = totalBytes,
                            )
                        }
                    }

                    val compressed = entry.compressedSize
                    if (compressed > 0 && entryBytes > 1024 * 1024) {
                        val ratio = entryBytes.toDouble() / compressed.toDouble()
                        if (ratio > MAX_COMPRESSION_RATIO) {
                            return ValidationResult(
                                false,
                                PublicationError.SecurityBlocked("Suspicious compression ratio (${"%.1f".format(ratio)}:1) in ${entry.name}"),
                                entryCount = entryCount,
                                totalUncompressedBytes = totalBytes,
                            )
                        }
                    }
                    zip.closeEntry()
                }
            }
            if (entryCount == 0) {
                ValidationResult(false, PublicationError.CorruptFile("Empty or invalid ZIP archive"))
            } else {
                ValidationResult(true, entryCount = entryCount, totalUncompressedBytes = totalBytes)
            }
        } catch (t: Throwable) {
            ValidationResult(
                false,
                PublicationError.CorruptFile("Failed to validate archive: ${t.message ?: t::class.simpleName}"),
            )
        }
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
