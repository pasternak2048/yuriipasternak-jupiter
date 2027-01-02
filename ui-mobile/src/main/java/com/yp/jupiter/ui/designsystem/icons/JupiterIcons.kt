package com.yp.jupiter.ui.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Lucide 0.456.0 from Jupiter-prototype-v0.0.1.html. SVG primitives are expressed
 * as equivalent paths. The license ships in assets/licenses/lucide-0.456.0.txt.
 */
internal object JupiterIcons {
    val Starlight by icon("starlight", "M10 3Q11 12 19 13Q11 14 10 22Q9 14 1 13Q9 12 10 3Z", "M19 2v6M16 5h6")
    val Constellation by icon("constellation", "M5 15l4-8 6 5 4-7M15 12l3 7",
        circle(5, 15, 2), circle(9, 7, 2), circle(15, 12, 2), circle(19, 5, 2), circle(18, 19, 2))
    val Rocket by icon("rocket", "M7 13Q10 3 21 3Q21 14 11 17Z", circle(15, 9, 2),
        "M9 9H6L2 13h5M15 15v3l-4 4v-5M7 17l-4 4")
    val Infinity by icon("infinity", "M12 12C8 5 2 5 2 12S8 19 12 12S22 5 22 12S16 19 12 12Z")
    val FileInput by icon("file-input", "M4 22h14a2 2 0 0 0 2-2V7l-5-5H6a2 2 0 0 0-2 2v4",
        "M14 2v4a2 2 0 0 0 2 2h4", "M2 15h10", "m9 18 3-3-3-3")
    val FileOutput by icon("file-output", "M14 2v4a2 2 0 0 0 2 2h4", "M4 7V4a2 2 0 0 1 2-2 2 2 0 0 0-2 2",
        "M4.063 20.999a2 2 0 0 0 2 1L18 22a2 2 0 0 0 2-2V7l-5-5H6", "m5 11-3 3", "m5 17-3-3h10")
    val Rename by icon("rename", "M4 16 16 4a3 3 0 0 1 4 4L8 20l-5 1z", "M14 6l4 4")
    val Copy by icon("copy", "M8 8h12v12H8z", "M15 5V3H3v12h2")
    val Trash by icon("trash", "M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7m4-7v7")
    val Statistics by icon("statistics", "M3 3v17h18", "M8 15v-4", "M13 15V5", "M18 15V8")
    val Trophy by icon("trophy", "M6 9H4.5a2.5 2.5 0 0 1 0-5H6", "M18 9h1.5a2.5 2.5 0 0 0 0-5H18",
        "M4 22h16", "M10 14.66V17c0 .55-.47.98-.97 1.21C7.85 18.75 7 20.24 7 22",
        "M14 14.66V17c0 .55.47.98.97 1.21C16.15 18.75 17 20.24 17 22", "M18 2H6v7a6 6 0 0 0 12 0V2Z")
    val Upload by icon("upload", "M4 15v4a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-4", "M12 15V3m-5 5 5-5 5 5")
    val Download by icon("download", "M4 15v4a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-4", "M12 3v12m-5-5 5 5 5-5")
    val History by icon("history", "M3 5v5h5", "M3 10a9 9 0 1 1 1 7", "M12 7v5l3 2")
    val Disc by icon("disc", circle(12, 12, 10), circle(12, 12, 3), "M6 12a6 6 0 0 1 6-6M18 12a6 6 0 0 1-6 6")
    // Additional Lucide list glyph for the queue shortcut.
    val ListFilter by icon("list-filter", "M2 5h20", "M6 12h12", "M10 19h4")
    val Clock by icon("clock", circle(12, 12, 10), "M12 6v6l4 2")
    val Settings by icon(
        "settings",
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
        circle(12, 12, 3),
    )
    val Languages by icon(
        "languages",
        "m5 8 6 6",
        "m4 14 6-6 2-3",
        "M2 5h12",
        "M7 2h1",
        "m22 22-5-10-5 10",
        "M14 18h6",
    )
    val ListIcon by icon("list", "M8 6h13", "M8 12h13", "M8 18h13", "M3 6h.01", "M3 12h.01", "M3 18h.01")
    val Bluetooth by icon("bluetooth", "M6 7l12 10-6 5V2l6 5L6 17")
    val SlidersHorizontal by icon("sliders-horizontal", "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3",
        "M21 20h-5", "M12 20H3", "M14 2v4", "M8 10v4", "M16 18v4")
    val Spectrum by icon("spectrum", "M3 10v4 M7 6v12 M12 3v18 M17 8v8 M21 10v4")
    val Palette by icon("palette", "M12 2C6 2 2 6 2 12s4 10 10 10c2 0 3-2 2-4s0-3 2-3h2c6 0 5-13-6-13Z", "M7 12h.2 M9 8h.2 M14 7h.2 M18 10h.2")
    val Info by icon("info", "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0", "M12 11v5 M12 7.5v.1")
    val ArrowUpRight by icon("arrow-up-right", "M7 17 17 7", "M7 7h10v10")
    val ArrowUp by icon("arrow-up", "m5 12 7-7 7 7", "M12 19V5")
    val Check by icon("check", "M20 6 9 17l-5-5")
    val ChevronLeft by icon("chevron-left", "m15 18-6-6 6-6")
    val ChevronRight by icon("chevron-right", "m9 18 6-6-6-6")
    val CircleAlert by icon("circle-alert", circle(12, 12, 10), "M12 8L12 12", "M12 16L12.01 16")
    val EllipsisVertical by icon("ellipsis-vertical", circle(12, 12, 1), circle(12, 5, 1), circle(12, 19, 1))
    val Folder by icon(
        "folder",
        "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z",
    )
    private const val HEART_PATH =
        "M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"
    val Heart by icon("heart", HEART_PATH)
    val HeartFilled by icon("heart-filled", HEART_PATH, filled = true)
    val House by icon(
        "house",
        "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
        "M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
    )
    val LockKeyhole by icon(
        "lock-keyhole",
        circle(12, 16, 1),
        "M5 10H19a2 2 0 0 1 2 2V20a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V12a2 2 0 0 1 2-2Z",
        "M7 10V7a5 5 0 0 1 10 0v3",
    )
    val Music by icon("music", "M9 18V5l12-2v13", circle(6, 18, 3), circle(18, 16, 3))
    val Pause by icon(
        "pause",
        "M15 4H17a1 1 0 0 1 1 1V19a1 1 0 0 1-1 1H15a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1Z",
        "M7 4H9a1 1 0 0 1 1 1V19a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1Z",
    )
    val Play by icon("play", "M6 3 20 12 6 21 6 3Z")
    val Plus by icon("plus", "M5 12h14", "M12 5v14")
    val RefreshCw by icon(
        "refresh-cw",
        "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
        "M21 3v5h-5",
        "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
        "M8 16H3v5",
    )
    val Repeat by icon(
        "repeat",
        "m17 2 4 4-4 4",
        "M3 11v-1a4 4 0 0 1 4-4h14",
        "m7 22-4-4 4-4",
        "M21 13v1a4 4 0 0 1-4 4H3",
    )
    val Search by icon("search", circle(11, 11, 8), "m21 21-4.3-4.3")
    val Shuffle by icon(
        "shuffle",
        "M2 18h1.4c1.3 0 2.5-.6 3.3-1.7l6.1-8.6c.7-1.1 2-1.7 3.3-1.7H22",
        "m18 2 4 4-4 4",
        "M2 6h1.9c1.5 0 2.9.9 3.6 2.2",
        "M22 18h-5.9c-1.3 0-2.6-.7-3.3-1.8l-.5-.8",
        "m18 14 4 4-4 4",
    )
    val SkipBack by icon("skip-back", "M19 20 9 12 19 4 19 20Z", "M5 19L5 5")
    val SkipForward by icon("skip-forward", "M5 4 15 12 5 20 5 4Z", "M19 5L19 19")
    val UserRound by icon("user-round", circle(12, 8, 5), "M20 21a8 8 0 0 0-16 0")
    val X by icon("x", "M18 6 6 18", "m6 6 12 12")

    private fun circle(cx: Int, cy: Int, r: Int) =
        "M${cx - r} $cy a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 -${2 * r} 0Z"

    private fun icon(name: String, vararg paths: String, filled: Boolean = false) = lazy {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        paths.forEach { path ->
            builder.addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        builder.build()
    }
}
