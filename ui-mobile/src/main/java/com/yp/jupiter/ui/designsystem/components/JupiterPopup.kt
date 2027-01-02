package com.yp.jupiter.ui.designsystem.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout

internal val PopupActionHeight = JupiterSpacing.touch

@Composable
internal fun CancelButton(onDismiss: () -> Unit) {
    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
}

@Composable
internal fun DestructiveButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
    ) { Text(label) }
}

@Composable
internal fun GroupDivider() {
    HorizontalDivider(thickness = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun ThemedDialog(
    title: String,
    onDismiss: () -> Unit,
    sheet: Boolean = false,
    editor: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    JupiterPopup(onDismiss, sheet, actions, editor = editor, header = {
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
    editor: Boolean = false,
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bottom = sheet && !LocalWideLayout.current
    val body: @Composable () -> Unit = {
        val compact = editor && LocalWideLayout.current &&
            WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        Column(modifier.fillMaxWidth().padding(horizontal = JupiterSpacing.screen)
            .padding(top = if (bottom || compact) 0.dp else JupiterSpacing.screen, bottom = if (compact) 0.dp else JupiterSpacing.card)) {
            if (!compact) {
                header()
                Spacer(Modifier.height(JupiterSpacing.card))
            }
            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                Column(Modifier.fillMaxWidth().weight(1f, fill = false), content = content)
            }
            if (actions != null) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = if (compact) 0.dp else JupiterSpacing.card),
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
    } else if (editor) {
        Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
        )) {
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = JupiterSpacing.inset)
                .widthIn(max = if (LocalWideLayout.current) 640.dp else 420.dp)) {
                Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer,
                    contentColor = colors.onSurface, content = body)
            }
        }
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
