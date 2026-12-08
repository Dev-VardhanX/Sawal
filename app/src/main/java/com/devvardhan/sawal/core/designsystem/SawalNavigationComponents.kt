package com.devvardhan.sawal.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.motion.MotionTokens
import com.devvardhan.sawal.core.designsystem.motion.SawalHaptics

data class SawalTopBarAction(
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
)

data class SawalNavTab(
    val routeKey: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val badgeCount: Int = 0,
)

@Composable
fun SawalTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showWordmark: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: List<SawalTopBarAction> = emptyList(),
    overflowActions: List<SawalTopBarAction> = emptyList(),
    extraActions: (@Composable RowScope.() -> Unit)? = null,
) {
    require(actions.size <= 2) { "SawalTopBar supports at most 2 primary actions; use overflowActions." }
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    var overflowExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 60.dp)
                .padding(horizontal = SawalSpacing.md, vertical = SawalSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = {
                        SawalHaptics.tick(view, policy)
                        onBack()
                    },
                    modifier = Modifier.sizeIn(
                        minWidth = SawalSpacing.minTouchTarget,
                        minHeight = SawalSpacing.minTouchTarget,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_navigate_back),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                if (showWordmark) {
                    SawalWordmark()
                }
                Text(
                    text = title,
                    style = if (showWordmark) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            actions.forEach { action ->
                if (action.icon != null) {
                    IconButton(
                        onClick = {
                            SawalHaptics.tick(view, policy)
                            action.onClick()
                        },
                        enabled = action.enabled,
                        modifier = Modifier.sizeIn(
                            minWidth = SawalSpacing.minTouchTarget,
                            minHeight = SawalSpacing.minTouchTarget,
                        ),
                    ) {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = action.label,
                        )
                    }
                } else {
                    TertiaryButton(
                        text = action.label,
                        onClick = action.onClick,
                        enabled = action.enabled,
                    )
                }
            }
            if (extraActions != null) {
                extraActions()
            }
            if (overflowActions.isNotEmpty()) {
                Box {
                    IconButton(
                        onClick = { overflowExpanded = true },
                        modifier = Modifier.sizeIn(
                            minWidth = SawalSpacing.minTouchTarget,
                            minHeight = SawalSpacing.minTouchTarget,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                        )
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surface)
                            .border(neo.borderWidth, neo.border, MaterialTheme.shapes.medium),
                    ) {
                        overflowActions.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(text = item.label, style = MaterialTheme.typography.bodyLarge) },
                                enabled = item.enabled,
                                leadingIcon = item.icon?.let { vec ->
                                    { Icon(imageVector = vec, contentDescription = null) }
                                },
                                onClick = {
                                    overflowExpanded = false
                                    item.onClick()
                                },
                            )
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(neo.borderWidth)
                .background(neo.border),
        )
    }
}

@Composable
fun SawalBottomBar(
    tabs: List<SawalNavTab>,
    selectedRouteKey: String,
    onSelectTab: (SawalNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(neo.borderWidth)
                .background(neo.border),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SawalSpacing.sm, vertical = SawalSpacing.sm),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = tab.routeKey == selectedRouteKey
                val pillBg by animateColorAsState(
                    targetValue = if (selected) neo.lime else Color.Transparent,
                    animationSpec = if (policy.animationsEnabled) tween(MotionTokens.DURATION_FAST_MS) else tween(0),
                    label = "nav_pill_bg",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.12f else 1f,
                    animationSpec = if (policy.animationsEnabled) MotionTokens.bouncySpring() else tween(0),
                    label = "nav_icon_bounce",
                )
                val badgeScale by animateFloatAsState(
                    targetValue = if (tab.badgeCount > 0) 1f else 0f,
                    animationSpec = if (policy.animationsEnabled) MotionTokens.snappySpring() else tween(0),
                    label = "nav_badge_scale",
                )

                val interactionSource = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = SawalSpacing.minTouchTarget)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                SawalHaptics.tick(view, policy)
                                onSelectTab(tab)
                            },
                        )
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg, CircleShape)
                            .then(
                                if (selected) {
                                    Modifier.border(2.dp, neo.border, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = SawalSpacing.md, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) neo.onLime else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                            )
                            if (tab.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .graphicsLayer {
                                            scaleX = badgeScale
                                            scaleY = badgeScale
                                            translationX = 8.dp.toPx()
                                            translationY = (-4).dp.toPx()
                                        }
                                        .sizeIn(minWidth = 18.dp, minHeight = 18.dp)
                                        .clip(CircleShape)
                                        .background(neo.coral, CircleShape)
                                        .border(1.5.dp, neo.border, CircleShape)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (tab.badgeCount > 99) "99+" else tab.badgeCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = neo.onCoral,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun SawalTabRow(
    selectedTabIndex: Int,
    tabs: List<String>,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SawalSpacing.md, vertical = SawalSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
        ) {
            tabs.forEachIndexed { index, title ->
                val selected = selectedTabIndex == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 42.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) neo.lime else MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape,
                        )
                        .border(2.dp, neo.border, CircleShape)
                        .clickable {
                            SawalHaptics.tick(view, policy)
                            onSelectTab(index)
                        }
                        .padding(horizontal = SawalSpacing.md, vertical = SawalSpacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) neo.onLime else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(neo.borderWidth)
                .background(neo.border),
        )
    }
}

@Composable
fun SawalScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    content: @Composable (PaddingValues) -> Unit,
) {
    val bgModifier = if (containerColor == MaterialTheme.colorScheme.background) {
        Modifier.neoGridBackground(
            backgroundColor = containerColor,
            lineColor = SawalTheme.neo.gridLine,
        )
    } else {
        Modifier.background(containerColor)
    }
    Box(modifier = modifier.then(bgModifier)) {
        Scaffold(
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            floatingActionButton = floatingActionButton,
            containerColor = Color.Transparent,
            contentWindowInsets = contentWindowInsets,
            content = content,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SawalTopBarPreview() {
    SawalTheme {
        SawalTopBar(
            title = "Operating Systems",
            subtitle = "CSE · Sem 4",
            onBack = {},
            actions = listOf(
                SawalTopBarAction(label = "Refresh", icon = Icons.Default.Refresh, onClick = {}),
            ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SawalBottomBarPreview() {
    SawalTheme {
        SawalBottomBar(
            tabs = listOf(
                SawalNavTab("home", "Home", Icons.Default.Home),
                SawalNavTab("profile", "Profile", Icons.Default.Person, badgeCount = 2),
            ),
            selectedRouteKey = "home",
            onSelectTab = {},
        )
    }
}
