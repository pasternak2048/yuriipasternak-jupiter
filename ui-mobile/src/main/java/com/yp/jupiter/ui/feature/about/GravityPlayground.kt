package com.yp.jupiter.ui.feature.about

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.jupiterColors
import kotlin.math.*
import kotlin.random.Random
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class Body(val name: Int, val fact: Int, val color: Color, val diameterRatio: Float = 1f)

private val moons = listOf(
    Body(R.string.moon_io, R.string.fact_io, Color(0xFFE5C36D), .69f),
    Body(R.string.moon_europa, R.string.fact_europa, Color(0xFFEDE4D4), .59f),
    Body(R.string.moon_ganymede, R.string.fact_ganymede, Color(0xFFB9AB99)),
    Body(R.string.moon_callisto, R.string.fact_callisto, Color(0xFF908581), .92f),
)
private val jupiter = Body(R.string.gravity_jupiter, R.string.fact_jupiter, Color(0xFFF1DDC1))
private val taurus = Body(R.string.sky_taurus, R.string.fact_taurus, Color(0xFFDEEBFF))
private val aldebaran = Body(R.string.sky_aldebaran, R.string.fact_aldebaran, Color(0xFFFFB26C))
private val pleiades = Body(R.string.sky_pleiades, R.string.fact_pleiades, Color(0xFFBBD9FF))
private const val PLANET_SIZE = .44f

@Composable
internal fun GravityPlayground(model: MobileModel, close: () -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        val scene = remember { GravityScene() }
        val sky = remember { Starfield() }
        val colors = remember {
            jupiterColors(dark = true, accent = jupiter.color).copy(onPrimaryContainer = Color(0xFF542F20))
        }
        val view = LocalView.current
        // Only the playground dialog owns immersive mode. About keeps its own window.
        DisposableEffect(view) {
            val window = (view.parent as DialogWindowProvider).window
            val bars = WindowCompat.getInsetsController(window, view)
            val previous = bars.systemBarsBehavior
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
            onDispose { bars.systemBarsBehavior = previous }
        }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var frame by remember { mutableIntStateOf(0) }
        var selected by remember { mutableStateOf<Int?>(null) }
        var detail by remember { mutableStateOf<Body?>(null) }
        var interaction by remember { mutableIntStateOf(0) }
        var visible by remember { mutableStateOf(true) }
        var chart by remember { mutableStateOf<HiddenSky?>(null) }
        var revealed by remember { mutableStateOf(false) }
        var touching by remember { mutableStateOf(false) }
        val reveal = animateFloatAsState(if (revealed) 1f else 0f,
            tween(if (revealed) 1800 else 650), label = "Hidden sky")
        LaunchedEffect(lifecycle, touching, interaction, selected) {
            if (!touching && selected == null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                delay(30_000L)
                revealed = true
            }
        }
        val accessibility = LocalAccessibilityManager.current
        LaunchedEffect(interaction, selected, detail) {
            visible = true
            if (selected == null) {
                delay(accessibility?.calculateRecommendedTimeoutMillis(5000L, containsText = true,
                    containsControls = true) ?: 5000L)
                visible = false
            }
        }
        LaunchedEffect(scene, lifecycle, view, model) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    combine(model.playback.state, model.preferences.settings) { state, prefs ->
                        state.playing && !state.remote && prefs.visualizationEnabled
                    }.distinctUntilChanged().collectLatest { enabled ->
                        scene.acceptBass(emptyList())
                        if (enabled) model.playback.spectrum.collect { scene.acceptBass(it) }
                    }
                }
                val sensors = view.context.getSystemService(SensorManager::class.java)
                val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
                    ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                val listener = object : SensorEventListener {
                    var neutral: Offset? = null
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                    override fun onSensorChanged(event: SensorEvent) {
                        val x = event.values[0]
                        val y = event.values[1]
                        val current = when (view.display?.rotation) {
                            Surface.ROTATION_90 -> Offset(y, x)
                            Surface.ROTATION_180 -> Offset(x, -y)
                            Surface.ROTATION_270 -> Offset(-y, -x)
                            else -> Offset(-x, y)
                        }
                        val origin = neutral ?: current.also { neutral = it }
                        val delta = current - origin
                        scene.tilt = scene.tilt * .84f + delta * (.16f / max(5f, delta.getDistance()))
                    }
                }
                if (gravity != null) sensors.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
                try {
                    var last = withFrameNanos { it }
                    while (isActive) {
                        withFrameNanos { now ->
                            scene.step(((now - last) / 1e9f).coerceIn(0f, .04f))
                            last = now
                            frame++
                        }
                    }
                } finally {
                    sensors.unregisterListener(listener)
                    scene.tilt = Offset.Zero
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = 28.dp).testTag("gravity")
                .onSizeChanged { chart = HiddenSky(it.toSize()) }
                .pointerInput(scene) {
                    detectTapGestures(
                        onPress = {
                            val bounds = size.toSize()
                            val distance = (it - Offset(bounds.width / 2, bounds.height / 2)).getDistance()
                            val target = if (revealed) chart?.hit(it, 24.dp.toPx()) else null
                            val tapped = when {
                                distance <= bounds.minDimension * PLANET_SIZE * .286f -> jupiter
                                target == HiddenSky.Target.PLEIADES -> pleiades
                                target == HiddenSky.Target.ALDEBARAN -> aldebaran
                                target == HiddenSky.Target.TAURUS -> taurus
                                else -> scene.hit(it, bounds, 26.dp.toPx())?.let { moon -> moons[moon.index] }
                            }
                            touching = true
                            try {
                                coroutineScope {
                                    var dedicated = false
                                    val hold = if (tapped === pleiades) launch {
                                        delay(viewConfiguration.longPressTimeoutMillis)
                                        dedicated = true
                                        detail = pleiades.copy(fact = R.string.sky_dedication)
                                        interaction++
                                    } else null
                                    val released = tryAwaitRelease()
                                    hold?.cancel()
                                    if (released && !dedicated) {
                                        if (tapped === jupiter) revealed = false
                                        detail = tapped
                                        interaction++
                                    }
                                }
                            } finally {
                                touching = false
                            }
                        },
                        onDoubleTap = { scene.reset(); selected = null; detail = null },
                    )
                }.pointerInput(scene) {
                    val tracker = VelocityTracker()
                    detectDragGestures(
                        onDragStart = {
                            detail = null
                            tracker.resetTracking()
                            scene.begin(it, size.toSize(), 36.dp.toPx())
                            selected = scene.held?.index
                            if (selected != null) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        },
                        onDragEnd = {
                            if (selected != null) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE)
                            val v = tracker.calculateVelocity()
                            scene.release(Offset(v.x, v.y), size.toSize())
                            selected = null
                        },
                        onDragCancel = { scene.release(Offset.Zero, size.toSize()); selected = null },
                    ) { change, _ ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scene.drag(change.position, size.toSize())
                    }
                }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    // Observe the frame only in the draw phase.
                    frame
                    with(sky) { drawSky(scene, reveal.value) }
                    val opacity = reveal.value
                    if (opacity > 0f) chart?.let { map ->
                        with(map) { render(opacity, scene.glow, scene.treble) }
                    }
                    with(sky) { drawMoons(scene) }
                }
                Canvas(Modifier.size(minOf(maxWidth, maxHeight) * PLANET_SIZE)) {
                    drawJupiter(colors, storm = Color(0xFFC35E41))
                }
            }
            AnimatedVisibility(visible && detail == null && selected == null, enter = fadeIn(), exit = fadeOut()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.gravity_title), Modifier.weight(1f), color = Color.White,
                        style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = close) {
                        Icon(JupiterIcons.X, stringResource(R.string.close), tint = Color.White)
                    }
                }
            }
            AnimatedVisibility(visible, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val body = selected?.let { moons[it] } ?: detail
                    Text(stringResource(body?.name ?: R.string.gravity_drag),
                        color = body?.color ?: Color.White,
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Text(stringResource(detail?.fact ?: R.string.gravity_tap), color = Color(0xFFACB3C9),
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private class Starfield {
    // Build once in local coordinates with a unit radius.
    private val disk = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, 1f)) }
    private val fractures = Path().apply {
        moveTo(-1f, -.26f)
        quadraticTo(-.52f, -.38f, -.23f, -.06f)
        lineTo(.05f, .03f)
        quadraticTo(.21f, .39f, .86f, .62f)
        moveTo(-.23f, -.06f)
        quadraticTo(-.47f, .29f, -.38f, .98f)
        moveTo(.05f, .03f)
        lineTo(.39f, -.35f)
        quadraticTo(.47f, -.68f, .79f, -.81f)
    }
    private val hairlines = Path().apply {
        moveTo(-.72f, -.85f)
        quadraticTo(-.28f, -.53f, .39f, -.35f)
        lineTo(1f, -.48f)
        moveTo(-1f, .58f)
        lineTo(-.43f, .42f)
        quadraticTo(-.08f, .54f, .12f, 1f)
        moveTo(.27f, .31f)
        lineTo(.58f, .06f)
        lineTo(1f, .11f)
    }
    private val lavaField = Path().apply {
        moveTo(-1f, -.56f)
        cubicTo(-.49f, -.4f, -.81f, .06f, -.3f, .03f)
        cubicTo(.02f, -.01f, -.2f, .42f, .33f, .54f)
        quadraticTo(.49f, .7f, .32f, 1f)
        lineTo(-1f, 1f)
        close()
    }
    private val vent = Path().apply {
        moveTo(-.74f, .14f)
        quadraticTo(-.49f, .11f, -.34f, .36f)
        lineTo(-.51f, .51f)
        quadraticTo(-.76f, .4f, -.74f, .14f)
        close()
    }
    private val terrain = Path().apply {
        moveTo(-1f, -1f)
        lineTo(.37f, -1f)
        cubicTo(.26f, -.51f, -.28f, -.75f, -.19f, -.34f)
        cubicTo(.02f, .06f, -.48f, -.16f, -.56f, .15f)
        quadraticTo(-.63f, .36f, -1f, .31f)
        close()
        moveTo(1f, -.34f)
        cubicTo(.49f, -.26f, .76f, .14f, .36f, .23f)
        cubicTo(-.06f, .27f, .24f, .66f, -.47f, .79f)
        lineTo(-.52f, 1f)
        lineTo(1f, 1f)
        close()
    }
    private val grooves = Path().apply {
        moveTo(-.92f, .58f)
        cubicTo(-.23f, .47f, -.08f, .06f, .21f, -.37f)
        quadraticTo(.33f, -.55f, .76f, -.76f)
        moveTo(-.62f, .64f)
        quadraticTo(-.14f, .43f, .09f, .04f)
    }

    private fun DrawScope.surface(body: Body) {
        when (body.name) {
            R.string.moon_io -> {
                drawCircle(Color(0xFFCC803D), .69f, Offset(.42f, -1.18f))
                drawCircle(Color(0xFFFFECA0), .58f, Offset(.93f, -.19f))
                drawPath(lavaField, Color(0xFFC66532), .82f)
                drawPath(vent, Color(0xFF834324))
                drawCircle(Color(0xFFFFD784), .16f, Offset(-.16f, .72f))
                drawCircle(Color(0xFFA35526), .09f, Offset(-.18f, .59f))
            }
            R.string.moon_europa -> {
                drawPath(hairlines, Color(0xFFA68671), .62f, Stroke(.055f))
                drawPath(fractures, Color(0xFF98694D), .79f, Stroke(.085f))
            }
            R.string.moon_ganymede -> {
                drawPath(terrain, Color(0xFF736457), .72f)
                drawPath(grooves, Color(0xFFF4E7D2), .62f, Stroke(.075f, cap = StrokeCap.Round))
                drawCircle(Color(0xFFDBCDB5), .095f, Offset(.57f, .44f))
            }
            R.string.moon_callisto -> {
                val ice = Color(0xFFE1D9CB)
                drawCircle(ice, .37f, Offset(-.74f, .34f), .54f, Stroke(.085f))
                drawCircle(ice, .14f, Offset(-.53f, .12f), .78f)
                drawCircle(ice, .085f, Offset(-.18f, .45f), .7f)
                drawCircle(ice, .065f, Offset(-.29f, .68f), .86f)
                drawCircle(ice, .095f, Offset(.18f, -.62f), .68f)
                drawCircle(ice, .19f, Offset(.89f, -.08f), .46f)
            }
        }
    }

    private val random = Random(42)
    private val stars = List(210) { Offset(random.nextFloat(), random.nextFloat()) }
    fun DrawScope.drawSky(scene: GravityScene, reveal: Float) {
        val unit = size.orbitUnit
        if (scene.glow > .002f) {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFB2CFFF), Color.Transparent), center, unit * .72f),
                unit * .72f, alpha = scene.glow * .38f)
        }
        val t = scene.meteor
        if (t >= 0f) {
            val start = Offset(size.width * scene.origin, size.height * .08f)
            val travel = Offset(if (scene.origin < .5f) .65f else -.65f, .36f) * unit
            val head = start + travel * t
            val tail = head - travel * .27f
            val alpha = sin(t * PI.toFloat()).coerceIn(0f, 1f)
            drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White), tail, head),
                tail, head, .9.dp.toPx(), alpha = alpha * .52f)
            drawCircle(Color.White, 1.2.dp.toPx(), head, alpha * .8f)
        }
        stars.forEachIndexed { i, star ->
            val p = Offset(star.x * size.width, star.y * size.height) + scene.tilt * (i % 12).dp.toPx()
            drawCircle(Color.White, (.35f + i % 5 * .14f).dp.toPx(), p, alpha = .15f + i % 7 * .07f)
        }
        if (reveal > 0f) drawRect(Color.Black, alpha = reveal * .38f)
    }

    fun DrawScope.drawMoons(scene: GravityScene) {
        val unit = size.orbitUnit
        for (moon in scene.moons) {
            val point = scene.position(moon, size)
            val body = moons[moon.index]
            val color = body.color
            val radius = unit * body.diameterRatio * (if (moon === scene.held) .078f else .06f)
            drawCircle(color, radius * 1.22f, point, .09f)
            drawCircle(color, radius, point)
            translate(point.x, point.y) {
                scale(radius, radius, Offset.Zero) {
                    clipPath(disk) { surface(body) }
                }
            }
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0x40542F20)),
                point - Offset(radius * .45f, radius * .45f), radius * 1.65f), radius, point)
        }
    }
}
