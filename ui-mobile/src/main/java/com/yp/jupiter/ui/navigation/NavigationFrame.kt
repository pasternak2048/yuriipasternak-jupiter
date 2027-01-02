package com.yp.jupiter.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.theme.JupiterMotion
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.designsystem.theme.accentOutline

@Composable
internal fun NavigationFrame(
    fullScreen: Boolean,
    selected: Tab?,
    onSelect: (Tab) -> Unit,
    content: @Composable ColumnScope.(androidx.compose.ui.unit.Dp) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
        val wide = maxWidth >= 640.dp && maxWidth > maxHeight
        val rail = wide && !fullScreen
        val width = maxWidth - if (rail) 86.dp else 0.dp
        CompositionLocalProvider(LocalWideLayout provides wide) {
            Row(Modifier.fillMaxSize()) {
                if (rail) {
                    Column(
                        Modifier.width(86.dp).fillMaxHeight().selectableGroup().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    ) {
                        Tab.entries.forEach { NavigationItem(it, selected, onSelect, Modifier.fillMaxWidth()) }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().imePadding()) {
                    content(width)
                    if (!fullScreen && !wide) BottomNavigation(selected, onSelect)
                }
            }
        }
    }
}

@Composable
private fun BottomNavigation(selected: Tab?, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (colors.outlineVariant != Color.Transparent) HorizontalDivider(color = colors.outlineVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Tab.entries.forEach { NavigationItem(it, selected, onSelect, Modifier.weight(1f)) }
    }
}

@Composable
private fun NavigationItem(tab: Tab, selected: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val active = selected == tab
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val color by animateColorAsState(
        if (active) colors.primary else colors.onSurfaceVariant, tween(160), label = "Tab tint",
    )
    val indicator by animateFloatAsState(if (active) 1f else 0f, tween(JupiterMotion.selection), label = "Tab selection")
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .focusOutline()
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = active,
                role = Role.Tab,
                onClick = {
                    if (!active) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
                    onSelect(tab)
                },
            )
            .padding(horizontal = 2.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(60.dp, 32.dp).accentOutline(colors, active).drawBehind {
                val inset = size.width * .22f * (1f - indicator)
                drawRoundRect(
                    colors.primaryContainer.copy(alpha = indicator),
                    Offset(inset, 0f), Size(size.width - 2 * inset, size.height),
                    CornerRadius(size.height / 2),
                )
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(tab.icon, contentDescription = null, tint = if (active) colors.onPrimaryContainer else color)
        }
        Text(
            text = stringResource(tab.title),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}
