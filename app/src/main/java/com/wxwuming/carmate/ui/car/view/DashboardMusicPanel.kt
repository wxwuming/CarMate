/** 自绘音乐面板：封面、曲目信息、进度与播放操作，不负责投影或应用切换。 */
package com.wxwuming.carmate.ui.car.view

import android.content.Context
import android.content.res.ColorStateList
import android.os.SystemClock
import android.text.format.DateUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.wxwuming.carmate.R
import com.wxwuming.carmate.media.MediaSessionsState
import com.wxwuming.carmate.ui.car.DashboardPalette

/**
 * 按可用空间构建并更新音乐面板。
 * @constructor 创建可复用的展开或紧凑音乐面板。
 * @param context 本显示屏的上下文。
 * @param widgets 页面共用的控件工厂。
 * @param paletteProvider 当前调色板提供器。
 * @param expanded 是否使用独立侧栏布局。
 * @param onTogglePlayback 点击播放或暂停时执行的页面操作。
 * @param onMediaKey 前后曲操作回调，参数为 Android 媒体键码。
 */
internal class DashboardMusicPanel(
    /** 本显示屏上下文。 */
    private val context: Context,
    /** 共用控件和主题绑定。 */
    private val widgets: DashboardWidgets,
    /** 当前日夜主题。 */
    private val paletteProvider: () -> DashboardPalette,
    expanded: Boolean,
    /** 播放/暂停回调。 */
    private val onTogglePlayback: () -> Unit,
    /** 前后曲媒体键回调。 */
    private val onMediaKey: (Int) -> Unit,
) {
    /** 当前生效的调色板。 */
    private val palette: DashboardPalette get() = paletteProvider()

    /** 主播放按钮。 */
    private lateinit var musicPlay: ImageButton

    /** 曲目标题。 */
    private lateinit var title: TextView

    /** 演唱者或权限提示。 */
    private lateinit var artist: TextView

    /** 当前专辑封面。 */
    private lateinit var artwork: ImageView

    /** 当前播放进度。 */
    private lateinit var musicProgress: ProgressBar

    /** 已播放时间。 */
    private lateinit var elapsedTime: TextView

    /** 曲目总时长。 */
    private lateinit var totalTime: TextView

    /** 面板根视图，供页面装配。 */
    val root: View = build(expanded)

    /**
     * 创建封面、曲目信息和媒体操作区域。
     * @param expanded 是否采用展开的音乐布局。
     * @return 已装配的音乐面板根视图。
     */
    private fun build(expanded: Boolean): View {
        val panel = widgets.column()
        artwork =
            ImageView(context)
                .apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    clipToOutline = true
                }.themed(widgets) {
                    background = widgets.rounded(palette.control, 8, bordered = true)
                }
        val metadata = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        title = widgets.label("", 19, bold = true)
        artist = widgets.label("", 14, muted = true).apply { if (expanded) maxLines = 1 }
        metadata.addView(title)
        metadata.addView(artist)
        if (expanded) {
            // The footer is measured first, so extra metadata lines reduce the cover area.
            val details = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val coverArea = FrameLayout(context)
            coverArea.addView(
                artwork,
                FrameLayout.LayoutParams(
                    widgets.dp(DashboardMetrics.INITIAL_ARTWORK_SIZE),
                    widgets.dp(DashboardMetrics.INITIAL_ARTWORK_SIZE),
                    Gravity.CENTER,
                ),
            )
            coverArea.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                val size = minOf(view.width, view.height)
                val params = artwork.layoutParams
                if (params.width != size) {
                    params.width = size
                    params.height = size
                    artwork.layoutParams = params
                }
            }
            details.addView(coverArea, LinearLayout.LayoutParams(-1, 0, 1f))
            details.addView(metadata, LinearLayout.LayoutParams(-1, -2).apply { topMargin = widgets.dp(DashboardMetrics.GAP_MEDIUM) })
            panel.addView(details, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            val media = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            media.addView(
                artwork,
                LinearLayout.LayoutParams(
                    widgets.dp(DashboardMetrics.COMPACT_ARTWORK_SIZE),
                    widgets.dp(DashboardMetrics.COMPACT_ARTWORK_SIZE),
                ),
            )
            media.addView(metadata, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = widgets.dp(DashboardMetrics.GAP_MEDIUM) })
            panel.addView(media, LinearLayout.LayoutParams(-1, -2))
        }
        musicProgress =
            ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
                .apply {
                    max = 1_000
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }.themed(widgets) {
                    progressTintList = ColorStateList.valueOf(palette.accent)
                    progressBackgroundTintList = ColorStateList.valueOf(palette.track)
                }
        panel.addView(
            musicProgress,
            LinearLayout
                .LayoutParams(
                    -1,
                    widgets.dp(DashboardMetrics.GAP_SMALL),
                ).apply { topMargin = widgets.dp(DashboardMetrics.GAP_MEDIUM) },
        )
        elapsedTime = widgets.label("", 12, muted = true)
        totalTime = widgets.label("", 12, muted = true).apply { gravity = Gravity.END }
        val times = LinearLayout(context)
        times.addView(elapsedTime, LinearLayout.LayoutParams(0, -2, 1f))
        times.addView(totalTime, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(times, LinearLayout.LayoutParams(-1, -2).apply { topMargin = widgets.dp(DashboardMetrics.GAP_TIGHT) })
        val actions = LinearLayout(context)
        musicPlay = widgets.iconButton(R.string.car_play, R.drawable.ic_play, prominent = true, pressed = onTogglePlayback)
        listOf(
            widgets.iconButton(R.string.car_previous, R.drawable.ic_dashboard_previous) { onMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
            musicPlay,
            widgets.iconButton(R.string.car_next, R.drawable.ic_dashboard_next) { onMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) },
        ).forEach { icon ->
            actions.addView(
                icon,
                LinearLayout
                    .LayoutParams(
                        0,
                        widgets.dp(DashboardMetrics.MEDIA_CONTROL_HEIGHT),
                        1f,
                    ).apply {
                        setMargins(
                            widgets.dp(DashboardMetrics.GAP_TIGHT),
                            widgets.dp(DashboardMetrics.GAP_TIGHT),
                            widgets.dp(DashboardMetrics.GAP_TIGHT),
                            widgets.dp(DashboardMetrics.GAP_TIGHT),
                        )
                    },
            )
        }
        panel.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = widgets.dp(DashboardMetrics.MEDIA_ACTION_GAP) })
        return panel
    }

    /**
     * 同步最新系统或媒体状态到本面板。
     * 无入参。
     * @return 无返回值。
     */
    fun render() {
        val state = MediaSessionsState.nowPlaying
        val playing = state?.playing == true
        val action = context.getString(if (playing) R.string.car_pause else R.string.car_play)
        val icon = if (playing) R.drawable.ic_dashboard_pause else R.drawable.ic_play
        musicPlay.setImageResource(icon)
        musicPlay.contentDescription = action
        musicPlay.tooltipText = action
        title.text = state?.title ?: context.getString(R.string.car_music_idle)
        artist.text =
            state?.artist ?: if (MediaSessionsState.accessGranted) "" else context.getString(R.string.car_media_access)
        val cover = state?.art
        if (cover != null) {
            artwork.scaleType = ImageView.ScaleType.CENTER_CROP
            artwork.imageTintList = null
            artwork.setImageBitmap(cover)
        } else {
            artwork.scaleType = ImageView.ScaleType.CENTER
            artwork.imageTintList = ColorStateList.valueOf(palette.muted)
            artwork.setImageResource(R.drawable.ic_music)
        }
        renderProgress()
    }

    /**
     * 按当前系统时间刷新真实播放进度。
     * 无入参。
     * @return 无返回值。
     */
    fun renderProgress() {
        val state = MediaSessionsState.nowPlaying
        val duration = state?.durationMs?.takeIf { it > 0 }
        val position = state?.takeIf { it.positionMs >= 0 && duration != null }?.displayPositionAt(SystemClock.elapsedRealtime())
        musicProgress.progress =
            if (duration != null && position != null) (position.toDouble() * musicProgress.max / duration).toInt() else 0
        val unavailable = context.getString(R.string.car_status_unknown)
        elapsedTime.text = position?.let { DateUtils.formatElapsedTime(it / 1_000L) } ?: unavailable
        totalTime.text = duration?.let { DateUtils.formatElapsedTime(it / 1_000L) } ?: unavailable
    }
}
