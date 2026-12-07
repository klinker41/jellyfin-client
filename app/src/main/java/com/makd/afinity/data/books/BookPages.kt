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
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
    private val rendererLock = Mutex()
    @Volatile private var closed = false
    private val pageTarget = RenderTarget()
    private val thumbnailTarget = RenderTarget()

    override val pageCount: Int = renderer.pageCount

    override suspend fun page(index: Int): File = render(index, targetWidth, pageTarget)

    override suspend fun thumbnail(index: Int): File =
        render(index, THUMBNAIL_WIDTH, thumbnailTarget)

    suspend fun pageText(index: Int): String = rendererLock.withLock {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13
        ) {
            withContext(Dispatchers.IO) {
                checkOpen()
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

    private suspend fun render(index: Int, width: Int, target: RenderTarget): File {
        val out = File(cacheDir, "%05d_%d.$CACHE_EXTENSION".format(index, width))
        withContext(Dispatchers.IO) { out.takeIf { it.exists() && it.length() > 0 } }
            ?.let {
                return it
            }
        return target.lock.withLock {
            withContext(Dispatchers.IO) {
                if (out.exists() && out.length() > 0) return@withContext out
                val bitmap = rendererLock.withLock {
                    checkOpen()
                    renderer.openPage(index).use { page ->
                        val height =
                            (width.toFloat() * page.height / page.width.coerceAtLeast(1))
                                .toInt()
                                .coerceAtLeast(1)
                        target.obtain(width, height).also { bitmap ->
                            bitmap.eraseColor(Color.WHITE)
                            page.render(
                                bitmap,
                                null,
                                null,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                            )
                        }
                    }
                }
                val partial = File(cacheDir, "${out.name}.part")
                FileOutputStream(partial).use {
                    bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, it)
                }
                if (!partial.renameTo(out)) {
                    partial.delete()
                    throw IOException("Could not store rendered page $index")
                }
                out
            }
        }
    }

    private fun checkOpen() {
        if (closed) throw IOException("PDF renderer is closed")
    }

    override fun close() {
        CoroutineScope(Dispatchers.IO).launch {
            rendererLock.withLock {
                closed = true
                runCatching { renderer.close() }
                runCatching { descriptor.close() }
            }
        }
    }

    private class RenderTarget {
        val lock = Mutex()
        private var bitmap: Bitmap? = null

        fun obtain(width: Int, height: Int): Bitmap {
            val current = bitmap
            val needed = width.toLong() * height * BYTES_PER_PIXEL
            if (current != null && !current.isRecycled && current.allocationByteCount >= needed) {
                if (current.width != width || current.height != height) {
                    current.reconfigure(width, height, Bitmap.Config.ARGB_8888)
                }
                return current
            }
            current?.recycle()
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                bitmap = it
            }
        }
    }

    companion object {
        private const val RENDER_DIR = "pdf"
        private const val THUMBNAIL_WIDTH = 240
        private const val TEXT_PROBE_PAGES = 5
        private const val CACHE_EXTENSION = "webp"
        private const val WEBP_QUALITY = 92
        private const val BYTES_PER_PIXEL = 4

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
            cacheDir
                .listFiles { file -> file.extension == "png" || file.extension == "part" }
                ?.forEach { it.delete() }
            return PdfPageSource(descriptor, renderer, cacheDir, targetWidth)
        }
    }
}
