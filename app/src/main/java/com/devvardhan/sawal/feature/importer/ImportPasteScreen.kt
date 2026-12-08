package com.devvardhan.sawal.feature.importer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTextField
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.domain.importer.ImportDraftStore
import com.devvardhan.sawal.domain.importer.ImportLimits
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ImportPasteViewModel @Inject constructor(
    private val draftStore: ImportDraftStore,
) : androidx.lifecycle.ViewModel() {

    fun stagePasteDraft(text: String): String {
        val key = "paste-${UUID.randomUUID()}"
        draftStore.savePendingPasteText(key, text.take(ImportLimits.MAX_PASTED_CHARS))
        return key
    }
}

@Composable
fun ImportPasteRouteScreen(
    onBack: () -> Unit,
    onOpenFormatGuide: () -> Unit,
    onProceedToPreview: (draftKey: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ImportPasteViewModel = hiltViewModel(),
) {
    ImportPasteScreen(
        onBack = onBack,
        onOpenFormatGuide = onOpenFormatGuide,
        onParse = { text ->
            val key = viewModel.stagePasteDraft(text)
            onProceedToPreview(key)
        },
        modifier = modifier,
    )
}

@Composable
fun ImportPasteScreen(
    onBack: () -> Unit,
    onOpenFormatGuide: () -> Unit,
    onParse: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var emptyError by rememberSaveable { mutableStateOf(false) }

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.import_paste_title),
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            SawalTextField(
                value = text,
                onValueChange = { updated ->
                    text = updated.take(ImportLimits.MAX_PASTED_CHARS)
                    emptyError = false
                },
                label = stringResource(R.string.import_paste_hint),
                singleLine = false,
                minLines = 6,
                maxLines = 20,
                isError = emptyError,
                supportingText = if (emptyError) {
                    stringResource(R.string.import_paste_empty_error)
                } else {
                    stringResource(R.string.import_paste_char_limit_format, text.length)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.import_source_guide),
                    onClick = onOpenFormatGuide,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.import_parse_button),
                    onClick = {
                        if (text.isBlank()) {
                            emptyError = true
                        } else {
                            onParse(text)
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ImportPasteScreenPreview() {
    SawalTheme {
        ImportPasteScreen(
            onBack = {},
            onOpenFormatGuide = {},
            onParse = {},
        )
    }
}
