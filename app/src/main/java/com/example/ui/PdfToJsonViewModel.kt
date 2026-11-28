package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.JsonViewMode
import com.example.data.PdfExtractionResult
import com.example.data.PdfParserRepository
import com.example.data.PdfParserRepository.ErrorType
import com.example.data.PdfParserRepository.ParseOutcome
import com.example.data.PdfUiState
import com.example.ui.theme.ConsoleColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PdfScreenState(
  val uiState: PdfUiState = PdfUiState.Idle,
  val viewMode: JsonViewMode = JsonViewMode.STRUCTURED,
  val isWordWrapEnabled: Boolean = true,
  val forceOcr: Boolean = false,
  val copiedRecently: Boolean = false,
  val highlightedJson: AnnotatedString = AnnotatedString(""),
)

class PdfToJsonViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = PdfParserRepository(application)

  private val _screenState = MutableStateFlow(PdfScreenState())
  val screenState: StateFlow<PdfScreenState> = _screenState.asStateFlow()

  private var lastSelectedUri: Uri? = null
  private var parseJob: Job? = null
  private var copyResetJob: Job? = null

  fun onPdfSelected(uri: Uri?) {
    if (uri == null) return
    lastSelectedUri = uri
    extractUri(uri, forceOcr = _screenState.value.forceOcr)
  }

  fun onToggleForceOcr(enabled: Boolean) {
    _screenState.update { it.copy(forceOcr = enabled) }
    val uri = lastSelectedUri
    if (uri != null && _screenState.value.uiState !is PdfUiState.Loading) {
      extractUri(uri, forceOcr = enabled)
    }
  }

  private fun extractUri(uri: Uri, forceOcr: Boolean) {
    parseJob?.cancel()
    parseJob =
      viewModelScope.launch {
        _screenState.update {
          it.copy(
            uiState = PdfUiState.Loading(statusMessage = null),
            copiedRecently = false,
            highlightedJson = AnnotatedString(""),
          )
        }

        val outcome =
          repository.extractPdfToJson(
            uri = uri,
            forceOcr = forceOcr,
            onProgress = { status ->
              _screenState.update { state ->
                if (state.uiState is PdfUiState.Loading) {
                  state.copy(uiState = PdfUiState.Loading(statusMessage = status))
                } else {
                  state
                }
              }
            },
          )

        when (outcome) {
          is ParseOutcome.Success -> {
            val activeJson = outcome.result.jsonForMode(_screenState.value.viewMode)
            val highlighted = buildHighlightedJson(activeJson)
            _screenState.update {
              it.copy(
                uiState = PdfUiState.Success(outcome.result),
                highlightedJson = highlighted,
              )
            }
          }
          is ParseOutcome.Failure -> {
            val app = getApplication<Application>()
            val message =
              when (outcome.errorType) {
                ErrorType.NOT_A_PDF -> app.getString(R.string.error_not_pdf)
                ErrorType.ENCRYPTED_PDF -> app.getString(R.string.error_encrypted)
                ErrorType.EMPTY_OR_UNREADABLE,
                ErrorType.UNKNOWN -> app.getString(R.string.error_empty_file)
              }
            _screenState.update {
              it.copy(
                uiState = PdfUiState.Error(message = message, fileName = outcome.fileName),
                highlightedJson = AnnotatedString(""),
              )
            }
          }
        }
      }
  }

  fun onViewModeChange(mode: JsonViewMode) {
    val current = _screenState.value
    if (current.viewMode == mode) return
    val successState = current.uiState as? PdfUiState.Success
    if (successState == null) {
      _screenState.update { it.copy(viewMode = mode) }
      return
    }
    viewModelScope.launch {
      val json = successState.result.jsonForMode(mode)
      val highlighted = buildHighlightedJson(json)
      _screenState.update {
        it.copy(viewMode = mode, highlightedJson = highlighted)
      }
    }
  }

  fun onToggleWordWrap() {
    _screenState.update { it.copy(isWordWrapEnabled = !it.isWordWrapEnabled) }
  }

  fun onClearLog() {
    parseJob?.cancel()
    copyResetJob?.cancel()
    lastSelectedUri = null
    _screenState.update {
      it.copy(
        uiState = PdfUiState.Idle,
        copiedRecently = false,
        highlightedJson = AnnotatedString(""),
      )
    }
  }

  fun onCopiedToClipboard() {
    copyResetJob?.cancel()
    _screenState.update { it.copy(copiedRecently = true) }
    copyResetJob =
      viewModelScope.launch {
        delay(2200L)
        _screenState.update { it.copy(copiedRecently = false) }
      }
  }

  fun currentCopyableJson(): String? {
    val success = _screenState.value.uiState as? PdfUiState.Success ?: return null
    return success.result.jsonForMode(_screenState.value.viewMode)
  }

  private suspend fun buildHighlightedJson(json: String): AnnotatedString =
    withContext(Dispatchers.Default) {
      if (json.length > MAX_HIGHLIGHT_LENGTH) {
        return@withContext AnnotatedString(json)
      }

      buildAnnotatedString {
        append(json)
        addStyle(
          style = SpanStyle(color = ConsoleColors.TextDefault),
          start = 0,
          end = json.length,
        )

        TOKEN_REGEX.findAll(json).forEach { match ->
          val keyGroup = match.groups[1]
          val stringGroup = match.groups[2]
          val booleanOrNullGroup = match.groups[3]
          val numberGroup = match.groups[4]
          val punctGroup = match.groups[5]

          when {
            keyGroup != null -> {
              addStyle(
                style = SpanStyle(color = ConsoleColors.Key, fontWeight = FontWeight.Medium),
                start = keyGroup.range.first,
                end = keyGroup.range.last + 1,
              )
            }
            stringGroup != null -> {
              addStyle(
                style = SpanStyle(color = ConsoleColors.StringValue),
                start = stringGroup.range.first,
                end = stringGroup.range.last + 1,
              )
            }
            booleanOrNullGroup != null -> {
              addStyle(
                style = SpanStyle(color = ConsoleColors.BooleanOrNull),
                start = booleanOrNullGroup.range.first,
                end = booleanOrNullGroup.range.last + 1,
              )
            }
            numberGroup != null -> {
              addStyle(
                style = SpanStyle(color = ConsoleColors.NumberValue),
                start = numberGroup.range.first,
                end = numberGroup.range.last + 1,
              )
            }
            punctGroup != null -> {
              addStyle(
                style = SpanStyle(color = ConsoleColors.Punctuation),
                start = punctGroup.range.first,
                end = punctGroup.range.last + 1,
              )
            }
          }
        }
      }
    }

  companion object {
    private const val MAX_HIGHLIGHT_LENGTH = 60_000
    private val TOKEN_REGEX =
      Regex(
        """("(?:[^"\\]|\\.)*")(?=\s*:)|("(?:[^"\\]|\\.)*")|\b(true|false|null)\b|(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)|([{}\[\],:])"""
      )
  }
}

fun PdfExtractionResult.formattedFileSize(): String {
  if (fileSizeBytes < 1024L) return "$fileSizeBytes B"
  val kb = fileSizeBytes / 1024.0
  if (kb < 1024.0) return String.format("%.1f KB", kb)
  val mb = kb / 1024.0
  return String.format("%.2f MB", mb)
}
