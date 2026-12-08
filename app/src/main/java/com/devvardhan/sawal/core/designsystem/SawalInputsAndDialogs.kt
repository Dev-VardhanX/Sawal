package com.devvardhan.sawal.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R

@Composable
fun SawalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    errorText: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null,
) {
    val visualTransformation = if (isPassword && !passwordVisible) {
        PasswordVisualTransformation()
    } else {
        VisualTransformation.None
    }
    val resolvedTrailing: (@Composable () -> Unit)? = when {
        isPassword && onTogglePasswordVisibility != null -> {
            {
                IconButton(
                    onClick = onTogglePasswordVisibility,
                    modifier = Modifier.sizeIn(
                        minWidth = SawalSpacing.minTouchTarget,
                        minHeight = SawalSpacing.minTouchTarget,
                    ),
                ) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = stringResource(
                            if (passwordVisible) R.string.cd_hide_password else R.string.cd_show_password,
                        ),
                    )
                }
            }
        }
        else -> trailingIcon
    }
    val resolvedSupporting = errorText?.takeIf { isError } ?: supportingText

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label) },
        placeholder = placeholder?.let { { Text(text = it) } },
        supportingText = resolvedSupporting?.let { { Text(text = it) } },
        isError = isError,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        enabled = enabled,
        readOnly = readOnly,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        leadingIcon = leadingIcon,
        trailingIcon = resolvedTrailing,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectField(
    label: String,
    selectedLabel: String,
    options: List<String>,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: String? = null,
    isError: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = !expanded },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(text = label) },
            supportingText = supportingText?.let { { Text(text = it) } },
            isError = isError,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
        ) {
            options.forEachIndexed { index, optionLabel ->
                DropdownMenuItem(
                    text = { Text(text = optionLabel) },
                    onClick = {
                        expanded = false
                        onSelectIndex(index)
                    },
                )
            }
        }
    }
}

@Composable
fun SawalFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
        },
        modifier = modifier.sizeIn(minHeight = SawalSpacing.minTouchTarget),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SawalChoiceChips(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SawalSpacing.xs),
    ) {
        options.forEachIndexed { index, label ->
            SawalFilterChip(
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
                label = label,
                enabled = enabled,
            )
        }
    }
}

enum class OptionCardState {
    NEUTRAL,
    SELECTED,
    CORRECT,
    WRONG,
}

@Composable
fun OptionCard(
    letter: String,
    text: String?,
    state: OptionCardState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badgeLabel: String? = null,
    imageContent: (@Composable () -> Unit)? = null,
) {
    val semantic = SawalTheme.semanticColors
    val (container, borderColor) = when (state) {
        OptionCardState.CORRECT ->
            semantic.successContainer to semantic.success
        OptionCardState.WRONG ->
            semantic.errorContainer to semantic.error
        OptionCardState.SELECTED ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        OptionCardState.NEUTRAL ->
            MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.outlineVariant
    }

    SawalCard(
        onClick = if (enabled) onClick else null,
        modifier = modifier.fillMaxWidth(),
        containerColor = container,
        border = BorderStroke(if (state == OptionCardState.NEUTRAL) 1.dp else 1.5.dp, borderColor),
        contentPadding = PaddingValues(SawalSpacing.md),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = SawalSpacing.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            RadioButton(
                selected = state == OptionCardState.SELECTED || state == OptionCardState.CORRECT,
                onClick = null,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
            ) {
                Text(
                    text = if (text.isNullOrBlank()) letter else "$letter. $text",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (imageContent != null) {
                    imageContent()
                }
                if (!badgeLabel.isNullOrBlank()) {
                    StatusChip(
                        kind = when (state) {
                            OptionCardState.CORRECT -> StatusChipKind.SUCCESS
                            OptionCardState.WRONG -> StatusChipKind.ERROR
                            else -> StatusChipKind.INFO
                        },
                        label = badgeLabel,
                    )
                }
            }
            when (state) {
                OptionCardState.CORRECT -> Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = semantic.success,
                )
                OptionCardState.WRONG -> Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = semantic.error,
                )
                else -> Unit
            }
        }
    }
}

@Composable
fun SawalSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = SawalSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = SawalSpacing.md),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
fun SawalCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
        Spacer(modifier = Modifier.width(SawalSpacing.xs))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SawalRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = SawalSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
        )
        Spacer(modifier = Modifier.width(SawalSpacing.sm))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    cancelLabel: String = stringResource(R.string.action_cancel),
    isDestructive: Boolean = false,
    confirmEnabled: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (isDestructive) {
                DestructiveButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                )
            } else {
                PrimaryButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                )
            }
        },
        dismissButton = {
            TertiaryButton(text = cancelLabel, onClick = onDismiss)
        },
    )
}

@Composable
fun SawalDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
                content = content,
            )
        },
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SawalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        content = content,
    )
}

@Preview(showBackground = true)
@Composable
private fun SawalInputsPreview() {
    SawalTheme {
        Column(
            modifier = Modifier.padding(SawalSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            SawalTextField(
                value = "Operating Systems",
                onValueChange = {},
                label = "Subject name",
                modifier = Modifier.fillMaxWidth(),
            )
            OptionCard(
                letter = "B",
                text = "Queue",
                state = OptionCardState.SELECTED,
                onClick = {},
            )
            OptionCard(
                letter = "C",
                text = "Stack",
                state = OptionCardState.WRONG,
                onClick = {},
            )
        }
    }
}
