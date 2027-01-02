package com.yp.jupiter.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.PopupBody
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.*
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.yp.jupiter.playback.CastOutput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor

typealias JupiterActivity = androidx.fragment.app.FragmentActivity

class JupiterCastOptions : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(BuildConfig.CAST_RECEIVER_ID.ifBlank {
            CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
        })
        .setStopReceiverApplicationWhenEndingSession(true)
        .setResumeSavedSession(false)
        .setCastMediaOptions(CastMediaOptions.Builder()
            .setMediaSessionEnabled(false).setNotificationOptions(null).build())
        .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

private const val LAN = "android.permission.ACCESS_LOCAL_NETWORK"

@Composable
internal fun MainActivity.OutputButton() {
    val context = LocalContext.current
    val sdk by CastOutput.context.collectAsState()
    var explain by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    fun initialize() {
        loading = true
        fun failed() { loading = false; error = R.string.cast_unavailable }
        try {
            CastContext.getSharedInstance(context.applicationContext, Dispatchers.IO.asExecutor())
                .addOnSuccessListener {
                    loading = false
                    open = true
                    CastOutput.enable(it)
                }.addOnFailureListener { failed() }
        } catch (_: Exception) { failed() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) initialize() else error = R.string.cast_permission
    }
    val label = stringResource(R.string.cast_title)
    val cast = sdk
    var state by remember(cast) { mutableIntStateOf(cast?.castState ?: CastState.NO_DEVICES_AVAILABLE) }
    DisposableEffect(cast) {
        val listener = CastStateListener { state = it }
        cast?.addCastStateListener(listener)
        onDispose { cast?.removeCastStateListener(listener) }
    }
    if (open && cast != null) CastDialog(cast, state) { open = false }
    val connected = state == CastState.CONNECTED
    val description = if (connected) stringResource(R.string.cast_connected) else label
    IconButton(onClick = { if (cast == null) explain = true else open = true }, enabled = !loading) {
        val tint = if (connected) MaterialTheme.colorScheme.primary else LocalContentColor.current
        if (loading || state == CastState.CONNECTING) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        } else Canvas(Modifier.size(24.dp).semantics { contentDescription = description }) {
            val stroke = Stroke(2.dp.toPx())
            val origin = Offset(2.dp.toPx(), 21.dp.toPx())
            drawCircle(tint, 1.5.dp.toPx(), origin)
            for (r in listOf(5.dp.toPx(), 9.dp.toPx())) {
                drawArc(tint, 270f, 90f, false, origin - Offset(r, r), Size(r*2, r*2), style = stroke)
            }
            if (connected) drawCircle(tint, 3.dp.toPx(), Offset(15.dp.toPx(), 10.dp.toPx()))
            val corner = Offset(22.dp.toPx(), 4.dp.toPx())
            drawLine(tint, Offset(origin.x, 10.dp.toPx()), Offset(origin.x, corner.y), stroke.width)
            drawLine(tint, Offset(origin.x, corner.y), corner, stroke.width)
            drawLine(tint, corner, Offset(corner.x, origin.y), stroke.width)
            drawLine(tint, Offset(corner.x, origin.y), Offset(14.dp.toPx(), origin.y), stroke.width)
        }
    }
    if (explain || error != 0) {
        fun dismiss() { explain = false; error = 0 }
        ThemedDialog(label, ::dismiss, actions = {
            TextButton(onClick = ::dismiss) { Text(stringResource(com.yp.jupiter.ui.R.string.cancel)) }
            Button(onClick = {
                dismiss()
                if (Build.VERSION.SDK_INT >= 37 && context.checkSelfPermission(LAN) != PackageManager.PERMISSION_GRANTED)
                    permission.launch(LAN)
                else initialize()
            }) { Text(stringResource(R.string.cast_connect)) }
        }) {
            PopupBody { Text(stringResource(if (error != 0) error else R.string.cast_notice)) }
        }
    }
}
