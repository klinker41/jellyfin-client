package com.makd.afinity.data.books

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class BookContainer {
    PDF,
    ZIP,
    UNKNOWN,
}

object BookFileSniffer {
    fun detect(file: File): BookContainer {
        val header = ByteArray(HEADER_BYTES)
        val read = file.inputStream().use { it.read(header) }
        if (read <= 0) return BookContainer.UNKNOWN
        return when {
            header.startsWith("%PDF") -> BookContainer.PDF
            header.startsWith("PK") -> BookContainer.ZIP
            else -> BookContainer.UNKNOWN
        }
    }

    private fun ByteArray.startsWith(prefix: String): Boolean =
        startsWith(prefix.toByteArray(Charsets.US_ASCII))

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private const val HEADER_BYTES = 8
}

interface BookPageSource : Closeable {
    val pageCount: Int

    suspend fun page(index: Int): File

    suspend fun thumbnail(index: Int): File = page(index)
}

class PdfPageSource
private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    private val cacheDir: File,
    private val targetWidth: Int,
) : BookPageSource {
    private val lock = Mutex()

    override val pageCount: Int = renderer.pageCount

    override suspend fun page(index: Int): File = render(index, targetWidth)

    override suspend fun thumbnail(index: Int): File = render(index, THUMBNAIL_WIDTH)

    suspend fun pageText(index: Int): String = lock.withLock {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13
        ) {
            withContext(Dispatchers.IO) {
                renderer.openPage(index).use { page ->
                    page.textContents.joinToString(" ") { it.text.orEmpty() }
                }
            }
        } else {
            ""
        }
    }

    suspend fun hasText(): Boolean {
        for (index in 0 until minOf(pageCount, TEXT_PROBE_PAGES)) {
            if (pageText(index).isNotBlank()) return true
        }
        return false
    }

    private suspend fun render(index: Int, width: Int): File = lock.withLock {
        withContext(Dispatchers.IO) {
            val out = File(cacheDir, "%05d_%d.png".format(index, width))
            if (out.exists() && out.length() > 0) return@withContext out
            renderer.openPage(index).use { page ->
                val height =
                    (width.toFloat() * page.height / page.width.coerceAtLeast(1))
                        .toInt()
                        .coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    FileOutputStream(out).use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                } finally {
                    bitmap.recycle()
                }
            }
            out
        }
    }

    override fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }

    companion object {
        private const val RENDER_DIR = "pdf"
        private const val THUMBNAIL_WIDTH = 240
        private const val TEXT_PROBE_PAGES = 5

        fun open(bookDir: File, source: File, targetWidth: Int): PdfPageSource {
            val descriptor =
                try {
                    ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw BookOpenException(BookOpenError.CORRUPT, e)
                }
            val renderer =
                try {
                    PdfRenderer(descriptor)
                } catch (e: SecurityException) {
                    descriptor.close()
                    throw BookOpenException(BookOpenError.PASSWORD_PROTECTED, e)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    descriptor.close()
                    throw BookOpenException(BookOpenError.CORRUPT, e)
                }
            if (renderer.pageCount == 0) {
                renderer.close()
                descriptor.close()
                throw BookOpenException(BookOpenError.NO_PAGES)
            }
            val cacheDir = File(bookDir, RENDER_DIR).apply { mkdirs() }
            return PdfPageSource(descriptor, renderer, cacheDir, targetWidth)
        }
    }
}
