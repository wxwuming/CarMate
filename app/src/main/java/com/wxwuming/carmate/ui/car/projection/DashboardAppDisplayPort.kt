/** 将应用屏生命周期操作适配到 Shizuku Binder 与 Android Surface，不处理地图启动。 */
package com.wxwuming.carmate.ui.car.projection

import android.graphics.SurfaceTexture
import android.os.IBinder
import android.view.Surface
import com.wxwuming.carmate.shizuku.ICarInput

/**
 * 当前会话应用屏的 Android 资源端口。
 * @constructor 保存延后读取的输入服务和会话所有者。
 * @param controller 获取已连接的 Shizuku 服务；由投影显示锁保证其生命周期。
 * @param owner 当前会话的 Binder 所有权标记。
 * @param log 非身份诊断日志入口。
 */
internal class DashboardAppDisplayPort(
    /** 仅在应用显示屏已经需要创建时读取服务。 */
    private val controller: () -> ICarInput,
    /** 会话终结或进程死亡时销毁显示屏的所有者。 */
    private val owner: IBinder,
    /** 固定操作和尺寸诊断入口。 */
    private val log: (String) -> Unit,
) : DashboardDisplayPort<SurfaceTexture> {
    /** 当前绑定的 Surface 包装，临时解绑时释放但不释放虚拟屏。 */
    private var surface: Surface? = null

    /** 最近成功应用的配置，调整失败时用于恢复目标缓冲区。 */
    private var size: DashboardDisplaySize? = null

    /**
     * 创建会话专属应用屏，并要求最终移除时销毁其任务。
     * @param target 初始纹理。
     * @param size 初始像素尺寸和密度。
     * @return 有效显示屏 ID；失败时抛出错误并释放尚未绑定的 Surface。
     */
    override fun create(
        target: SurfaceTexture,
        size: DashboardDisplaySize,
    ): Int {
        target.setDefaultBufferSize(size.width, size.height)
        val next = Surface(target)
        try {
            val id = controller().createOwnedDisplay(DISPLAY_NAME, size.width, size.height, size.dpi, next, true, true, owner)
            check(id > 0) { "Could not create the dashboard application display" }
            surface = next
            this.size = size
            log("DASHBOARD: 应用屏就绪 ${size.width}x${size.height} @${size.dpi} dpi, display=$id")
            return id
        } catch (error: Exception) {
            next.release()
            throw error
        }
    }

    /**
     * 调整原屏幕并同步当前纹理缓冲区。
     * @param id 应用屏 ID。
     * @param target 当前纹理，已解绑时为空。
     * @param size 新的屏幕配置。
     * @return 是否成功；失败恢复原纹理缓冲区尺寸。
     */
    override fun resize(
        id: Int,
        target: SurfaceTexture?,
        size: DashboardDisplaySize,
    ): Boolean {
        val previous = this.size
        target?.setDefaultBufferSize(size.width, size.height)
        val resized =
            try {
                controller().resizeDisplay(id, size.width, size.height, size.dpi)
            } catch (error: Exception) {
                if (previous != null) target?.setDefaultBufferSize(previous.width, previous.height)
                throw error
            }
        if (resized) {
            this.size = size
        } else if (previous != null) {
            target?.setDefaultBufferSize(previous.width, previous.height)
        }
        return resized
    }

    /**
     * 重绑 Surface 或临时断开输出，成功后才释放旧包装。
     * @param id 应用屏 ID。
     * @param target 新纹理，临时解绑时为空。
     * @param size 当前生效的屏幕配置。
     * @return 是否成功；失败保留原 Surface。
     */
    override fun bind(
        id: Int,
        target: SurfaceTexture?,
        size: DashboardDisplaySize,
    ): Boolean {
        target?.setDefaultBufferSize(size.width, size.height)
        val next = target?.let(::Surface)
        try {
            if (!controller().setDisplaySurface(id, next)) {
                next?.release()
                return false
            }
        } catch (error: Exception) {
            next?.release()
            throw error
        }
        surface?.release()
        surface = next
        return true
    }

    /**
     * 最终销毁会话拥有的显示屏，释放 Surface 包装。
     * @param id 本会话应用屏 ID。
     * @return Shizuku 是否完成显示屏释放。
     */
    override fun release(id: Int): Boolean =
        try {
            controller().releaseDisplay(id)
        } finally {
            surface?.release()
            surface = null
        }

    /**
     * 释放视图已移交且不再被显示屏引用的纹理。
     * @param target 可以释放的纹理。
     * @return 无返回值。
     */
    override fun disposeTarget(target: SurfaceTexture) {
        try {
            target.setOnFrameAvailableListener(null)
        } finally {
            target.release()
        }
    }

    private companion object {
        /** 显示服务中的会话应用屏名称，不包含用户设备或地图信息。 */
        const val DISPLAY_NAME = "CarPlayDashboardApp"
    }
}
