package eu.kanade.tachiyomi.data.export

import android.util.Log
import com.hippo.unifile.UniFile
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class LibraryExporterTest {

    @TempDir
    lateinit var folder: File

    private val csv get() = File(folder, "komikku_library.csv")

    private val file = mockk<UniFile> {
        every { openInputStream() } answers { csv.inputStream() }
        // Opening a file to write it empties it
        every { openOutputStream() } answers { csv.outputStream() }
    }

    @BeforeEach
    fun setUp() {
        // XLog isn't initialized in tests, so logging falls back to Android's
        mockkStatic(Log::class)
        every { Log.println(any(), any(), any()) } returns 0
        every { Log.getStackTraceString(any()) } returns ""
        csv.writeText("an earlier, longer export")
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    @Test
    fun `an earlier export is replaced`() {
        LibraryExporter.replaceContent(file, "new export".toByteArray())

        csv.readText() shouldBe "new export"
    }

    @Test
    fun `an earlier export is put back when the new one can't be written`() {
        every { file.openOutputStream() } answers { fullStorage() } andThenAnswer { csv.outputStream() }

        shouldThrow<IOException> { LibraryExporter.replaceContent(file, "new export".toByteArray()) }
            .message shouldBe "No space left"

        csv.readText() shouldBe "an earlier, longer export"
    }

    @Test
    fun `an earlier export that wasn't touched is not written again`() {
        every { file.openOutputStream() } throws IOException("Provider died") andThenAnswer { fullStorage() }

        shouldThrow<IOException> { LibraryExporter.replaceContent(file, "new export".toByteArray()) }

        csv.readText() shouldBe "an earlier, longer export"
    }

    @Test
    fun `an earlier export that wasn't touched is not replaced by an incomplete copy`() {
        every { file.openInputStream() } answers { "an earlier".byteInputStream() } andThenAnswer { csv.inputStream() }
        every { file.openOutputStream() } throws IOException("Provider died") andThenAnswer { csv.outputStream() }

        shouldThrow<IOException> { LibraryExporter.replaceContent(file, "new export".toByteArray()) }

        csv.readText() shouldBe "an earlier, longer export"
    }

    @Test
    fun `an earlier export is put back when the provider still shows it after a failed write`() {
        val earlierExport = csv.readBytes()
        every { file.openInputStream() } answers { earlierExport.inputStream() }
        every { file.openOutputStream() } answers { fullStorage() } andThenAnswer { csv.outputStream() }

        shouldThrow<IOException> { LibraryExporter.replaceContent(file, "new export".toByteArray()) }

        csv.readText() shouldBe "an earlier, longer export"
    }

    @Test
    fun `an earlier export is put back when it can't be checked`() {
        every { file.openInputStream() } answers { csv.inputStream() } andThenThrows IOException("Provider died")
        every { file.openOutputStream() } answers {
            // UniFile can empty a file, then fail to open it
            csv.writeText("")
            throw IOException("No space left")
        } andThenAnswer { csv.outputStream() }

        shouldThrow<IOException> { LibraryExporter.replaceContent(file, "new export".toByteArray()) }

        csv.readText() shouldBe "an earlier, longer export"
    }

    @Test
    fun `the first error is reported when the earlier export can't be put back either`() {
        every { file.openOutputStream() } answers { fullStorage() } andThenThrows IOException("Provider died")

        val error = shouldThrow<IOException> { LibraryExporter.replaceContent(file, "new export".toByteArray()) }

        error.message shouldBe "No space left"
        error.suppressed.map { it.message } shouldBe listOf("Provider died")
    }

    @Test
    fun `a file that can't be read is still written`() {
        every { file.openInputStream() } throws IOException("Write only")

        LibraryExporter.replaceContent(file, "new export".toByteArray())

        csv.readText() shouldBe "new export"
    }

    @Test
    fun `a file too large to keep in memory is still replaced`() {
        val endless = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int = len
        }
        every { file.openInputStream() } returns endless

        LibraryExporter.replaceContent(file, "new export".toByteArray())

        csv.readText() shouldBe "new export"
    }

    // KMK -->
    @Test
    fun `csv export neutralizes formula injection prefixes`() {
        val manga = tachiyomi.domain.manga.model.Manga.create().copy(
            ogTitle = "=SUM(A1:A2)",
            ogAuthor = "+cmd|' /C calc'!A0",
            ogArtist = "@HYPERLINK(\"http://example.com\")",
        )
        val options = LibraryExporter.ExportOptions(
            includeTitle = true,
            includeAuthor = true,
            includeArtist = true,
        )

        LibraryExporter.generateCsvData(listOf(manga), options) shouldBe
            "'=SUM(A1:A2),'+cmd|' /C calc'!A0,\"'@HYPERLINK(\"\"http://example.com\"\")\""
    }

    @Test
    fun `csv export neutralizes leading dash, tab, and carriage return prefixes`() {
        val manga = tachiyomi.domain.manga.model.Manga.create().copy(
            ogTitle = "-1+1",
            ogAuthor = "\t=1+1",
            ogArtist = "\r=1+1",
        )
        val options = LibraryExporter.ExportOptions(
            includeTitle = true,
            includeAuthor = true,
            includeArtist = true,
        )

        LibraryExporter.generateCsvData(listOf(manga), options) shouldBe
            "'-1+1,'\t=1+1,\"'\r=1+1\""
    }

    @Test
    fun `csv export leaves normal titles untouched`() {
        val manga = tachiyomi.domain.manga.model.Manga.create().copy(
            ogTitle = "One Piece",
            ogAuthor = "Oda, Eiichiro",
            ogArtist = "",
        )
        val options = LibraryExporter.ExportOptions(
            includeTitle = true,
            includeAuthor = true,
            includeArtist = true,
        )

        LibraryExporter.generateCsvData(listOf(manga), options) shouldBe
            "One Piece,\"Oda, Eiichiro\","
    }
    // KMK <--

    /** Writes a part of the content, then fails. */
    private fun fullStorage(): OutputStream = object : FilterOutputStream(csv.outputStream()) {
        override fun write(b: ByteArray) {
            out.write(b, 0, b.size / 2)
            throw IOException("No space left")
        }
    }
}
