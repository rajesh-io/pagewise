package app.pagewise.core.readium

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubSecurityValidatorTest {
    @Test
    fun isSafeZipEntryPath_blocksTraversalAndAbsolutePaths() {
        assertThat(EpubSecurityValidator.isSafeZipEntryPath("OEBPS/ch1.xhtml")).isTrue()
        assertThat(EpubSecurityValidator.isSafeZipEntryPath("mimetype")).isTrue()
        assertThat(EpubSecurityValidator.isSafeZipEntryPath("../evil.sh")).isFalse()
        assertThat(EpubSecurityValidator.isSafeZipEntryPath("OEBPS/../../etc/passwd")).isFalse()
        assertThat(EpubSecurityValidator.isSafeZipEntryPath("/etc/passwd")).isFalse()
        assertThat(EpubSecurityValidator.isSafeZipEntryPath("C:\\Windows\\System32")).isFalse()
        assertThat(EpubSecurityValidator.isSafeZipEntryPath("bad\u0000name.xhtml")).isFalse()
    }

    @Test
    fun validateEpubStream_acceptsValidZipAndRejectsZipSlip() {
        val goodZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zip ->
                zip.putNextEntry(ZipEntry("mimetype"))
                zip.write("application/epub+zip".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        assertThat(EpubSecurityValidator.validateEpubStream(ByteArrayInputStream(goodZip)).isSafe).isTrue()

        val evilZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zip ->
                zip.putNextEntry(ZipEntry("../pwned.txt"))
                zip.write("boom".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        assertThat(EpubSecurityValidator.validateEpubStream(ByteArrayInputStream(evilZip)).isSafe).isFalse()
    }
}
