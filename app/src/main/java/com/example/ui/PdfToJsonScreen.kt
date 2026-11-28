package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.ExtractionMethod
import com.example.data.JsonViewMode
import com.example.data.PdfUiState
import com.example.ui.theme.ConsoleColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun PdfToJsonScreen(viewModel: PdfToJsonViewModel = viewModel()) {
  val state by viewModel.screenState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()

  val pdfPickerLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument()) { uri ->
      viewModel.onPdfSelected(uri)
    }

  val launchPdfPicker: () -> Unit = {
    pdfPickerLauncher.launch(arrayOf("application/pdf"))
  }

  val copyJsonToClipboard: () -> Unit = {
    val json = viewModel.currentCopyableJson()
    if (!json.isNullOrEmpty()) {
      val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
      clipboard.setPrimaryClip(ClipData.newPlainText("PDF Extracted JSON", json))
      viewModel.onCopiedToClipboard()
      coroutineScope.launch {
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(context.getString(R.string.copied_snackbar))
      }
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      contentAlignment = Alignment.TopCenter,
    ) {
      val isWideLayout = maxWidth >= 720.dp

      if (isWideLayout) {
        Row(
          modifier = Modifier.fillMaxSize().widthIn(max = 1120.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Column(
            modifier = Modifier.weight(0.38f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            AppHeader()
            UploadPdfCard(
              uiState = state.uiState,
              forceOcr = state.forceOcr,
              onToggleForceOcr = viewModel::onToggleForceOcr,
              onUploadClick = launchPdfPicker,
            )
          }

          JsonLogBox(
            state = state,
            onCopyClick = copyJsonToClipboard,
            onClearClick = viewModel::onClearLog,
            onToggleWrap = viewModel::onToggleWordWrap,
            onViewModeChange = viewModel::onViewModeChange,
            onRetryClick = launchPdfPicker,
            modifier = Modifier.weight(0.62f).fillMaxHeight(),
          )
        }
      } else {
        Column(
          modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          AppHeader()
          UploadPdfCard(
            uiState = state.uiState,
            forceOcr = state.forceOcr,
            onToggleForceOcr = viewModel::onToggleForceOcr,
            onUploadClick = launchPdfPicker,
          )
          JsonLogBox(
            state = state,
            onCopyClick = copyJsonToClipboard,
            onClearClick = viewModel::onClearLog,
            onToggleWrap = viewModel::onToggleWordWrap,
            onViewModeChange = viewModel::onViewModeChange,
            onRetryClick = launchPdfPicker,
            modifier = Modifier.weight(1f).fillMaxWidth(),
          )
        }
      }
    }
  }
}

@Composable
private fun AppHeader() {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(
              Brush.linearGradient(
                colors = listOf(Color(0xFF0F172A), Color(0xFF1E293B))
              )
            )
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.PictureAsPdf,
          contentDescription = null,
          tint = Color(0xFF38BDF8),
          modifier = Modifier.size(22.dp),
        )
      }
      Column {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = stringResource(R.string.app_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(999.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    ) {
      Text(
        text = ".PDF -> .JSON",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UploadPdfCard(
  uiState: PdfUiState,
  forceOcr: Boolean,
  onToggleForceOcr: (Boolean) -> Unit,
  onUploadClick: () -> Unit,
) {
  val isIdleOrError = uiState is PdfUiState.Idle || uiState is PdfUiState.Error
  val borderColor =
    if (uiState is PdfUiState.Success) {
      MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    } else {
      MaterialTheme.colorScheme.outline
    }

  Surface(
    modifier =
      Modifier.fillMaxWidth().then(
        if (isIdleOrError) {
          Modifier.drawBehind {
            drawRoundRect(
              color = borderColor,
              cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
              style =
                Stroke(
                  width = 1.5.dp.toPx(),
                  pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                ),
            )
          }
        } else {
          Modifier.border(
            width = 1.dp,
            color = borderColor,
            shape = RoundedCornerShape(20.dp),
          )
        }
      ),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      when (uiState) {
        is PdfUiState.Success -> {
          val result = uiState.result
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(42.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.secondaryContainer),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = result.fileName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${result.formattedFileSize()} • ${result.extractionDurationMs} ms",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val methodLabel =
              when (result.extractionMethod) {
                ExtractionMethod.BANGLA_ENGLISH_OCR -> stringResource(R.string.method_ocr)
                ExtractionMethod.LOCAL_REPAIRED_FALLBACK -> stringResource(R.string.method_repaired)
                ExtractionMethod.PDF_TEXT -> stringResource(R.string.method_pdf_text)
              }
            MetricPill(
              label = methodLabel,
              highlight = result.extractionMethod == ExtractionMethod.BANGLA_ENGLISH_OCR,
            )
            MetricPill(label = "${result.totalPages} pages")
            MetricPill(label = "${result.totalLines} lines")
            MetricPill(label = "${result.totalWords} words")
          }

          val noticeText =
            result.ocrFallbackNotice
              ?: if (!result.hasExtractableText) stringResource(R.string.no_text_warning) else null

          if (noticeText != null) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = noticeText,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
              }
            }
          }
        }
        else -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(44.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(MaterialTheme.colorScheme.primaryContainer),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.upload_card_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = stringResource(R.string.upload_card_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.force_ocr_label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Switch(
          checked = forceOcr,
          onCheckedChange = onToggleForceOcr,
          enabled = uiState !is PdfUiState.Loading,
          modifier = Modifier.testTag("force_ocr_switch"),
        )
      }

      Button(
        onClick = onUploadClick,
        enabled = uiState !is PdfUiState.Loading,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("upload_pdf_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.UploadFile,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            if (uiState is PdfUiState.Success) {
              stringResource(R.string.upload_another_button)
            } else {
              stringResource(R.string.upload_pdf_button)
            },
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@Composable
private fun MetricPill(label: String, highlight: Boolean = false) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color =
      if (highlight) {
        MaterialTheme.colorScheme.secondaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceVariant
      },
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color =
        if (highlight) {
          MaterialTheme.colorScheme.onSecondaryContainer
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun JsonLogBox(
  state: PdfScreenState,
  onCopyClick: () -> Unit,
  onClearClick: () -> Unit,
  onToggleWrap: () -> Unit,
  onViewModeChange: (JsonViewMode) -> Unit,
  onRetryClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hasOutput = state.uiState is PdfUiState.Success
  val statusDotColor =
    when (state.uiState) {
      is PdfUiState.Success -> ConsoleColors.ActiveDot
      is PdfUiState.Error -> ConsoleColors.ErrorDot
      else -> ConsoleColors.IdleDot
    }

  val copyContainerColor by
    animateColorAsState(
      targetValue =
        if (state.copiedRecently) Color(0xFF059669) else Color(0xFF0284C7),
      animationSpec = tween(durationMillis = 200),
      label = "copyButtonColor",
    )

  Surface(
    modifier = modifier.testTag("json_log_box"),
    shape = RoundedCornerShape(20.dp),
    color = ConsoleColors.Background,
    border = BorderStroke(1.dp, ConsoleColors.Border),
    tonalElevation = 4.dp,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Console Toolbar
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(ConsoleColors.HeaderBar)
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(9.dp)
                .clip(CircleShape)
                .background(statusDotColor),
          )
          Text(
            text = stringResource(R.string.json_log_title),
            style = MaterialTheme.typography.labelMedium,
            color = ConsoleColors.TextDefault,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          IconButton(
            onClick = onToggleWrap,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("wrap_toggle_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.WrapText,
              contentDescription = stringResource(R.string.wrap_toggle_desc),
              tint =
                if (state.isWordWrapEnabled) {
                  ConsoleColors.Key
                } else {
                  ConsoleColors.TextMuted
                },
              modifier = Modifier.size(20.dp),
            )
          }

          AnimatedVisibility(
            visible = state.uiState !is PdfUiState.Idle,
            enter = fadeIn(),
            exit = fadeOut(),
          ) {
            IconButton(
              onClick = onClearClick,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_log_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.clear_button_desc),
                tint = ConsoleColors.TextMuted,
                modifier = Modifier.size(20.dp),
              )
            }
          }

          Button(
            onClick = onCopyClick,
            enabled = hasOutput,
            shape = RoundedCornerShape(10.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = copyContainerColor,
                contentColor = Color.White,
                disabledContainerColor = Color(0xFF1E293B),
                disabledContentColor = Color(0xFF64748B),
              ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("copy_json_button"),
          ) {
            AnimatedContent(
              targetState = state.copiedRecently,
              transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
              label = "copyIconTransition",
            ) { copied ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text =
                    if (copied) {
                      stringResource(R.string.copied_button)
                    } else {
                      stringResource(R.string.copy_button)
                    },
                  style = MaterialTheme.typography.labelLarge,
                  fontSize = 13.sp,
                )
              }
            }
          }
        }
      }

      // Format Mode Selector Row when JSON output is present
      AnimatedVisibility(visible = hasOutput) {
        Column {
          HorizontalDivider(color = ConsoleColors.Border)
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .background(ConsoleColors.HeaderBar.copy(alpha = 0.65f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FormatModeChip(
              label = stringResource(R.string.mode_structured),
              selected = state.viewMode == JsonViewMode.STRUCTURED,
              onClick = { onViewModeChange(JsonViewMode.STRUCTURED) },
            )
            FormatModeChip(
              label = stringResource(R.string.mode_pages),
              selected = state.viewMode == JsonViewMode.PAGES_ONLY,
              onClick = { onViewModeChange(JsonViewMode.PAGES_ONLY) },
            )
            FormatModeChip(
              label = stringResource(R.string.mode_compact),
              selected = state.viewMode == JsonViewMode.COMPACT,
              onClick = { onViewModeChange(JsonViewMode.COMPACT) },
            )
          }
        }
      }

      HorizontalDivider(color = ConsoleColors.Border)

      // Console Content Viewport
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (val uiState = state.uiState) {
          is PdfUiState.Idle -> {
            EmptyConsolePlaceholder(modifier = Modifier.fillMaxSize())
          }
          is PdfUiState.Loading -> {
            Column(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              CircularProgressIndicator(
                color = ConsoleColors.Key,
                strokeWidth = 3.dp,
                modifier = Modifier.size(36.dp),
              )
              Spacer(modifier = Modifier.height(14.dp))
              Text(
                text = uiState.statusMessage ?: stringResource(R.string.loading_message),
                style = MaterialTheme.typography.bodyMedium,
                color = ConsoleColors.TextDefault,
                textAlign = TextAlign.Center,
              )
            }
          }
          is PdfUiState.Error -> {
            Column(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier =
                  Modifier.size(52.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4C0519)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = ConsoleColors.ErrorDot,
                  modifier = Modifier.size(28.dp),
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = stringResource(R.string.error_title),
                style = MaterialTheme.typography.titleMedium,
                color = ConsoleColors.TextDefault,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = uiState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = ConsoleColors.TextMuted,
                textAlign = TextAlign.Center,
              )
              Spacer(modifier = Modifier.height(16.dp))
              Button(
                onClick = onRetryClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Text(text = stringResource(R.string.upload_pdf_button))
              }
            }
          }
          is PdfUiState.Success -> {
            val verticalScroll = rememberScrollState()
            val horizontalScroll = rememberScrollState()
            val scrollModifier =
              if (state.isWordWrapEnabled) {
                Modifier.fillMaxSize().verticalScroll(verticalScroll)
              } else {
                Modifier.fillMaxSize()
                  .verticalScroll(verticalScroll)
                  .horizontalScroll(horizontalScroll)
              }

            SelectionContainer {
              Box(modifier = scrollModifier.padding(14.dp)) {
                Text(
                  text = state.highlightedJson,
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 12.5.sp,
                  lineHeight = 19.sp,
                  softWrap = state.isWordWrapEnabled,
                  color = ConsoleColors.TextDefault,
                  modifier = Modifier.testTag("json_log_text"),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FormatModeChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val bg = if (selected) Color(0xFF0C4A6E) else Color(0xFF1E293B)
  val border = if (selected) ConsoleColors.Key.copy(alpha = 0.7f) else Color(0xFF334155)
  val textColor = if (selected) Color(0xFFE0F2FE) else ConsoleColors.TextMuted

  Box(
    modifier =
      Modifier.clip(RoundedCornerShape(8.dp))
        .background(bg)
        .border(1.dp, border, RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = textColor,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
    )
  }
}

@Composable
private fun EmptyConsolePlaceholder(modifier: Modifier = Modifier) {
  Column(
    modifier = modifier.padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier =
        Modifier.size(56.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(Color(0xFF111827))
          .border(1.dp, ConsoleColors.Border, RoundedCornerShape(16.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.Code,
        contentDescription = null,
        tint = ConsoleColors.Key,
        modifier = Modifier.size(28.dp),
      )
    }
    Spacer(modifier = Modifier.height(14.dp))
    Text(
      text = stringResource(R.string.empty_log_title),
      style = MaterialTheme.typography.titleMedium,
      color = ConsoleColors.TextDefault,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.empty_log_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = ConsoleColors.TextMuted,
      textAlign = TextAlign.Center,
      modifier = Modifier.widthIn(max = 360.dp),
    )
    Spacer(modifier = Modifier.height(18.dp))
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = Color(0xFF0F172A),
      border = BorderStroke(1.dp, ConsoleColors.Border),
    ) {
      Text(
        text =
          """
          {
            "fileName": "sample.pdf",
            "totalPages": 1,
            "pages": [ { "pageNumber": 1, "text": "..." } ]
          }
          """
            .trimIndent(),
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        color = ConsoleColors.TextMuted,
        modifier = Modifier.padding(12.dp),
      )
    }
  }
}
