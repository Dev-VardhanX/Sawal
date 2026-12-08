package com.devvardhan.sawal.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SawalTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: List<SawalTopBarAction> = emptyList(),
    overflowActions: List<SawalTopBarAction> = emptyList(),
    extraActions: (@Composable RowScope.() -> Unit)? = null,
) {
    require(actions.size <= 2) { "SawalTopBar supports at most 2 primary actions; use overflowActions." }
    var overflowExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        modifier = modifier,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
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
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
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
        },
        actions = {
            actions.forEach { action ->
                if (action.icon != null) {
                    IconButton(
                        onClick = action.onClick,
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
                    TextButton(
                        onClick = action.onClick,
                        enabled = action.enabled,
                        modifier = Modifier.sizeIn(minHeight = SawalSpacing.minTouchTarget),
                    ) {
                        Text(
                            text = action.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
                    ) {
                        overflowActions.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(text = item.label) },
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
        },
    )
}

@Composable
fun SawalBottomBar(
    tabs: List<SawalNavTab>,
    selectedRouteKey: String,
    onSelectTab: (SawalNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        tabs.forEach { tab ->
            val selected = tab.routeKey == selectedRouteKey
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (tab.badgeCount > 0) {
                                Badge {
                                    Text(
                                        text = if (tab.badgeCount > 99) "99+" else tab.badgeCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.icon,
                            contentDescription = tab.label,
                        )
                    }
                },
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SawalTabRow(
    selectedTabIndex: Int,
    tabs: List<String>,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    PrimaryTabRow(
        selectedTabIndex = selectedTabIndex,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        tabs.forEachIndexed { index, title ->
            Tab(
                selected = selectedTabIndex == index,
                onClick = { onSelectTab(index) },
                text = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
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
    Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        containerColor = containerColor,
        contentWindowInsets = contentWindowInsets,
        content = content,
    )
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
            overflowActions = listOf(
                SawalTopBarAction(label = "Archive", onClick = {}),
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
                SawalNavTab("approvals", "Approvals", Icons.Default.Home, badgeCount = 3),
                SawalNavTab("profile", "Profile", Icons.Default.Person),
            ),
            selectedRouteKey = "approvals",
            onSelectTab = {},
        )
    }
}
