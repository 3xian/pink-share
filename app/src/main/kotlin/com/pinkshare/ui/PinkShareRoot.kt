package com.pinkshare.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pinkshare.data.ShareController
import com.pinkshare.ui.components.AnimatedBackground
import com.pinkshare.ui.components.LaunchSplash
import com.pinkshare.ui.components.pressScale
import com.pinkshare.ui.components.softShadow
import com.pinkshare.ui.screens.SettingsSheet
import com.pinkshare.ui.screens.ShareScreen
import kotlinx.coroutines.delay

@Composable
fun PinkShareRoot(controller: ShareController) {
    val state by controller.state.collectAsStateWithLifecycle()
    val files by controller.files.collectAsStateWithLifecycle()
    val settings by controller.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHost = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }
    var qrUrl by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    var contentReady by rememberSaveable { mutableStateOf(false) }
    var splashDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(contentReady) {
        if (!contentReady) return@LaunchedEffect
        delay(250)
        splashDone = true
    }
    val reveal by animateFloatAsState(
        targetValue = if (splashDone) 1f else 0f,
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "splashReveal"
    )
    val view = LocalView.current
    LaunchedEffect(splashDone) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = splashDone
            isAppearanceLightNavigationBars = splashDone
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        controller.addUris(uris)
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        controller.messages.collect { snackbarHost.showSnackbar(it) }
    }

    val copy: (String) -> Unit = { url ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("PinkShare", url))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            snackbarHost.currentSnackbarData?.dismiss()
        }
    }
    val share: (String) -> Unit = { url ->
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        runCatching { context.startActivity(Intent.createChooser(send, "分享局域网地址")) }
    }
    val toggle: (Boolean) -> Unit = { checked ->
        if (checked) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            controller.start()
        } else {
            controller.stop()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 启动页先画出来，界面等入场结束后再组合：首帧只画启动页，冷启动时也能立刻看到标志
        if (contentReady) {
            AnimatedBackground(running = state.running, modifier = Modifier.fillMaxSize())
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHost) },
                floatingActionButton = {
                    AnimatedVisibility(
                        visible = files.isNotEmpty(),
                        enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 420f), initialScale = 0.4f) + fadeIn(tween(200)),
                        exit = fadeOut(tween(160))
                    ) {
                        val interaction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .pressScale(interaction)
                                .softShadow(RoundedCornerShape(50), blur = 20.dp, inset = 6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.inverseSurface)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { picker.launch(arrayOf("*/*")) }
                                )
                                .padding(start = 7.dp, end = 22.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.inverseOnSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.inverseSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "添加文件",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.inverseOnSurface
                            )
                        }
                    }
                }
            ) { padding ->
                ShareScreen(
                    state = state,
                    files = files,
                    listState = listState,
                    onToggle = toggle,
                    onCopy = copy,
                    onQr = { qrUrl = it },
                    onShare = share,
                    onRemove = controller::remove,
                    onClear = controller::clear,
                    onAdd = { picker.launch(arrayOf("*/*")) },
                    onOpenSettings = { showSettings = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                )
            }
        }
        if (reveal < 1f) {
            LaunchSplash(exit = reveal, onSettled = { contentReady = true })
        }
    }

    if (showSettings) {
        SettingsSheet(
            settings = settings,
            onPort = controller::setPort,
            onAllowUpload = controller::setAllowUpload,
            onDeviceName = controller::setDeviceName,
            onDismiss = { showSettings = false }
        )
    }
    qrUrl?.let { url ->
        QrDialog(url = url, onCopy = copy, onDismiss = { qrUrl = null })
    }
}
