package com.yp.jupiter.ui.feature.about

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.isLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val repository = "github.com/pasternak2048/yuriipasternak-jupiter"

@Composable
internal fun AboutScreen(model: MobileModel) {
    var playground by rememberSaveable { mutableStateOf(false) }
    val taps = remember { PlanetTaps() }
    val tap = { if (taps.register(android.os.SystemClock.elapsedRealtime())) playground = true }
    if (playground) GravityPlayground(model) { playground = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = maxWidth >= 540.dp && maxWidth > maxHeight
        if (split) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(.38f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center) {
                    Brand(model, if (this@BoxWithConstraints.maxHeight < 250.dp) 88.dp else 126.dp, tap)
                }
                Column(Modifier.weight(.62f).verticalScroll(rememberScrollState())) {
                    ProjectInfo()
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Brand(model, if (this@BoxWithConstraints.maxHeight < 350.dp) 78.dp else 132.dp, tap)
                ProjectInfo()
            }
        }
    }
}

@Composable
private fun Brand(model: MobileModel, edge: Dp, tap: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val info = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0) }
    val version = info.versionName ?: info.longVersionCode.toString()
    val edition = stringResource(R.string.about_edition)
    val label = "$edition · " + stringResource(R.string.about_version, version)
    val copy = stringResource(R.string.about_copy)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Planet(edge, tap)
        Text("Jupiter", fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
        Text(
            label,
            modifier = Modifier.focusOutline().clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClickLabel = copy) {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                        ClipData.newPlainText("Jupiter", "Jupiter · $edition · $version (${info.longVersionCode})")
                    )
                    if (Build.VERSION.SDK_INT < 33) {
                        model.feedback.notifyUser(R.string.about_copied)
                    }
                }.heightIn(min = JupiterSpacing.touch).wrapContentHeight().padding(horizontal = 12.dp),
            color = colors.primary, style = MaterialTheme.typography.labelLarge,
        )
        Text(stringResource(R.string.about_description), Modifier.padding(bottom = 18.dp),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ProjectInfo() {
    val colors = MaterialTheme.colorScheme
    val links = LocalUriHandler.current
    var address by remember { mutableStateOf<String?>(null) }
    var licenses by rememberSaveable { mutableStateOf(false) }
    fun open(path: String) {
        val url = "https://$repository$path"
        try { links.openUri(url) }
        catch (_: IllegalArgumentException) { address = url }
    }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(colors.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().heightIn(min = JupiterSpacing.touch).padding(horizontal = JupiterSpacing.inset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.about_author), Modifier.weight(1f), color = colors.onSurfaceVariant)
            Text("Yurii Pasternak", fontWeight = FontWeight.Bold)
        }
        ProjectLink(stringResource(R.string.about_github), external = true) { open("") }
        ProjectLink(stringResource(R.string.about_news), external = true) { open("/releases") }
        ProjectLink(stringResource(R.string.about_licenses), external = false) { licenses = true }
        address?.let { url -> SelectionContainer { Text(url, Modifier.padding(JupiterSpacing.inset)) } }
    }
    Text(stringResource(R.string.about_offline), Modifier.padding(top = JupiterSpacing.section),
        style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.about_privacy), Modifier.padding(top = JupiterSpacing.related, bottom = JupiterSpacing.card),
        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    if (licenses) Notices { licenses = false }
}

@Composable
private fun ProjectLink(title: String, external: Boolean, onClick: () -> Unit) {
    HorizontalDivider(Modifier.padding(horizontal = JupiterSpacing.inset), color = MaterialTheme.colorScheme.outline)
    Row(
        Modifier.fillMaxWidth().heightIn(min = JupiterSpacing.touch).focusOutline()
            .clickable(role = Role.Button, onClick = onClick,
                onClickLabel = if (external) stringResource(R.string.about_external) else null)
            .padding(horizontal = JupiterSpacing.inset, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Icon(if (external) JupiterIcons.ArrowUpRight else JupiterIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)

    }
}

@Composable
private fun Notices(close: () -> Unit) {
    val assets = LocalContext.current.assets
    val text by produceState("", assets) {
        value = withContext(Dispatchers.IO) {
            fun read(name: String) = assets.open("licenses/$name.txt").bufferedReader().use { it.readText().trim() }
            "Lucide 0.456.0\n\n" + read("lucide-0.456.0") +
                "\n\nAndroidX (Compose, Room, Media3), Hilt, Kotlin, kotlinx.coroutines\n\n" + read("apache-2.0")
        }
    }
    ThemedDialog(stringResource(R.string.about_licenses), close, actions = {
        TextButton(onClick = close) { Text(stringResource(R.string.close)) }
    }) {
        PopupBody { Text(text, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Planet(edge: Dp, tap: () -> Unit) {
    val tilt = remember { Animatable(-16f) }
    var replay by remember { mutableIntStateOf(0) }
    LaunchedEffect(replay) {
        tilt.snapTo(-16f)
        tilt.animateTo(0f, tween(720))
    }
    val tint = if (MaterialTheme.colorScheme.isLight) MaterialTheme.colorScheme.onBackground else Color.White
    Box(
        modifier = Modifier.size(edge).clip(CircleShape).clickable(
            // The moons provide tap feedback without flashing over the planet.
            interactionSource = null,
            indication = null,
            role = Role.Button,
            onClickLabel = stringResource(R.string.replay_planet_animation),
        ) {
            replay++
            tap()
        },
    ) {
        Icon(
            painter = painterResource(R.drawable.jupiter_eclipse_planet),
            contentDescription = "Jupiter",
            tint = tint,
            modifier = Modifier.matchParentSize(),
        )
        Icon(
            painter = painterResource(R.drawable.jupiter_eclipse_moons),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.matchParentSize().graphicsLayer { rotationZ = tilt.value },
        )
    }
}

internal fun DrawScope.drawJupiter(colors: ColorScheme, orbitTilt: Float? = null, storm: Color = colors.onPrimaryContainer) {
    val r = size.width * 0.286f
    val accent = colors.primaryContainer
    fun orbit(front: Boolean) {
        rotate(orbitTilt ?: return) {
            drawArc(colors.primary, if (front) 0f else 180f, 180f, false,
                topLeft = center - Offset(1.57f * r, .675f * r),
                size = Size(3.14f * r, 1.35f * r),
                alpha = if (front) 1f else .55f, style = Stroke(.043f * r))
            if (front) {
                // Legacy Orbit artwork for the appearance preview.
                val scale = r / 19.71f
                val moon = 1.7f * scale
                drawCircle(colors.primary, moon, center + Offset(25.8f, -7.4f) * scale)
                drawCircle(Color(0xFFFFFFFF), moon * 0.59f, center + Offset(-28.096f, 5.621f) * scale)
                drawCircle(Color(0xFFD6D6D6), moon * 0.69f, center + Offset(-24.758f, 8.004f) * scale)
                drawCircle(Color(0xFFA6A6A6), moon * 0.92f, center + Offset(-20.338f, 10.038f) * scale)
            }
        }
    }
    drawCircle(Brush.radialGradient(listOf(colors.primary.copy(alpha = .16f),
        colors.primary.copy(alpha = 0f)), center, size.width / 2))
    orbit(false)
    drawCircle(accent.copy(alpha = 0.09f), r * 1.22f)
    drawCircle(accent, r)
    rotate(-14f) {
        clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }) {
            for ((y, height) in listOf(-0.78f to 0.13f, -0.47f to 0.25f, 0.09f to 0.12f, 0.32f to 0.28f, 0.73f to 0.06f)) {
                drawRect(colors.onPrimaryContainer.copy(alpha = 0.44f),
                    Offset(0f, center.y + y * r), Size(size.width, height * r))
            }
            drawOval(accent, center + Offset(0.02f * r, 0.22f * r), Size(0.64f * r, 0.36f * r))
            drawOval(storm, center + Offset(0.11f * r, 0.29f * r), Size(0.46f * r, 0.22f * r))
            drawCircle(Brush.radialGradient(listOf(colors.onPrimaryContainer.copy(alpha = 0f),
                colors.onPrimaryContainer.copy(alpha = 0.55f)), center - Offset(r * 0.45f, r * 0.45f), r * 1.65f), r)
        }
    }
    orbit(true)
}
