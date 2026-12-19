/** 设置页的手动更新流程：查询本仓库、下载并校验更新，由用户确认系统安装（Compose 轻盈界面）。 */
package com.wxwuming.carmate.update

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.wxwuming.carmate.BuildConfig
import com.wxwuming.carmate.R
import com.wxwuming.carmate.SessionController
import com.wxwuming.carmate.carlife.CarLifeDiagnostics
import com.wxwuming.carmate.i18n.AppLanguage
import com.wxwuming.carmate.ui.WhatsNewDialog
import com.wxwuming.carmate.ui.compose.components.AiryCard
import com.wxwuming.carmate.ui.compose.components.AiryIconBadge
import com.wxwuming.carmate.ui.compose.components.AiryPill
import com.wxwuming.carmate.ui.compose.components.AirySwitchRow
import com.wxwuming.carmate.ui.compose.components.AiryTone
import com.wxwuming.carmate.ui.compose.theme.CarMateColors
import com.wxwuming.carmate.ui.compose.theme.CarMateTheme
import com.wxwuming.carmate.util.Bg
import com.wxwuming.carmate.util.DebugFileLog
import java.io.File

private const val BYTES_PER_KIB = 1024
private const val CACHED_APK_COUNT = 2
private const val PROGRESS_INTERVAL_MS = 250L

/** 由 Android 无参构造的更新页，退出页面即取消尚未完成的任务。 */
class UpdateActivity : AppCompatActivity() {
    private var statusText by mutableStateOf("")
    private var notesText by mutableStateOf("")
    private var includePreviews by mutableStateOf(true)
    private var busyState by mutableStateOf(false)
    private var cancelling by mutableStateOf(false)
    private var determinateProgress by mutableStateOf(false)
    private var downloadFraction by mutableFloatStateOf(0f)
    private var canDownload by mutableStateOf(false)
    private var canInstall by mutableStateOf(false)

    private var candidate: GitHubRelease? = null
    private var verified: DownloadedUpdate? = null
    private var activeJob: UpdateJob? = null
    private val busy: Boolean get() = activeJob != null
    private var pendingInstall = false

    private val unknownSources =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (pendingInstall) {
                pendingInstall = false
                if (packageManager.canRequestPackageInstalls()) {
                    requestInstall()
                } else {
                    statusText = getString(R.string.update_source_denied)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = getSharedPreferences("updates", MODE_PRIVATE)
        includePreviews = preferences.getBoolean("includePreviews", true)
        val currentInfo =
            getString(
                R.string.update_current,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
                BuildConfig.RELEASE_TAG.ifBlank { getString(R.string.update_unknown_tag) },
                UpdateSource.REPOSITORY,
            )

        setContent {
            CarMateTheme {
                UpdateScreen(
                    currentInfo = currentInfo,
                    statusText = statusText,
                    notesText = notesText,
                    includePreviews = includePreviews,
                    busy = busyState,
                    cancelling = cancelling,
                    determinate = determinateProgress,
                    progress = downloadFraction,
                    canDownload = canDownload,
                    canInstall = canInstall,
                    onBack = { finish() },
                    onTogglePreviews = { value ->
                        includePreviews = value
                        preferences.edit().putBoolean("includePreviews", value).apply()
                        requestCheck()
                    },
                    onCheck = ::requestCheck,
                    onDownload = ::requestDownload,
                    onInstall = ::requestInstall,
                    onCancel = {
                        activeJob?.cancel()
                        statusText = getString(R.string.update_cancelling)
                        cancelling = true
                    },
                    onOpenBrowser = {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(candidate?.pageUrl ?: UpdateSource.RELEASES_URL)))
                        }.onFailure {
                            statusText = getString(R.string.update_browser_failed, UpdateSource.RELEASES_URL)
                        }
                    },
                )
            }
        }
        refresh()
        requestCheck()
    }

    private fun connectionIdle(): Boolean {
        if (SessionController.isSessionRunning() || SessionController.sessionStarting.get() || CarLifeDiagnostics.isRunning()) {
            statusText = getString(R.string.update_connection_active)
            return false
        }
        return true
    }

    private fun requestCheck() {
        if (busy || !connectionIdle()) return
        candidate = null
        verified = null
        notesText = ""
        val previews = includePreviews
        statusText = getString(R.string.update_checking)
        task({ job ->
            UpdateSource.fetch(GitHubHttp, previews, job)
        }) { release ->
            candidate = release
            if (release == null) {
                statusText = getString(R.string.update_no_release)
            } else {
                val rel = relation(release)
                statusText =
                    when (rel) {
                        UpdateRelation.Newer ->
                            getString(if (release.preview) R.string.update_new_preview else R.string.update_new_stable, release.version.tag)
                        UpdateRelation.Same -> getString(R.string.update_latest, release.version.tag)
                        UpdateRelation.Older -> getString(R.string.update_older, release.version.tag)
                        UpdateRelation.UnknownSameBase -> getString(R.string.update_same_base, release.version.tag)
                    }
                val body =
                    ReleaseNotes.localize(release.notes, AppLanguage.current(this))?.let(WhatsNewDialog::render)?.toString()
                        ?: release.notes.ifBlank { getString(R.string.update_no_notes) }
                notesText =
                    buildString {
                        append(getString(R.string.update_release_notes, release.title, release.apk.size / BYTES_PER_KIB))
                        append(body)
                        if (BuildConfig.DEBUG) append(getString(R.string.update_debug_warning))
                        if (BuildConfig.FLAVOR != "standard") append(getString(R.string.update_remote_warning))
                    }
            }
        }
    }

    private fun relation(release: GitHubRelease): UpdateRelation {
        val base =
            ReleaseVersion.parse(BuildConfig.BASE_VERSION)
                ?: throw UpdateException("LOCAL_VERSION", "当前版本格式无法识别，请打开发行页")
        return compareRelease(release.version, base, BuildConfig.RELEASE_TAG)
    }

    private fun requestDownload() {
        val release = candidate ?: return
        if (!connectionIdle() || relation(release) != UpdateRelation.Newer) return
        statusText = getString(R.string.update_downloading, release.version.tag)
        verified = null
        task({ job ->
            val directory = File(cacheDir, "updates")
            directory.listFiles()?.filter { it.name.startsWith("update-") && it.extension == "part" }?.forEach { it.delete() }
            directory
                .listFiles()
                ?.filter { it.name.startsWith("carmate-update-") && it.extension == "apk" }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(CACHED_APK_COUNT)
                ?.forEach { it.delete() }
            var lastProgress = 0L
            val artifact =
                UpdateDownloader().download(release, directory, job) { received, total ->
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastProgress >= PROGRESS_INTERVAL_MS || received == total) {
                        lastProgress = now
                        ui {
                            determinateProgress = true
                            downloadFraction = if (total > 0) (received.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            statusText = getString(R.string.update_download_progress, received / BYTES_PER_KIB, total / BYTES_PER_KIB)
                        }
                    }
                }
            try {
                ApkUpdateVerifier.verify(applicationContext, artifact, release, job)
                check(artifact.file.setReadOnly()) { "Cannot protect verified update file" }
                artifact
            } catch (error: Exception) {
                artifact.file.delete()
                throw error
            }
        }) { artifact ->
            verified = artifact
            statusText = getString(R.string.update_verified)
            notesText += getString(R.string.update_hash, artifact.sha256)
        }
    }

    private fun requestInstall() {
        val artifact = verified ?: return
        val release = candidate ?: return
        if (!connectionIdle()) return
        statusText = getString(R.string.update_verifying)
        task({ job -> ApkUpdateVerifier.verify(applicationContext, artifact, release, job) }) {
            if (!connectionIdle()) return@task
            if (!packageManager.canRequestPackageInstalls()) {
                pendingInstall = true
                runCatching {
                    unknownSources.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                }.onFailure {
                    pendingInstall = false
                    statusText = getString(R.string.update_source_failed)
                }
            } else {
                runCatching {
                    val uri = FileProvider.getUriForFile(this, "$packageName.updates", artifact.file)
                    startActivity(
                        Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                    )
                    statusText = getString(R.string.update_installer_opened)
                }.onFailure { statusText = getString(R.string.update_installer_failed) }
            }
        }
    }

    private fun <T> task(
        work: (UpdateJob) -> T,
        success: (T) -> Unit,
    ) {
        if (busy) return
        val job = UpdateJobs.acquire()
        if (job == null) {
            statusText = getString(R.string.update_busy)
            return
        }
        activeJob = job
        cancelling = false
        determinateProgress = false
        downloadFraction = 0f
        refresh()
        Bg.run("github-update") {
            val result = runCatching { work(job).also { job.check() } }
            result.exceptionOrNull()?.let { error ->
                DebugFileLog.append(
                    applicationContext,
                    "UPDATE: failed type=${error.javaClass.simpleName} code=${(error as? UpdateException)?.code}",
                )
            }
            UpdateJobs.release(job)
            ui {
                activeJob = null
                cancelling = false
                val outcome = if (job.isCancelled) Result.failure<T>(UpdateException("CANCELLED", "更新操作已取消")) else result
                outcome.fold(success) { error ->
                    statusText =
                        if (error is UpdateException) {
                            getString(R.string.update_error, UpdateErrorText.message(this, error), error.code)
                        } else {
                            getString(R.string.update_failed)
                        }
                }
                refresh()
            }
        }
    }

    private fun refresh() {
        busyState = busy
        canDownload = !busy &&
            verified == null &&
            BuildConfig.FLAVOR == "standard" &&
            candidate?.let { relation(it) == UpdateRelation.Newer } == true
        canInstall = !busy && verified != null
    }

    private fun ui(block: () -> Unit) {
        runOnUiThread { if (!isFinishing && !isDestroyed) block() }
    }

    override fun onDestroy() {
        activeJob?.cancel()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateScreen(
    currentInfo: String,
    statusText: String,
    notesText: String,
    includePreviews: Boolean,
    busy: Boolean,
    cancelling: Boolean,
    determinate: Boolean,
    progress: Float,
    canDownload: Boolean,
    canInstall: Boolean,
    onBack: () -> Unit,
    onTogglePreviews: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onOpenBrowser: () -> Unit,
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
                        text = stringResource(R.string.update_title),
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
                    AiryIconBadge(icon = Icons.Rounded.SystemUpdate, tone = AiryTone.ACCENT)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusText.ifBlank { stringResource(R.string.update_checking) },
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = currentInfo,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                if (busy) {
                    Spacer(Modifier.height(14.dp))
                    if (determinate) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = palette.accent,
                            trackColor = palette.field,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = palette.accent,
                            trackColor = palette.field,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (canInstall) {
                        Button(
                            onClick = onInstall,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.ok, contentColor = palette.onAccent),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.update_install))
                        }
                    } else if (canDownload) {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccent),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.update_download))
                        }
                    } else {
                        Button(
                            onClick = onCheck,
                            enabled = !busy,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentFill, contentColor = palette.onAccent),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.update_check))
                        }
                    }

                    if (busy) {
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = !cancelling,
                            modifier = Modifier.height(46.dp),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, palette.error),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.errorText),
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_cancel))
                        }
                    } else if (canDownload || canInstall) {
                        OutlinedButton(
                            onClick = onCheck,
                            modifier = Modifier.height(46.dp),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, palette.border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.text),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            AiryCard(padding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                AirySwitchRow(
                    title = stringResource(R.string.update_channel_title),
                    subtitle = stringResource(R.string.update_channel_sub),
                    checked = includePreviews,
                    enabled = !busy,
                    onCheckedChange = onTogglePreviews,
                )
            }

            if (notesText.isNotBlank()) {
                AiryCard(padding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.update_notes_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                        AiryPill(text = "GitHub", tone = AiryTone.NEUTRAL)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = notesText,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenBrowser,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, palette.border),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accentText),
            ) {
                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.update_releases))
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
