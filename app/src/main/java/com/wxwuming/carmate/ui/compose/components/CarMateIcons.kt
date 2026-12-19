/** CarMate 极轻量统一细线圆角矢量图标集（替代 30MB 的 material-icons-extended）。 */
package com.wxwuming.carmate.ui.compose.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** 24dp 统一 1.9dp 轻盈圆角线条图标集，零额外依赖、总字节数仅 ~15 KB。 */
object CarMateIcons {
    private val Ink = SolidColor(Color.Black)

    private fun icon(
        name: String,
        strokeWidth: Float = 1.9f,
        block: PathBuilder.() -> Unit,
    ): ImageVector =
        ImageVector
            .Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).path(
                fill = null,
                stroke = Ink,
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            ).build()

    private fun filledIcon(
        name: String,
        block: PathBuilder.() -> Unit,
    ): ImageVector =
        ImageVector
            .Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).path(
                fill = Ink,
                pathBuilder = block,
            ).build()

    // ---- 导航与方向 ----
    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            moveTo(19f, 12f)
            lineTo(5f, 12f)
            moveTo(11f, 6f)
            lineTo(5f, 12f)
            lineTo(11f, 18f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            moveTo(9f, 6f)
            lineTo(15f, 12f)
            lineTo(9f, 18f)
        }
    }

    val ExpandMore: ImageVector by lazy {
        icon("ExpandMore") {
            moveTo(6f, 9f)
            lineTo(12f, 15f)
            lineTo(18f, 9f)
        }
    }

    val ExpandLess: ImageVector by lazy {
        icon("ExpandLess") {
            moveTo(6f, 15f)
            lineTo(12f, 9f)
            lineTo(18f, 15f)
        }
    }

    // ---- 底部导航四目的地 ----
    val Car: ImageVector by lazy {
        icon("Car") {
            moveTo(5f, 11f)
            lineTo(6.6f, 6.8f)
            curveTo(7f, 5.7f, 8f, 5f, 9.2f, 5f)
            lineTo(14.8f, 5f)
            curveTo(16f, 5f, 17f, 5.7f, 17.4f, 6.8f)
            lineTo(19f, 11f)
            moveTo(3.5f, 11f)
            lineTo(20.5f, 11f)
            curveTo(21.1f, 11f, 21.5f, 11.4f, 21.5f, 12f)
            lineTo(21.5f, 16.5f)
            curveTo(21.5f, 17.1f, 21.1f, 17.5f, 20.5f, 17.5f)
            lineTo(3.5f, 17.5f)
            curveTo(2.9f, 17.5f, 2.5f, 17.1f, 2.5f, 16.5f)
            lineTo(2.5f, 12f)
            curveTo(2.5f, 11.4f, 2.9f, 11f, 3.5f, 11f)
            close()
            moveTo(5.5f, 17.5f)
            lineTo(5.5f, 19.5f)
            moveTo(18.5f, 17.5f)
            lineTo(18.5f, 19.5f)
            moveTo(6.5f, 14.2f)
            lineTo(7.5f, 14.2f)
            moveTo(16.5f, 14.2f)
            lineTo(17.5f, 14.2f)
        }
    }

    val Garage: ImageVector by lazy {
        icon("Garage") {
            moveTo(3f, 10.5f)
            lineTo(12f, 4f)
            lineTo(21f, 10.5f)
            moveTo(5f, 9.5f)
            lineTo(5f, 20f)
            lineTo(19f, 20f)
            lineTo(19f, 9.5f)
            moveTo(8f, 14f)
            lineTo(16f, 14f)
            moveTo(8f, 17f)
            lineTo(16f, 17f)
        }
    }

    val Pulse: ImageVector by lazy {
        icon("Pulse") {
            moveTo(3f, 12f)
            lineTo(7f, 12f)
            lineTo(9.5f, 6.5f)
            lineTo(13.5f, 17.5f)
            lineTo(16.5f, 12f)
            lineTo(21f, 12f)
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            moveTo(4f, 7f)
            lineTo(14f, 7f)
            moveTo(18f, 7f)
            lineTo(20f, 7f)
            moveTo(16f, 5f)
            lineTo(16f, 9f)
            moveTo(4f, 12f)
            lineTo(7f, 12f)
            moveTo(11f, 12f)
            lineTo(20f, 12f)
            moveTo(9f, 10f)
            lineTo(9f, 14f)
            moveTo(4f, 17f)
            lineTo(13f, 17f)
            moveTo(17f, 17f)
            lineTo(20f, 17f)
            moveTo(15f, 15f)
            lineTo(15f, 19f)
        }
    }

    // ---- 主动作与连接状态 ----
    val Play: ImageVector by lazy {
        filledIcon("Play") {
            moveTo(8f, 5.5f)
            lineTo(18.5f, 12f)
            lineTo(8f, 18.5f)
            close()
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(6f, 18f)
        }
    }

    val Power: ImageVector by lazy {
        icon("Power") {
            moveTo(12f, 3.5f)
            lineTo(12f, 11f)
            moveTo(7.2f, 6.6f)
            curveTo(4.7f, 8.8f, 4.2f, 12.6f, 6.1f, 15.6f)
            curveTo(8.1f, 18.8f, 12.3f, 19.9f, 15.6f, 18f)
            curveTo(18.9f, 16.1f, 20f, 11.9f, 18.1f, 8.6f)
            curveTo(17.6f, 7.8f, 17f, 7.1f, 16.3f, 6.6f)
        }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            moveTo(12f, 3f)
            curveTo(17f, 3f, 21f, 7f, 21f, 12f)
            curveTo(21f, 17f, 17f, 21f, 12f, 21f)
            curveTo(7f, 21f, 3f, 17f, 3f, 12f)
            curveTo(3f, 7f, 7f, 3f, 12f, 3f)
            moveTo(8.5f, 12.2f)
            lineTo(11f, 14.7f)
            lineTo(15.8f, 9.6f)
        }
    }

    val RadioUnchecked: ImageVector by lazy {
        icon("RadioUnchecked") {
            moveTo(12f, 3.5f)
            curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f)
            curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f)
            curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
            curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f)
        }
    }

    val Warning: ImageVector by lazy {
        icon("Warning") {
            moveTo(12f, 4f)
            lineTo(20.5f, 19f)
            lineTo(3.5f, 19f)
            close()
            moveTo(12f, 10f)
            lineTo(12f, 14f)
            moveTo(12f, 16.7f)
            lineTo(12f, 16.8f)
        }
    }

    val Info: ImageVector by lazy {
        icon("Info") {
            moveTo(12f, 3f)
            curveTo(17f, 3f, 21f, 7f, 21f, 12f)
            curveTo(21f, 17f, 17f, 21f, 12f, 21f)
            curveTo(7f, 21f, 3f, 17f, 3f, 12f)
            curveTo(3f, 7f, 7f, 3f, 12f, 3f)
            moveTo(12f, 11f)
            lineTo(12f, 16f)
            moveTo(12f, 8f)
            lineTo(12f, 8.1f)
        }
    }

    // ---- 媒体、屏幕与快捷控制 ----
    val SwapHoriz: ImageVector by lazy {
        icon("SwapHoriz") {
            moveTo(4f, 9f)
            lineTo(20f, 9f)
            moveTo(16f, 5f)
            lineTo(20f, 9f)
            lineTo(16f, 13f)
            moveTo(20f, 15f)
            lineTo(4f, 15f)
            moveTo(8f, 11f)
            lineTo(4f, 15f)
            lineTo(8f, 19f)
        }
    }

    val Moon: ImageVector by lazy {
        icon("Moon") {
            moveTo(18.5f, 14.5f)
            curveTo(17.1f, 15.1f, 15.5f, 15.3f, 13.8f, 14.9f)
            curveTo(10.5f, 14.2f, 8.4f, 10.9f, 9.1f, 7.6f)
            curveTo(9.4f, 6.2f, 10.2f, 5f, 11.2f, 4.1f)
            curveTo(7.2f, 4.4f, 4f, 7.8f, 4f, 11.9f)
            curveTo(4f, 16.3f, 7.6f, 19.9f, 12f, 19.9f)
            curveTo(15f, 19.9f, 17.5f, 18.3f, 18.9f, 15.9f)
            lineTo(18.5f, 14.5f)
        }
    }

    val AudioWave: ImageVector by lazy {
        icon("AudioWave") {
            moveTo(4f, 10f)
            lineTo(4f, 14f)
            moveTo(8f, 7f)
            lineTo(8f, 17f)
            moveTo(12f, 4.5f)
            lineTo(12f, 19.5f)
            moveTo(16f, 7f)
            lineTo(16f, 17f)
            moveTo(20f, 10f)
            lineTo(20f, 14f)
        }
    }

    val VolumeOff: ImageVector by lazy {
        icon("VolumeOff") {
            moveTo(4f, 10f)
            lineTo(8f, 10f)
            lineTo(12.5f, 6.5f)
            lineTo(12.5f, 17.5f)
            lineTo(8f, 14f)
            lineTo(4f, 14f)
            close()
            moveTo(16f, 9.5f)
            lineTo(20.5f, 14f)
            moveTo(20.5f, 9.5f)
            lineTo(16f, 14f)
        }
    }

    val Upload: ImageVector by lazy {
        icon("Upload") {
            moveTo(12f, 15f)
            lineTo(12f, 4.5f)
            moveTo(7.5f, 9f)
            lineTo(12f, 4.5f)
            lineTo(16.5f, 9f)
            moveTo(4.5f, 16.5f)
            lineTo(4.5f, 19.5f)
            lineTo(19.5f, 19.5f)
            lineTo(19.5f, 16.5f)
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            moveTo(12f, 4.5f)
            lineTo(12f, 15f)
            moveTo(7.5f, 10.5f)
            lineTo(12f, 15f)
            lineTo(16.5f, 10.5f)
            moveTo(4.5f, 16.5f)
            lineTo(4.5f, 19.5f)
            lineTo(19.5f, 19.5f)
            lineTo(19.5f, 16.5f)
        }
    }

    val LayersClear: ImageVector by lazy {
        icon("LayersClear") {
            moveTo(12f, 4f)
            lineTo(20f, 8.5f)
            lineTo(12f, 13f)
            lineTo(4f, 8.5f)
            close()
            moveTo(4f, 13.5f)
            lineTo(12f, 18f)
            lineTo(20f, 13.5f)
            moveTo(4f, 4f)
            lineTo(20f, 20f)
        }
    }

    // ---- 车库与网络 ----
    val Bluetooth: ImageVector by lazy {
        icon("Bluetooth") {
            moveTo(7f, 7.5f)
            lineTo(17f, 16.5f)
            lineTo(12f, 20.5f)
            lineTo(12f, 3.5f)
            lineTo(17f, 7.5f)
            lineTo(7f, 16.5f)
        }
    }

    val Sparkle: ImageVector by lazy {
        icon("Sparkle") {
            moveTo(12f, 3.5f)
            lineTo(14.2f, 9.8f)
            lineTo(20.5f, 12f)
            lineTo(14.2f, 14.2f)
            lineTo(12f, 20.5f)
            lineTo(9.8f, 14.2f)
            lineTo(3.5f, 12f)
            lineTo(9.8f, 9.8f)
            close()
        }
    }

    val Wifi: ImageVector by lazy {
        icon("Wifi") {
            moveTo(3.5f, 9.5f)
            curveTo(8.3f, 5.2f, 15.7f, 5.2f, 20.5f, 9.5f)
            moveTo(6.8f, 12.8f)
            curveTo(9.8f, 10.2f, 14.2f, 10.2f, 17.2f, 12.8f)
            moveTo(10f, 16f)
            curveTo(11.1f, 15.1f, 12.9f, 15.1f, 14f, 16f)
            moveTo(12f, 19f)
            lineTo(12f, 19.1f)
        }
    }

    val Globe: ImageVector by lazy {
        icon("Globe") {
            moveTo(12f, 3f)
            curveTo(17f, 3f, 21f, 7f, 21f, 12f)
            curveTo(21f, 17f, 17f, 21f, 12f, 21f)
            curveTo(7f, 21f, 3f, 17f, 3f, 12f)
            curveTo(3f, 7f, 7f, 3f, 12f, 3f)
            moveTo(3.5f, 12f)
            lineTo(20.5f, 12f)
            moveTo(12f, 3f)
            curveTo(14.5f, 5.8f, 15.5f, 8.8f, 15.5f, 12f)
            curveTo(15.5f, 15.2f, 14.5f, 18.2f, 12f, 21f)
            curveTo(9.5f, 18.2f, 8.5f, 15.2f, 8.5f, 12f)
            curveTo(8.5f, 8.8f, 9.5f, 5.8f, 12f, 3f)
        }
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            moveTo(12f, 3.5f)
            lineTo(19f, 6.5f)
            lineTo(19f, 12f)
            curveTo(19f, 16.5f, 15.8f, 19.5f, 12f, 21f)
            curveTo(8.2f, 19.5f, 5f, 16.5f, 5f, 12f)
            lineTo(5f, 6.5f)
            close()
        }
    }

    val Fingerprint: ImageVector by lazy {
        icon("Fingerprint") {
            moveTo(7f, 11f)
            curveTo(7f, 8.2f, 9.2f, 6f, 12f, 6f)
            curveTo(14.8f, 6f, 17f, 8.2f, 17f, 11f)
            lineTo(17f, 15.5f)
            moveTo(10f, 11f)
            curveTo(10f, 9.9f, 10.9f, 9f, 12f, 9f)
            curveTo(13.1f, 9f, 14f, 9.9f, 14f, 11f)
            lineTo(14f, 17f)
            moveTo(12f, 12f)
            lineTo(12f, 19.5f)
            moveTo(7f, 14.5f)
            lineTo(7f, 17.5f)
        }
    }

    // ---- 诊断与工具 ----
    val Bug: ImageVector by lazy {
        icon("Bug") {
            moveTo(8f, 9f)
            lineTo(16f, 9f)
            lineTo(16f, 15.5f)
            curveTo(16f, 17.7f, 14.2f, 19.5f, 12f, 19.5f)
            curveTo(9.8f, 19.5f, 8f, 17.7f, 8f, 15.5f)
            close()
            moveTo(9.5f, 9f)
            curveTo(9.5f, 7.2f, 10.6f, 6f, 12f, 6f)
            curveTo(13.4f, 6f, 14.5f, 7.2f, 14.5f, 9f)
            moveTo(4.5f, 12f)
            lineTo(8f, 12f)
            moveTo(16f, 12f)
            lineTo(19.5f, 12f)
            moveTo(5.5f, 16.5f)
            lineTo(8.3f, 15f)
            moveTo(18.5f, 16.5f)
            lineTo(15.7f, 15f)
            moveTo(5.5f, 7.5f)
            lineTo(8.3f, 9f)
            moveTo(18.5f, 7.5f)
            lineTo(15.7f, 9f)
        }
    }

    val Sensors: ImageVector by lazy {
        icon("Sensors") {
            moveTo(12f, 12f)
            lineTo(12f, 12.1f)
            moveTo(8.5f, 8.5f)
            curveTo(6.6f, 10.4f, 6.6f, 13.6f, 8.5f, 15.5f)
            moveTo(15.5f, 8.5f)
            curveTo(17.4f, 10.4f, 17.4f, 13.6f, 15.5f, 15.5f)
            moveTo(5.5f, 5.5f)
            curveTo(2.2f, 8.8f, 2.2f, 15.2f, 5.5f, 18.5f)
            moveTo(18.5f, 5.5f)
            curveTo(21.8f, 8.8f, 21.8f, 15.2f, 18.5f, 18.5f)
        }
    }

    val Bell: ImageVector by lazy {
        icon("Bell") {
            moveTo(6f, 16f)
            lineTo(18f, 16f)
            lineTo(17f, 14f)
            lineTo(17f, 10f)
            curveTo(17f, 7.2f, 14.8f, 5f, 12f, 5f)
            curveTo(9.2f, 5f, 7f, 7.2f, 7f, 10f)
            lineTo(7f, 14f)
            close()
            moveTo(10f, 19f)
            curveTo(10.5f, 20f, 13.5f, 20f, 14f, 19f)
        }
    }

    val Keyboard: ImageVector by lazy {
        icon("Keyboard") {
            moveTo(3.5f, 7f)
            lineTo(20.5f, 7f)
            lineTo(20.5f, 17f)
            lineTo(3.5f, 17f)
            close()
            moveTo(7f, 10.5f)
            lineTo(7.5f, 10.5f)
            moveTo(10.5f, 10.5f)
            lineTo(11f, 10.5f)
            moveTo(14f, 10.5f)
            lineTo(14.5f, 10.5f)
            moveTo(17f, 10.5f)
            lineTo(17.5f, 10.5f)
            moveTo(8f, 14f)
            lineTo(16f, 14f)
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            moveTo(10.5f, 4.5f)
            curveTo(13.8f, 4.5f, 16.5f, 7.2f, 16.5f, 10.5f)
            curveTo(16.5f, 13.8f, 13.8f, 16.5f, 10.5f, 16.5f)
            curveTo(7.2f, 16.5f, 4.5f, 13.8f, 4.5f, 10.5f)
            curveTo(4.5f, 7.2f, 7.2f, 4.5f, 10.5f, 4.5f)
            moveTo(15f, 15f)
            lineTo(19.5f, 19.5f)
        }
    }

    val Copy: ImageVector by lazy {
        icon("Copy") {
            moveTo(9f, 9f)
            lineTo(19f, 9f)
            lineTo(19f, 19f)
            lineTo(9f, 19f)
            close()
            moveTo(15f, 9f)
            lineTo(15f, 5f)
            lineTo(5f, 5f)
            lineTo(5f, 15f)
            lineTo(9f, 15f)
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            moveTo(4.5f, 7f)
            lineTo(19.5f, 7f)
            moveTo(9.5f, 4.5f)
            lineTo(14.5f, 4.5f)
            moveTo(6.5f, 7f)
            lineTo(7.5f, 19.5f)
            lineTo(16.5f, 19.5f)
            lineTo(17.5f, 7f)
            moveTo(10f, 11f)
            lineTo(10f, 16f)
            moveTo(14f, 11f)
            lineTo(14f, 16f)
        }
    }

    val ScrollBottom: ImageVector by lazy {
        icon("ScrollBottom") {
            moveTo(12f, 4.5f)
            lineTo(12f, 15.5f)
            moveTo(7.5f, 11f)
            lineTo(12f, 15.5f)
            lineTo(16.5f, 11f)
            moveTo(5.5f, 19f)
            lineTo(18.5f, 19f)
        }
    }

    val Terminal: ImageVector by lazy {
        icon("Terminal") {
            moveTo(4f, 5.5f)
            lineTo(20f, 5.5f)
            lineTo(20f, 18.5f)
            lineTo(4f, 18.5f)
            close()
            moveTo(7.5f, 9.5f)
            lineTo(10.5f, 12f)
            lineTo(7.5f, 14.5f)
            moveTo(12.5f, 14.5f)
            lineTo(16.5f, 14.5f)
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            moveTo(19f, 12f)
            curveTo(19f, 15.9f, 15.9f, 19f, 12f, 19f)
            curveTo(8.1f, 19f, 5f, 15.9f, 5f, 12f)
            curveTo(5f, 8.1f, 8.1f, 5f, 12f, 5f)
            curveTo(14.3f, 5f, 16.4f, 6.1f, 17.6f, 7.8f)
            moveTo(18f, 4.5f)
            lineTo(18f, 8.2f)
            lineTo(14.3f, 8.2f)
        }
    }

    val Reset: ImageVector by lazy {
        icon("Reset") {
            moveTo(5f, 12f)
            curveTo(5f, 15.9f, 8.1f, 19f, 12f, 19f)
            curveTo(15.9f, 19f, 19f, 15.9f, 19f, 12f)
            curveTo(19f, 8.1f, 15.9f, 5f, 12f, 5f)
            curveTo(9.7f, 5f, 7.6f, 6.1f, 6.4f, 7.8f)
            moveTo(6f, 4.5f)
            lineTo(6f, 8.2f)
            lineTo(9.7f, 8.2f)
        }
    }

    // ---- 设置、更新与文件 ----
    val DisplaySettings: ImageVector by lazy {
        icon("DisplaySettings") {
            moveTo(3.5f, 5.5f)
            lineTo(20.5f, 5.5f)
            lineTo(20.5f, 16f)
            lineTo(3.5f, 16f)
            close()
            moveTo(9f, 19.5f)
            lineTo(15f, 19.5f)
            moveTo(12f, 16f)
            lineTo(12f, 19.5f)
        }
    }

    val PhoneStayOn: ImageVector by lazy {
        icon("PhoneStayOn") {
            moveTo(7f, 3.5f)
            lineTo(17f, 3.5f)
            lineTo(17f, 20.5f)
            lineTo(7f, 20.5f)
            close()
            moveTo(11f, 17.5f)
            lineTo(13f, 17.5f)
        }
    }

    val Music: ImageVector by lazy {
        icon("Music") {
            moveTo(9.5f, 17f)
            lineTo(9.5f, 6.5f)
            lineTo(18.5f, 5f)
            lineTo(18.5f, 15f)
            moveTo(7.5f, 15.5f)
            curveTo(8.6f, 15.5f, 9.5f, 16.4f, 9.5f, 17.5f)
            curveTo(9.5f, 18.6f, 8.6f, 19.5f, 7.5f, 19.5f)
            curveTo(6.4f, 19.5f, 5.5f, 18.6f, 5.5f, 17.5f)
            curveTo(5.5f, 16.4f, 6.4f, 15.5f, 7.5f, 15.5f)
            moveTo(16.5f, 13.5f)
            curveTo(17.6f, 13.5f, 18.5f, 14.4f, 18.5f, 15.5f)
            curveTo(18.5f, 16.6f, 17.6f, 17.5f, 16.5f, 17.5f)
            curveTo(15.4f, 17.5f, 14.5f, 16.6f, 14.5f, 15.5f)
            curveTo(14.5f, 14.4f, 15.4f, 13.5f, 16.5f, 13.5f)
        }
    }

    val SystemUpdate: ImageVector by lazy {
        icon("SystemUpdate") {
            moveTo(7f, 3.5f)
            lineTo(17f, 3.5f)
            lineTo(17f, 20.5f)
            lineTo(7f, 20.5f)
            close()
            moveTo(12f, 8.5f)
            lineTo(12f, 14.5f)
            moveTo(9.5f, 12f)
            lineTo(12f, 14.5f)
            lineTo(14.5f, 12f)
        }
    }

    val Gavel: ImageVector by lazy {
        icon("Gavel") {
            moveTo(6f, 4.5f)
            lineTo(18f, 4.5f)
            lineTo(18f, 19.5f)
            lineTo(6f, 19.5f)
            close()
            moveTo(9f, 9f)
            lineTo(15f, 9f)
            moveTo(9f, 12.5f)
            lineTo(15f, 12.5f)
            moveTo(9f, 16f)
            lineTo(13f, 16f)
        }
    }

    val Cloud: ImageVector by lazy {
        icon("Cloud") {
            moveTo(7f, 18f)
            lineTo(17.5f, 18f)
            curveTo(19.4f, 18f, 21f, 16.4f, 21f, 14.5f)
            curveTo(21f, 12.8f, 19.7f, 11.4f, 18f, 11.1f)
            curveTo(17.5f, 8.2f, 15f, 6f, 12f, 6f)
            curveTo(9.4f, 6f, 7.2f, 7.6f, 6.4f, 10f)
            curveTo(4.5f, 10.3f, 3f, 12f, 3f, 14f)
            curveTo(3f, 16.2f, 4.8f, 18f, 7f, 18f)
            close()
        }
    }

    val Usb: ImageVector by lazy {
        icon("Usb") {
            moveTo(12f, 4f)
            lineTo(12f, 19.5f)
            moveTo(9.5f, 6.5f)
            lineTo(12f, 4f)
            lineTo(14.5f, 6.5f)
            moveTo(12f, 15.5f)
            lineTo(7.5f, 12.5f)
            lineTo(7.5f, 10f)
            moveTo(12f, 13.5f)
            lineTo(16.5f, 11f)
            lineTo(16.5f, 9f)
        }
    }

    val OpenInBrowser: ImageVector by lazy {
        icon("OpenInBrowser") {
            moveTo(14f, 5f)
            lineTo(19f, 5f)
            lineTo(19f, 10f)
            moveTo(10.5f, 13.5f)
            lineTo(19f, 5f)
            moveTo(18f, 14f)
            lineTo(18f, 19f)
            lineTo(5f, 19f)
            lineTo(5f, 6f)
            lineTo(10f, 6f)
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            moveTo(3.5f, 6.5f)
            lineTo(9.5f, 6.5f)
            lineTo(11.5f, 9f)
            lineTo(20.5f, 9f)
            lineTo(20.5f, 18.5f)
            lineTo(3.5f, 18.5f)
            close()
        }
    }

    val Code: ImageVector by lazy {
        icon("Code") {
            moveTo(8.5f, 8f)
            lineTo(4.5f, 12f)
            lineTo(8.5f, 16f)
            moveTo(15.5f, 8f)
            lineTo(19.5f, 12f)
            lineTo(15.5f, 16f)
            moveTo(13.5f, 6f)
            lineTo(10.5f, 18f)
        }
    }
}
