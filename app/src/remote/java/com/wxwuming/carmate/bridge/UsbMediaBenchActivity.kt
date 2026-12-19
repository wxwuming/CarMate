/** remote 调试包的显式 ADB USB 媒体台架入口，保留调试构建与清单权限限制。 */
package com.wxwuming.carmate.bridge

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.wxwuming.carmate.BuildConfig
import com.wxwuming.carmate.MainActivity
import com.wxwuming.carmate.SessionController
import com.wxwuming.carmate.legal.DisclaimerPrefs
import com.wxwuming.carmate.usb.UsbMediaEndpoint

/** 只供 adb 显式调用的 USB 媒体台架，DUMP 权限阻止普通应用调用；不自动建立 root gadget。 */
class UsbMediaBenchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG || !DisclaimerPrefs.hasAcceptedCurrent(this)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        if (intent.getBooleanExtra("stop", false)) {
            SessionController.disconnect(this)
            finish()
            return
        }
        val endpoint =
            runCatching {
                UsbMediaEndpoint(
                    interfaceName = intent.getStringExtra("interface").orEmpty(),
                    address = intent.getStringExtra("host").orEmpty(),
                    port = intent.getIntExtra("port", 17000),
                    scopeId = intent.getIntExtra("scope", 0).takeIf { it != 0 },
                )
            }.getOrElse {
                Toast.makeText(this, "USB 台架参数无效：${it.message}", Toast.LENGTH_LONG).show()
                finish()
                return
            }
        // 仍在前台时启动 connectedDevice FGS，后续协议与媒体都在后台线程执行。
        runCatching {
            SessionController.startUsbMediaBench(
                this,
                endpoint,
                audioEnabled = intent.getBooleanExtra("audio", true),
            )
        }.onFailure {
            SessionController.appendLog("USB-BENCH: 启动失败：${it.message}")
            Toast.makeText(this, "USB 台架启动失败：${it.message}", Toast.LENGTH_LONG).show()
        }
        finish()
    }
}
