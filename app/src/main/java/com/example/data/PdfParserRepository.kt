package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class PdfParserRepository(private val context: Context) {

  private val ocrProcessor = PdfOcrProcessor(context)

  sealed class ParseOutcome {
    data class Success(val result: PdfExtractionResult) : ParseOutcome()

    data class Failure(val errorType: ErrorType, val fileName: String? = null) : ParseOutcome()
  }

  enum class ErrorType {
    NOT_A_PDF,
    EMPTY_OR_UNREADABLE,
    ENCRYPTED_PDF,
    UNKNOWN,
  }

  suspend fun extractPdfToJson(
    uri: Uri,
    forceOcr: Boolean = false,
    onProgress: (String) -> Unit = {},
  ): ParseOutcome =
    withContext(Dispatchers.IO) {
      val startTimeMs = System.currentTimeMillis()
      ensurePdfBoxInitialized()

      val fileMeta = queryFileMeta(uri)
      val mimeType = context.contentResolver.getType(uri)
      val hasPdfMime = mimeType?.equals("application/pdf", ignoreCase = true) == true
      val hasPdfExtension = fileMeta.displayName.endsWith(".pdf", ignoreCase = true)

      if (mimeType != null && !hasPdfMime && !hasPdfExtension) {
        return@withContext ParseOutcome.Failure(
          errorType = ErrorType.NOT_A_PDF,
          fileName = fileMeta.displayName,
        )
      }

      val tempFile = File.createTempFile("pdf_import_", ".pdf", context.cacheDir)
      try {
        val copiedBytes = copyUriToFile(uri, tempFile)
        if (copiedBytes <= 0L) {
          return@withContext ParseOutcome.Failure(
            errorType = ErrorType.EMPTY_OR_UNREADABLE,
            fileName = fileMeta.displayName,
          )
        }

        if (!hasPdfMagicHeader(tempFile)) {
          return@withContext ParseOutcome.Failure(
            errorType = ErrorType.NOT_A_PDF,
            fileName = fileMeta.displayName,
          )
        }

        val effectiveSize = if (fileMeta.sizeBytes > 0L) fileMeta.sizeBytes else copiedBytes

        onProgress("Inspecting PDF structure…")
        var totalPages: Int
        var docTitle = ""
        var docAuthor = ""
        var docSubject = ""
        var docCreator = ""
        val rawPages = mutableListOf<String>()

        PDDocument.load(tempFile).use { document ->
          if (document.isEncrypted) {
            return@withContext ParseOutcome.Failure(
              errorType = ErrorType.ENCRYPTED_PDF,
              fileName = fileMeta.displayName,
            )
          }

          totalPages = document.numberOfPages
          val docInfo = document.documentInformation
          docTitle = docInfo?.title?.trim().orEmpty()
          docAuthor = docInfo?.author?.trim().orEmpty()
          docSubject = docInfo?.subject?.trim().orEmpty()
          docCreator = docInfo?.creator?.trim().orEmpty()

          val stripper =
            PDFTextStripper().apply {
              sortByPosition = true
              lineSeparator = "\n"
              wordSeparator = " "
              paragraphStart = "\n"
              suppressDuplicateOverlappingText = true
            }

          for (pageNumber in 1..totalPages) {
            stripper.startPage = pageNumber
            stripper.endPage = pageNumber
            rawPages.add(stripper.getText(document).orEmpty())
          }
        }

        val rawCombined = rawPages.joinToString("\n")
        val requiresOcr = forceOcr || BengaliTextNormalizer.needsVisualOcr(rawCombined)

        var extractionMethod = ExtractionMethod.PDF_TEXT
        var ocrFallbackNotice: String? = null
        val finalPageTexts: List<String>

        if (requiresOcr) {
          val ocrResult =
            runCatching {
              ocrProcessor.extractTextViaOcr(tempFile, onProgress)
            }
          if (ocrResult.isSuccess) {
            val ocrPages = ocrResult.getOrThrow()
            extractionMethod = ExtractionMethod.BANGLA_ENGLISH_OCR
            finalPageTexts = ocrPages.map { normalizePageText(it.text) }
          } else {
            val errMsg = ocrResult.exceptionOrNull()?.localizedMessage ?: "Network unavailable"
            extractionMethod = ExtractionMethod.LOCAL_REPAIRED_FALLBACK
            ocrFallbackNotice =
              "Bangla OCR model unavailable ($errMsg). Connect to the internet once to auto-download the ~5 MB Bangla OCR pack for broken PDF fonts."
            finalPageTexts =
              rawPages.map { raw ->
                normalizePageText(BengaliTextNormalizer.repairOfflineFallback(raw))
              }
          }
        } else {
          finalPageTexts =
            rawPages.map { raw ->
              normalizePageText(BengaliTextNormalizer.repairOfflineFallback(raw))
            }
        }

        val pagesArray = JSONArray()
        val fullTextBuilder = StringBuilder()
        var totalLines = 0
        var totalWords = 0
        var totalCharacters = 0

        finalPageTexts.forEachIndexed { index, normalizedPageText ->
          val pageNumber = index + 1
          if (normalizedPageText.isNotEmpty()) {
            if (fullTextBuilder.isNotEmpty()) {
              fullTextBuilder.append("\n\n")
            }
            fullTextBuilder.append(normalizedPageText)
          }

          val pageLines =
            normalizedPageText
              .split('\n')
              .map { it.trimEnd() }
              .filter { it.isNotEmpty() }

          val pageParagraphs = extractParagraphs(normalizedPageText)

          totalLines += pageLines.size
          totalWords += countWords(normalizedPageText)
          totalCharacters += normalizedPageText.length

          val pageObject =
            JSONObject().apply {
              put("pageNumber", pageNumber)
              put("lineCount", pageLines.size)
              put("text", normalizedPageText)
              put("paragraphs", JSONArray(pageParagraphs))
              put("lines", JSONArray(pageLines))
            }
          pagesArray.put(pageObject)
        }

        val fullText = fullTextBuilder.toString()
        val hasExtractableText = fullText.isNotBlank()

        val metadataJson =
          JSONObject().apply {
            put("title", docTitle)
            put("author", docAuthor)
            put("subject", docSubject)
            put("creator", docCreator)
          }

        val structuredObject =
          JSONObject().apply {
            put("fileName", fileMeta.displayName)
            put("fileSizeBytes", effectiveSize)
            put("totalPages", totalPages)
            put("extractionMethod", extractionMethod.jsonValue)
            put("hasExtractableText", hasExtractableText)
            put("metadata", metadataJson)
            put("fullText", fullText)
            put("pages", pagesArray)
          }

        val pagesOnlyObject =
          JSONObject().apply {
            put("fileName", fileMeta.displayName)
            put("totalPages", totalPages)
            put("extractionMethod", extractionMethod.jsonValue)
            put("pages", pagesArray)
          }

        val durationMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1L)

        return@withContext ParseOutcome.Success(
          PdfExtractionResult(
            fileName = fileMeta.displayName,
            fileSizeBytes = effectiveSize,
            totalPages = totalPages,
            totalLines = totalLines,
            totalWords = totalWords,
            totalCharacters = totalCharacters,
            hasExtractableText = hasExtractableText,
            extractionMethod = extractionMethod,
            ocrFallbackNotice = ocrFallbackNotice,
            structuredJson = structuredObject.toString(2),
            pagesOnlyJson = pagesOnlyObject.toString(2),
            compactJson = structuredObject.toString(),
            extractionDurationMs = durationMs,
          )
        )
      } catch (_: InvalidPasswordException) {
        return@withContext ParseOutcome.Failure(
          errorType = ErrorType.ENCRYPTED_PDF,
          fileName = fileMeta.displayName,
        )
      } catch (_: Exception) {
        return@withContext ParseOutcome.Failure(
          errorType = ErrorType.EMPTY_OR_UNREADABLE,
          fileName = fileMeta.displayName,
        )
      } finally {
        runCatching { tempFile.delete() }
      }
    }

  private fun ensurePdfBoxInitialized() {
    if (!isPdfBoxInitialized) {
      synchronized(PdfParserRepository::class.java) {
        if (!isPdfBoxInitialized) {
          PDFBoxResourceLoader.init(context.applicationContext)
          isPdfBoxInitialized = true
        }
      }
    }
  }

  private fun copyUriToFile(uri: Uri, destination: File): Long {
    context.contentResolver.openInputStream(uri)?.use { input ->
      FileOutputStream(destination).use { output ->
        return input.copyTo(output)
      }
    }
    return 0L
  }

  private fun hasPdfMagicHeader(file: File): Boolean {
    if (file.length() < 5L) return false
    val header = ByteArray(16)
    val bytesRead = file.inputStream().use { it.read(header) }
    if (bytesRead < 5) return false
    val prefix = String(header, 0, bytesRead, Charsets.US_ASCII)
    return prefix.contains("%PDF-")
  }

  private fun normalizePageText(raw: String): String {
    val unified = raw.replace("\r\n", "\n").replace('\r', '\n')
    val lines = unified.split('\n').map { it.trimEnd() }
    val trimmedEdges =
      lines
        .dropWhile { it.isBlank() }
        .dropLastWhile { it.isBlank() }

    val collapsed = mutableListOf<String>()
    var previousBlank = false
    for (line in trimmedEdges) {
      val isBlank = line.isBlank()
      if (isBlank) {
        if (!previousBlank) {
          collapsed.add("")
        }
      } else {
        collapsed.add(line)
      }
      previousBlank = isBlank
    }
    return collapsed.joinToString("\n")
  }

  private fun extractParagraphs(normalizedText: String): List<String> {
    if (normalizedText.isBlank()) return emptyList()
    return normalizedText
      .split(Regex("\\n\\s*\\n+"))
      .map { it.trimEnd() }
      .filter { it.isNotBlank() }
  }

  private fun countWords(text: String): Int {
    if (text.isBlank()) return 0
    return text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
  }

  private data class FileMeta(val displayName: String, val sizeBytes: Long)

  private fun queryFileMeta(uri: Uri): FileMeta {
    var name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "document.pdf"
    var size = -1L
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (nameIndex != -1) {
          cursor.getString(nameIndex)?.takeIf { it.isNotBlank() }?.let { name = it }
        }
        if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
          size = cursor.getLong(sizeIndex)
        }
      }
    }
    return FileMeta(displayName = name, sizeBytes = size)
  }

  companion object {
    @Volatile private var isPdfBoxInitialized = false
  }
}
