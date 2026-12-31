package com.yp.jupiter.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

internal val PopupActionHeight = 48.dp

@Composable
internal fun GroupDivider() {
    HorizontalDivider(thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun ThemedDialog(
    title: String,
    onDismiss: () -> Unit,
    sheet: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    JupiterPopup(onDismiss, sheet, actions, header = {
        Text(title, Modifier.semantics { heading() }.then(if (sheet) Modifier.slowMarquee() else Modifier),
            style = MaterialTheme.typography.titleMedium, maxLines = if (sheet) 1 else 2, overflow = TextOverflow.Ellipsis)
    }, content = content)
}

/** The body owns its scroll state so lazy lists and editable forms can share chrome. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JupiterPopup(
    onDismiss: () -> Unit,
    sheet: Boolean,
    actions: (@Composable RowScope.() -> Unit)?,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bottom = sheet && !LocalWideLayout.current
    val body: @Composable () -> Unit = {
        Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)
            .padding(top = if (bottom) 0.dp else 20.dp, bottom = 12.dp)) {
            header()
            Spacer(Modifier.height(JupiterSpacing.card))
            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                Column(Modifier.fillMaxWidth().weight(1f, fill = false), content = content)
            }
            if (actions != null) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = JupiterSpacing.card),
                    itemVerticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.related, androidx.compose.ui.Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) { actions() }
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    if (bottom) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceContainer,
            contentColor = colors.onSurface,
        ) { body() }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer,
                contentColor = colors.onSurface, content = body)
        }
    }
}

@Composable
fun PopupBody(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), content = content)
}

@Composable
internal fun JupiterMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: androidx.compose.ui.window.PopupProperties = androidx.compose.ui.window.PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(expanded, onDismissRequest, modifier, properties = properties,
        shape = MaterialTheme.shapes.medium, containerColor = MaterialTheme.colorScheme.surfaceContainer,
        content = content)
}
