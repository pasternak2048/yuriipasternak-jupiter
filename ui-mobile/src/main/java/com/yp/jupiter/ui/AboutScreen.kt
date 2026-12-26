package com.yp.jupiter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val repository = "github.com/pasternak2048/yuriipasternak-jupiter"

@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }
    var showAddress by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
        BackAction(R.string.settings, onBack)
        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Planet()
            Text("Jupiter", fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
            if (!version.isNullOrBlank()) {
                Text(stringResource(R.string.about_version, version), color = colors.onSurfaceVariant)
            }
            Text(stringResource(R.string.about_description), Modifier.padding(16.dp), textAlign = TextAlign.Center)
        }
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(colors.surfaceContainer)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.about_author), color = colors.onSurfaceVariant)
                Text("Yurii Pasternak", fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = colors.outline)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    try { links.openUri("https://$repository") }
                    catch (_: IllegalArgumentException) { showAddress = true }
                }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.about_github), Modifier.weight(1f), color = colors.primary, fontWeight = FontWeight.Bold)
                Icon(JupiterIcons.ChevronRight, null, tint = colors.primary)
            }
            if (showAddress) androidx.compose.foundation.text.selection.SelectionContainer {
                Text(repository, Modifier.padding(16.dp))
            }
        }
        Text(stringResource(R.string.about_privacy), Modifier.padding(top = 20.dp),
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun Planet() {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.size(108.dp)) {
        val r = size.width * 0.286f
        val accent = colors.primaryContainer
        fun orbit(front: Boolean) {
            rotate(-20f) {
                drawArc(colors.primary, if (front) 0f else 180f, 180f, false,
                    topLeft = center - Offset(1.57f * r, .675f * r),
                    size = Size(3.14f * r, 1.35f * r),
                    alpha = if (front) 1f else .55f, style = Stroke(.043f * r))
                if (front) drawCircle(colors.primary, .086f * r, center + Offset(1.31f * r, -.375f * r))
            }
        }
        orbit(false)
        drawCircle(accent.copy(alpha = 0.09f), r * 1.22f)
        drawCircle(accent, r)
        rotate(-14f) {
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }) {
                for ((y, height) in listOf(-0.78f to 0.13f, -0.47f to 0.25f, 0.09f to 0.12f, 0.32f to 0.28f, 0.73f to 0.06f)) {
                    drawRect(colors.background.copy(alpha = 0.44f),
                        Offset(0f, center.y + y * r), Size(size.width, height * r))
                }
                drawOval(accent, center + Offset(0.02f * r, 0.22f * r), Size(0.64f * r, 0.36f * r))
                drawOval(colors.onPrimaryContainer, center + Offset(0.11f * r, 0.29f * r), Size(0.46f * r, 0.22f * r))
                drawCircle(Brush.radialGradient(listOf(colors.background.copy(alpha = 0f),
                    colors.background.copy(alpha = 0.55f)), center - Offset(r * 0.45f, r * 0.45f), r * 1.65f), r)
            }
        }
        orbit(true)
    }
}
