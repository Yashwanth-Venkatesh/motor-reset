package com.test.motorReset

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.test.motorReset.data.AppUpdateInfo
import com.test.motorReset.ui.NameInputDialog
import com.test.motorReset.ui.StatusCard
import com.test.motorReset.ui.UpdateDialog
import com.test.motorReset.ui.theme.LocalDarkTheme
import com.test.motorReset.ui.theme.MotorResetAppTheme
import java.io.File
import java.text.SimpleDateFormat
import kotlinx.coroutines.delay
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val requestInstallPermission =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            pendingApkFile?.let { installApk(it) }
        }

    private var pendingApkFile: File? = null
    private var downloadReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val isDarkTheme by viewModel.isDarkTheme.collectAsState()
            MotorResetAppTheme(darkTheme = isDarkTheme) {
                MotorResetApp(
                    viewModel = viewModel,
                    onToggleTheme = viewModel::toggleTheme,
                    onStartUpdate = { downloadAndInstall(it) }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        downloadReceiver?.let { unregisterReceiver(it) }
    }

    private fun downloadAndInstall(updateInfo: AppUpdateInfo) {
        val fileName = "motor-reset-update.apk"
        val outputFile = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (outputFile.exists()) outputFile.delete()

        val request = DownloadManager.Request(Uri.parse(updateInfo.downloadUrl))
            .setTitle("Motor Reset Update")
            .setDescription("Downloading v${updateInfo.latestVersionName}…")
            .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)

        val downloadManager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = downloadManager.enqueue(request)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id == downloadId) {
                    unregisterReceiver(this)
                    downloadReceiver = null
                    installApk(outputFile)
                }
            }
        }
        downloadReceiver = receiver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(
                receiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
        }
    }

    private fun installApk(file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingApkFile = file
            requestInstallPermission.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:$packageName")
                }
            )
            return
        }
        pendingApkFile = null
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
        )
    }
}

// ─── Main composable ────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotorResetApp(
    viewModel: MainViewModel,
    onToggleTheme: () -> Unit,
    onStartUpdate: (AppUpdateInfo) -> Unit
) {
    val userName           by viewModel.userName.collectAsState()
    val resetData          by viewModel.resetData.collectAsState()
    val isLoading          by viewModel.isLoading.collectAsState()
    val isResetting        by viewModel.isResetting.collectAsState()
    val isConnected        by viewModel.isConnected.collectAsState()
    val updateInfo         by viewModel.updateInfo.collectAsState()
    val showChangeNameDlg  by viewModel.showChangeNameDialog.collectAsState()
    val pendingReset       by viewModel.pendingResetName.collectAsState()
    val undoSecondsLeft    by viewModel.undoSecondsLeft.collectAsState()
    val isDarkTheme        = LocalDarkTheme.current
    val haptic             = LocalHapticFeedback.current

    updateInfo?.let { info ->
        UpdateDialog(
            updateInfo = info,
            onUpdate   = { viewModel.dismissUpdate(); onStartUpdate(info) },
            onDismiss  = { viewModel.dismissUpdate() }
        )
    }

    // First-time name setup — not dismissable
    if (userName == "") {
        NameInputDialog(
            onNameSubmitted = { viewModel.saveUserName(it) }
        )
    }

    // Change-name dialog — dismissable, pre-filled
    if (showChangeNameDlg) {
        NameInputDialog(
            initialName     = userName ?: "",
            isDismissable   = true,
            onNameSubmitted = { viewModel.saveUserName(it) },
            onDismiss       = { viewModel.cancelNameChange() }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Motor Reset",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Filled.WbSunny
                                          else Icons.Filled.Brightness2,
                            contentDescription = if (isDarkTheme) "Switch to light mode"
                                                  else "Switch to dark mode"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor       = MaterialTheme.colorScheme.primary,
                    titleContentColor    = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { paddingValues ->

        // Crossfade from shimmer skeleton → real content (no jarring swap)
        Crossfade(
            targetState = isLoading || userName == null,
            animationSpec = tween(durationMillis = 400),
            label = "contentState"
        ) { showSkeleton ->
            if (showSkeleton) {
                LoadingSkeleton(paddingValues)
            } else {
                MainContent(
                    paddingValues   = paddingValues,
                    userName        = userName ?: "",
                    resetData       = resetData,
                    isResetting     = isResetting,
                    isConnected     = isConnected,
                    pendingReset    = pendingReset,
                    undoSecondsLeft = undoSecondsLeft,
                    onMarkAsReset   = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.markAsReset(userName ?: return@MainContent)
                    },
                    onUndo          = { viewModel.undoReset() },
                    onEditName      = { viewModel.requestNameChange() }
                )
            }
        }
    }
}

// ─── Shimmer skeleton ───────────────────────────────────────────────────────

@Composable
private fun LoadingSkeleton(paddingValues: PaddingValues) {
    val shimmerAlpha by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = 0.12f,
        targetValue  = 0.38f,
        animationSpec = infiniteRepeatable(
            animation  = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmerAlpha"
    )
    val color = MaterialTheme.colorScheme.onBackground

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(208.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(color.copy(alpha = shimmerAlpha))
        )
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier
                .width(200.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(50.dp))
                .background(color.copy(alpha = shimmerAlpha * 0.8f))
        )
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(color.copy(alpha = shimmerAlpha * 0.7f))
        )
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .width(120.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(50.dp))
                .background(color.copy(alpha = shimmerAlpha * 0.6f))
        )
    }
}

// ─── Main content ───────────────────────────────────────────────────────────

@Composable
private fun MainContent(
    paddingValues: PaddingValues,
    userName: String,
    resetData: com.test.motorReset.data.ResetData?,
    isResetting: Boolean,
    isConnected: Boolean,
    pendingReset: String?,
    undoSecondsLeft: Int,
    onMarkAsReset: () -> Unit,
    onUndo: () -> Unit,
    onEditName: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
    ) {
        // Offline banner — slides in/out just below the AppBar
        AnimatedVisibility(
            visible = !isConnected,
            enter   = expandVertically() + fadeIn(tween(300)),
            exit    = shrinkVertically() + fadeOut(tween(300))
        ) {
            OfflineBanner()
        }

        // ── Upper section: status card + date chip (~62% of height) ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.6f)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            StatusCard(resetData = resetData)

            Spacer(Modifier.height(18.dp))

            val todayLabel = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = todayLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // ── Lower section: action + user chip (~38% of height) ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val actionKey = when {
                resetData != null    -> "done"
                pendingReset != null -> "pending"
                else                 -> "idle"
            }
            AnimatedContent(
                targetState = actionKey,
                transitionSpec = {
                    (fadeIn(tween(380)) + scaleIn(tween(380), initialScale = 0.92f)) togetherWith
                    (fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.92f))
                },
                label = "actionState"
            ) { key ->
                when (key) {
                    "done"    -> DoneBanner()
                    "pending" -> UndoWidget(
                        name        = pendingReset ?: "",
                        secondsLeft = undoSecondsLeft,
                        onUndo      = onUndo
                    )
                    else      -> ResetButton(isResetting = isResetting, onClick = onMarkAsReset)
                }
            }

            if (userName.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                UserChip(name = userName, onEdit = onEditName)
            }
        }
    }
}

// ─── Reset button with inline loading indicator ──────────────────────────────

@Composable
private fun ResetButton(isResetting: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness    = Spring.StiffnessHigh
        ),
        label = "buttonScale"
    )

    Button(
        onClick = onClick,
        enabled = !isResetting,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .scale(scale),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor         = MaterialTheme.colorScheme.primary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
        )
    ) {
        AnimatedContent(
            targetState = isResetting,
            transitionSpec = {
                fadeIn(tween(200)) togetherWith fadeOut(tween(150))
            },
            label = "buttonContent"
        ) { loading ->
            if (loading) {
                CircularProgressIndicator(
                    modifier  = Modifier.size(22.dp),
                    color     = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Autorenew,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Mark as Reset",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ─── Undo widget (5-second countdown before commit) ─────────────────────────

@Composable
private fun UndoWidget(name: String, secondsLeft: Int, onUndo: () -> Unit) {
    var progress by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        val totalMs = 5_000L
        val startMs = System.currentTimeMillis()
        while (progress > 0f) {
            val elapsed = System.currentTimeMillis() - startMs
            progress = ((totalMs - elapsed) / totalMs.toFloat()).coerceIn(0f, 1f)
            delay(16)
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Submitting reset by $name…",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
            )
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = onUndo,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            ) {
                Text(
                    text = "Undo  ($secondsLeft)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

// ─── "All done" banner ───────────────────────────────────────────────────────

@Composable
private fun DoneBanner() {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "All done for today!",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

// ─── Offline banner ──────────────────────────────────────────────────────────

@Composable
private fun OfflineBanner() {
    Surface(color = MaterialTheme.colorScheme.errorContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Offline — showing cached data",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

// ─── User identity chip ──────────────────────────────────────────────────────

@Composable
private fun UserChip(name: String, onEdit: () -> Unit) {
    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(50.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "Change name",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}
