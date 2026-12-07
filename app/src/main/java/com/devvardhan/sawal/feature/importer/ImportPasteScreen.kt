package com.devvardhan.sawal.feature.importer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPasteScreen(
    onBack: () -> Unit,
    onOpenFormatGuide: () -> Unit,
    onParse: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var emptyError by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.import_paste_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { updated ->
                    text = updated.take(ImportLimits.MAX_PASTED_CHARS)
                    emptyError = false
                },
                label = { Text(stringResource(R.string.import_paste_hint)) },
                isError = emptyError,
                supportingText = {
                    val countText = if (emptyError) {
                        stringResource(R.string.import_paste_empty_error)
                    } else {
                        stringResource(R.string.import_paste_char_limit_format, text.length)
                    }
                    Text(countText)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenFormatGuide,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.import_source_guide))
                }
                Button(
                    onClick = {
                        if (text.isBlank()) {
                            emptyError = true
                        } else {
                            onParse(text)
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                ) {
                    Text(stringResource(R.string.import_parse_button))
                }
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
