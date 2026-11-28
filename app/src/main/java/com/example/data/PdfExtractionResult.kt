package com.example.data

enum class JsonViewMode {
  STRUCTURED,
  PAGES_ONLY,
  COMPACT,
}

enum class ExtractionMethod(val jsonValue: String) {
  PDF_TEXT("pdf_text"),
  BANGLA_ENGLISH_OCR("bangla_english_ocr"),
  LOCAL_REPAIRED_FALLBACK("pdf_text_repaired"),
}

data class PdfExtractionResult(
  val fileName: String,
  val fileSizeBytes: Long,
  val totalPages: Int,
  val totalLines: Int,
  val totalWords: Int,
  val totalCharacters: Int,
  val hasExtractableText: Boolean,
  val extractionMethod: ExtractionMethod,
  val ocrFallbackNotice: String? = null,
  val structuredJson: String,
  val pagesOnlyJson: String,
  val compactJson: String,
  val extractionDurationMs: Long,
) {
  fun jsonForMode(mode: JsonViewMode): String =
    when (mode) {
      JsonViewMode.STRUCTURED -> structuredJson
      JsonViewMode.PAGES_ONLY -> pagesOnlyJson
      JsonViewMode.COMPACT -> compactJson
    }
}

sealed interface PdfUiState {
  data object Idle : PdfUiState

  data class Loading(val statusMessage: String? = null) : PdfUiState

  data class Success(val result: PdfExtractionResult) : PdfUiState

  data class Error(val message: String, val fileName: String? = null) : PdfUiState
}
