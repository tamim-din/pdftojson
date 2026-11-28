package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class PdfOcrProcessor(private val context: Context) {

  data class OcrPageOutput(val pageNumber: Int, val text: String)

  suspend fun extractTextViaOcr(
    pdfFile: File,
    onProgress: (String) -> Unit,
  ): List<OcrPageOutput> =
    withContext(Dispatchers.IO) {
      ensureTrainedDataReady(onProgress)

      val tessBaseDir = File(context.filesDir, TESS_ROOT_DIR)
      val tessApi = TessBaseAPI()
      val initialized = tessApi.init(tessBaseDir.absolutePath, "ben+eng")
      if (!initialized) {
        tessApi.recycle()
        throw IOException("Failed to initialize Bangla + English OCR engine.")
      }

      tessApi.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
      tessApi.setVariable("preserve_interword_spaces", "1")

      var pfd: ParcelFileDescriptor? = null
      var renderer: PdfRenderer? = null
      try {
        pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        renderer = PdfRenderer(pfd)
        val pageCount = renderer.pageCount
        val results = ArrayList<OcrPageOutput>(pageCount)

        for (index in 0 until pageCount) {
          ensureActive()
          onProgress("Reading page ${index + 1} of $pageCount (Bangla + English OCR)…")

          val bitmap = renderPageBitmap(renderer, index)
          try {
            tessApi.setImage(bitmap)
            val rawText = tessApi.utF8Text.orEmpty()
            val cleaned = BengaliTextNormalizer.normalizeCleanOcrText(rawText)
            results.add(OcrPageOutput(pageNumber = index + 1, text = cleaned))
          } finally {
            bitmap.recycle()
          }
        }
        results
      } finally {
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
        runCatching { tessApi.recycle() }
      }
    }

  private fun renderPageBitmap(renderer: PdfRenderer, pageIndex: Int): Bitmap {
    renderer.openPage(pageIndex).use { page ->
      val scale = computeOptimalScale(page.width, page.height)
      val width = (page.width * scale).toInt().coerceAtLeast(1)
      val height = (page.height * scale).toInt().coerceAtLeast(1)

      val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bitmap)
      canvas.drawColor(Color.WHITE)
      page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
      return bitmap
    }
  }

  private fun computeOptimalScale(pageWidth: Int, pageHeight: Int): Float {
    val targetScale = 3.2f // ~230 DPI for crisp Bengali conjuncts without excessive memory
    val maxDim = maxOf(pageWidth, pageHeight).coerceAtLeast(1)
    val maxAllowedScale = MAX_RENDER_DIMENSION_PX.toFloat() / maxDim.toFloat()
    return minOf(targetScale, maxAllowedScale).coerceAtLeast(1.5f)
  }

  private suspend fun ensureTrainedDataReady(onProgress: (String) -> Unit) {
    val tessBaseDir = File(context.filesDir, TESS_ROOT_DIR)
    val tessDataDir = File(tessBaseDir, "tessdata")
    if (!tessDataDir.exists()) {
      tessDataDir.mkdirs()
    }

    val requiredModels =
      listOf(
        ModelSpec(
          fileName = "ben.traineddata",
          label = "Bangla OCR model (1/2)",
          url = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/ben.traineddata",
          minBytes = 400_000L,
        ),
        ModelSpec(
          fileName = "eng.traineddata",
          label = "English OCR model (2/2)",
          url = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/eng.traineddata",
          minBytes = 1_000_000L,
        ),
      )

    for (model in requiredModels) {
      val targetFile = File(tessDataDir, model.fileName)
      if (!targetFile.exists() || targetFile.length() < model.minBytes) {
        onProgress("Downloading ${model.label} (one-time setup)…")
        downloadFileAtomically(model.url, targetFile, model.minBytes)
      }
    }
  }

  private suspend fun downloadFileAtomically(urlString: String, destination: File, minBytes: Long) =
    withContext(Dispatchers.IO) {
      val tempFile = File(destination.parentFile, "${destination.name}.tmp")
      var connection: HttpURLConnection? = null
      try {
        var currentUrl = urlString
        var redirects = 0
        while (redirects < 5) {
          connection =
            (URL(currentUrl).openConnection() as HttpURLConnection).apply {
              instanceFollowRedirects = true
              connectTimeout = 20_000
              readTimeout = 45_000
              requestMethod = "GET"
            }
          val code = connection.responseCode
          if (code in 300..399) {
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank()) {
              throw IOException("Invalid redirect while downloading OCR data.")
            }
            currentUrl = location
            redirects++
          } else {
            break
          }
        }

        val activeConn = connection ?: throw IOException("Unable to open OCR model connection.")
        if (activeConn.responseCode !in 200..299) {
          throw IOException("OCR model download failed (HTTP ${activeConn.responseCode}).")
        }

        activeConn.inputStream.use { input ->
          FileOutputStream(tempFile).use { output ->
            input.copyTo(output, bufferSize = 16 * 1024)
          }
        }

        if (tempFile.length() < minBytes) {
          throw IOException("Downloaded OCR model file was incomplete.")
        }

        if (destination.exists()) {
          destination.delete()
        }
        if (!tempFile.renameTo(destination)) {
          tempFile.copyTo(destination, overwrite = true)
          tempFile.delete()
        }
      } finally {
        connection?.disconnect()
        if (tempFile.exists()) {
          runCatching { tempFile.delete() }
        }
      }
    }

  private data class ModelSpec(
    val fileName: String,
    val label: String,
    val url: String,
    val minBytes: Long,
  )

  companion object {
    private const val TESS_ROOT_DIR = "tesseract"
    private const val MAX_RENDER_DIMENSION_PX = 2500
  }
}
