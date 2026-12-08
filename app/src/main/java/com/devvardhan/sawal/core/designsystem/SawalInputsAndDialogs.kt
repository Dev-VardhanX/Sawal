package com.devvardhan.sawal.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.motion.MotionTokens
import com.devvardhan.sawal.core.designsystem.motion.SawalHaptics
import kotlin.math.roundToInt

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
    val neo = SawalTheme.neo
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
    val interactionSource = remember { MutableInteractionSource() }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        disabledContainerColor = neo.disabledFill,
        focusedBorderColor = neo.border,
        unfocusedBorderColor = neo.border,
        disabledBorderColor = neo.disabledBorder,
        errorBorderColor = neo.coral,
        focusedLabelColor = MaterialTheme.colorScheme.onSurface,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        errorLabelColor = neo.coral,
        cursorColor = neo.purple,
    )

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
        colors = colors,
        interactionSource = interactionSource,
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
    val neo = SawalTheme.neo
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
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                disabledContainerColor = neo.disabledFill,
                focusedBorderColor = neo.border,
                unfocusedBorderColor = neo.border,
                disabledBorderColor = neo.disabledBorder,
                errorBorderColor = neo.coral,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surface,
            border = BorderStroke(neo.borderWidth, neo.border),
            shape = MaterialTheme.shapes.medium,
        ) {
            options.forEachIndexed { index, optionLabel ->
                DropdownMenuItem(
                    text = { Text(text = optionLabel, style = MaterialTheme.typography.bodyLarge) },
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
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val shadowOffset = rememberNeoPressOffset(
        interactionSource = interactionSource,
        enabled = enabled,
        maxOffset = 2.dp,
    )
    val bg = when {
        !enabled -> neo.disabledFill
        selected -> neo.lime
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        !enabled -> neo.disabledContent
        selected -> neo.onLime
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .sizeIn(minHeight = 40.dp)
            .then(
                if (enabled) {
                    Modifier
                        .hardShadow(offset = shadowOffset, color = neo.hardShadow, shape = CircleShape)
                        .neoPressTranslation(shadowOffset, 2.dp, true)
                        .clip(CircleShape)
                        .background(bg, CircleShape)
                        .border(2.dp, neo.border, CircleShape)
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(bg, CircleShape)
                        .dashedNeoBorder(neo.disabledBorder, width = 1.5.dp, shape = CircleShape)
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = {
                    SawalHaptics.tick(view, policy)
                    onClick()
                },
            )
            .padding(horizontal = SawalSpacing.md, vertical = SawalSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
        )
    }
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

@Composable
fun LetterBadge(
    letter: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    isCorrect: Boolean = false,
    isWrong: Boolean = false,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val showCheck = selected || isCorrect
    val badgeScale by animateFloatAsState(
        targetValue = if (showCheck) 1.06f else 1f,
        animationSpec = if (policy.animationsEnabled) MotionTokens.bouncySpring() else tween(0),
        label = "letter_badge_scale",
    )

    val (bg, fg) = when {
        showCheck -> NeoInk to Color.White
        isWrong -> neo.coral to neo.onCoral
        else -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .size(34.dp)
            .graphicsLayer {
                scaleX = badgeScale
                scaleY = badgeScale
            }
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(2.dp, neo.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            showCheck -> Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp),
            )
            isWrong -> Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp),
            )
            else -> Text(
                text = letter,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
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
    textContent: (@Composable () -> Unit)? = null,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current

    val targetContainer = when (state) {
        OptionCardState.CORRECT, OptionCardState.SELECTED -> neo.lime
        OptionCardState.WRONG -> neo.coralSurface
        OptionCardState.NEUTRAL -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when (state) {
        OptionCardState.CORRECT, OptionCardState.SELECTED -> neo.onLime
        OptionCardState.WRONG -> neo.onCoralSurface
        OptionCardState.NEUTRAL -> MaterialTheme.colorScheme.onSurface
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = if (policy.animationsEnabled) tween(MotionTokens.DURATION_FAST_MS) else tween(0),
        label = "option_fill",
    )

    val bounceScale = remember { Animatable(1f) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(state) {
        if (!policy.animationsEnabled) return@LaunchedEffect
        when (state) {
            OptionCardState.SELECTED, OptionCardState.CORRECT -> {
                bounceScale.snapTo(0.97f)
                bounceScale.animateTo(1f, MotionTokens.bouncySpring())
            }
            OptionCardState.WRONG -> {
                SawalHaptics.reject(view, policy)
                val amplitudes = listOf(-12f, 12f, -8f, 8f, 0f)
                amplitudes.forEach { target ->
                    shakeOffset.animateTo(target, tween(durationMillis = 36))
                }
            }
            OptionCardState.NEUTRAL -> Unit
        }
    }

    SawalCard(
        onClick = if (enabled) onClick else null,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = bounceScale.value
                scaleY = bounceScale.value
                translationX = shakeOffset.value
            },
        containerColor = containerColor,
        border = BorderStroke(neo.borderWidth, neo.border),
        contentPadding = PaddingValues(SawalSpacing.md),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = SawalSpacing.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            LetterBadge(
                letter = letter,
                selected = state == OptionCardState.SELECTED,
                isCorrect = state == OptionCardState.CORRECT,
                isWrong = state == OptionCardState.WRONG,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
            ) {
                if (textContent != null) {
                    textContent()
                } else if (!text.isNullOrBlank()) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = contentColor,
                    )
                }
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
        }
    }
}

@Composable
fun SawalSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> neo.disabledFill
            checked -> neo.lime
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = if (policy.animationsEnabled) tween(MotionTokens.DURATION_FAST_MS) else tween(0),
        label = "switch_track",
    )
    val thumbFraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (policy.animationsEnabled) MotionTokens.snappySpring() else tween(0),
        label = "switch_thumb",
    )

    Box(
        modifier = modifier
            .size(width = 56.dp, height = 32.dp)
            .clip(CircleShape)
            .background(trackColor, CircleShape)
            .border(2.dp, if (enabled) neo.border else neo.disabledBorder, CircleShape)
            .clickable(enabled = enabled) {
                SawalHaptics.tick(view, policy)
                onCheckedChange(!checked)
            }
            .padding(4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset((24.dp.toPx() * thumbFraction).roundToInt(), 0) }
                .size(22.dp)
                .clip(CircleShape)
                .background(if (enabled) NeoInk else neo.disabledContent, CircleShape)
                .border(1.5.dp, neo.border, CircleShape),
        )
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
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .clickable(enabled = enabled) {
                SawalHaptics.tick(view, policy)
                onCheckedChange(!checked)
            }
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
        SawalSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
fun SawalCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val shape = RoundedCornerShape(6.dp)
    val bg = when {
        !enabled -> neo.disabledFill
        checked -> neo.lime
        else -> MaterialTheme.colorScheme.surface
    }
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(shape)
            .background(bg, shape)
            .border(2.dp, if (enabled) neo.border else neo.disabledBorder, shape)
            .clickable(enabled = enabled) {
                SawalHaptics.tick(view, policy)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = neo.onLime,
                modifier = Modifier.size(16.dp),
            )
        }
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
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    Row(
        modifier = modifier
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .clickable(enabled = enabled) {
                SawalHaptics.tick(view, policy)
                onCheckedChange(!checked)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SawalCheckbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
        Spacer(modifier = Modifier.width(SawalSpacing.sm))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SawalRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val clickMod = if (onClick != null) {
        Modifier.clickable(enabled = enabled) {
            SawalHaptics.tick(view, policy)
            onClick()
        }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(
                if (selected) neo.lime else MaterialTheme.colorScheme.surface,
                CircleShape,
            )
            .border(2.dp, if (enabled) neo.border else neo.disabledBorder, CircleShape)
            .then(clickMod),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(NeoInk, CircleShape),
            )
        }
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
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .clickable(enabled = enabled) {
                SawalHaptics.tick(view, policy)
                onClick()
            }
            .padding(vertical = SawalSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SawalRadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
        )
        Spacer(modifier = Modifier.width(SawalSpacing.sm))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    SawalDialog(
        title = title,
        onDismiss = onDismiss,
        modifier = modifier,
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
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SawalDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val neo = SawalTheme.neo
    val shape = MaterialTheme.shapes.large
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .hardShadow(offset = neo.shadowOffset, color = neo.hardShadow, shape = shape)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface, shape)
                .border(neo.borderWidth, neo.border, shape)
                .padding(SawalSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Column(
                verticalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
                content = content,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dismissButton != null) {
                    dismissButton()
                }
                confirmButton()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SawalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val neo = SawalTheme.neo
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.border(neo.borderWidth, neo.border, shape),
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = SawalSpacing.md)
                    .size(width = 44.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(neo.border, CircleShape),
            )
        },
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
                letter = "A",
                text = "It allocates memory on the heap at runtime.",
                state = OptionCardState.SELECTED,
                onClick = {},
            )
        }
    }
}
