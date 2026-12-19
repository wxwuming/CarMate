package com.wxwuming.carmate.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import com.wxwuming.carmate.R
import com.wxwuming.carmate.diagnostics.btsnoop.BtSnoopFileAnalysis
import com.wxwuming.carmate.diagnostics.btsnoop.BtSnoopImporter
import com.wxwuming.carmate.diagnostics.btsnoop.BtSnoopReport
import com.wxwuming.carmate.ui.compose.components.AiryCard
import com.wxwuming.carmate.ui.compose.components.AiryIconBadge
import com.wxwuming.carmate.ui.compose.components.AiryTone
import com.wxwuming.carmate.ui.compose.theme.CarMateColors
import com.wxwuming.carmate.ui.compose.theme.CarMateTheme
import com.wxwuming.carmate.util.Bg
import com.wxwuming.carmate.util.DebugFileLog

/**
 * 蓝牙抓包分析页：引导用户打开 HCI 日志、提交错误报告，再把错误报告分享或选择给本页，
 * 在本机解析出脱敏结论（[BtSnoopReport]）并写进诊断日志（Compose 轻盈界面）。
 */
class BtSnoopActivity : AppCompatActivity() {
    private var statusText by mutableStateOf("")
    private var resultText by mutableStateOf("")
    private var busyState by mutableStateOf(false)
    private var busy = false

    @Volatile
    private var cancelled = false

    private val picker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) analyze(listOf(uri))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        statusText = getString(R.string.btsnoop_idle)
        setContent {
            CarMateTheme {
                BtSnoopScreen(
                    statusText = statusText,
                    resultText = resultText,
                    busy = busyState,
                    onBack = { finish() },
                    onOpenDeveloper = ::openDeveloperOptions,
                    onPickReport = {
                        if (busy) {
                            toast(getString(R.string.btsnoop_busy))
                        } else {
                            runCatching {
                                picker.launch(arrayOf("application/zip", "application/vnd.android.bugreport", "application/octet-stream"))
                            }
                        }
                    },
                    onCopyResult = {
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.btsnoop_clip_label), resultText))
                        toast(getString(R.string.btsnoop_copied))
                    },
                )
            }
        }
        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    override fun onDestroy() {
        cancelled = true
        super.onDestroy()
    }

    private fun handleShare(intent: Intent?) {
        val uris =
            when (intent?.action) {
                Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
                Intent.ACTION_SEND_MULTIPLE ->
                    IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                else -> emptyList()
            }
        if (uris.isNotEmpty()) analyze(uris)
    }

    private fun openDeveloperOptions() {
        val enabled = Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0
        if (!enabled) {
            statusText = getString(R.string.btsnoop_developer_disabled)
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            statusText = getString(R.string.btsnoop_developer_disabled)
        }
    }

    private fun analyze(uris: List<Uri>) {
        if (busy) {
            toast(getString(R.string.btsnoop_busy))
            return
        }
        busy = true
        busyState = true
        statusText = getString(R.string.btsnoop_running)
        resultText = ""
        val resolver = contentResolver
        val appContext = applicationContext
        Bg.run("btsnoop") {
            val files = ArrayList<BtSnoopFileAnalysis>()
            var noCapture = false
            var failure: String? = null
            for (uri in uris) {
                if (cancelled) break
                try {
                    val outcome = resolver.openInputStream(uri)?.use { BtSnoopImporter.analyze(it) { cancelled } }
                    when (outcome) {
                        is BtSnoopImporter.Outcome.Analyzed -> files += outcome.files
                        BtSnoopImporter.Outcome.NoCapture -> noCapture = true
                        else -> Unit
                    }
                } catch (error: Exception) {
                    failure = error.javaClass.simpleName
                }
            }
            val lines = files.flatMap { BtSnoopReport.format(it) }
            val message =
                when {
                    files.isNotEmpty() -> appContext.getString(R.string.btsnoop_done, files.size)
                    noCapture -> appContext.getString(R.string.btsnoop_no_capture)
                    failure != null -> appContext.getString(R.string.btsnoop_failed, failure)
                    else -> appContext.getString(R.string.btsnoop_unsupported)
                }
            if (!cancelled) {
                DebugFileLog.append(appContext, "BTSNOOP: 导入分析 文件=${uris.size} 抓包=${files.size}" + if (noCapture) " 无抓包=是" else "")
                lines.forEach { DebugFileLog.append(appContext, "BTSNOOP: $it") }
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                busy = false
                busyState = false
                statusText = message
                resultText = lines.joinToString("\n")
            }
        }
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BtSnoopScreen(
    statusText: String,
    resultText: String,
    busy: Boolean,
    onBack: () -> Unit,
    onOpenDeveloper: () -> Unit,
    onPickReport: () -> Unit,
    onCopyResult: () -> Unit,
) {
    val palette = CarMateColors.current
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.btsnoop_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.text,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.text,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bg),
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AiryCard(padding = PaddingValues(18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AiryIconBadge(icon = Icons.Rounded.BluetoothSearching, tone = AiryTone.ACCENT)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.btsnoop_guide_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                if (busy) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        color = palette.accent,
                        trackColor = palette.field,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.btsnoop_steps),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenDeveloper,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, palette.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.text),
                    ) {
                        Icon(Icons.Rounded.DeveloperMode, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btsnoop_open_developer), style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = onPickReport,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccent),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btsnoop_pick), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (resultText.isNotBlank()) {
                AiryCard(padding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.btsnoop_result_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                        OutlinedButton(
                            onClick = onCopyResult,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, palette.border),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accentText),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.btsnoop_copy), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.field)
                                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                    ) {
                        Text(
                            text = resultText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = palette.text,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
