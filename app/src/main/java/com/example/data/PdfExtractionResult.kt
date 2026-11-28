package com.example.data

enum class JsonViewMode {
  STRUCTURED,
  PAGES_ONLY,
  COMPACT,
}

data class PdfExtractionResult(
  val fileName: String,
  val fileSizeBytes: Long,
  val totalPages: Int,
  val totalLines: Int,
  val totalWords: Int,
  val totalCharacters: Int,
  val hasExtractableText: Boolean,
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

  data class Loading(val fileName: String?) : PdfUiState

  data class Success(val result: PdfExtractionResult) : PdfUiState

  data class Error(val message: String, val fileName: String? = null) : PdfUiState
}
