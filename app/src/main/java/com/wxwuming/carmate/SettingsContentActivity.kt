package com.wxwuming.carmate

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.wxwuming.carmate.settings.SettingsToastHost
import com.wxwuming.carmate.ui.compose.screens.CarDisplaySettingsScreen
import com.wxwuming.carmate.ui.compose.theme.CarMateTheme

/**
 * 车机显示与声音设置页：纯 Jetpack Compose 承载分层设置界面，
 * 随应用外观主题自动切换云白/雾夜轻盈配色。
 */
class SettingsContentActivity :
    AppCompatActivity(),
    SettingsToastHost {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CarMateTheme {
                CarDisplaySettingsScreen(onBack = { finish() })
            }
        }
    }

    override fun showToast(text: String) {
        android.widget.Toast
            .makeText(this, text, android.widget.Toast.LENGTH_SHORT)
            .show()
    }
}
