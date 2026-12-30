package com.tsubasa.android.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tsubasa.android.BuildConfig
import com.tsubasa.android.CrashLog
import com.tsubasa.android.LinkInbox
import com.tsubasa.android.R
import com.tsubasa.android.data.AppSettings
import com.tsubasa.android.data.ProfileStore
import com.tsubasa.android.data.SplitTunnelConfig
import com.tsubasa.android.data.SplitTunnelMode
import com.tsubasa.android.data.SplitTunnelStore
import com.tsubasa.android.data.ThemeMode
import com.tsubasa.android.data.TunnelProfile
import com.tsubasa.android.update.AppUpdateInfo
import com.tsubasa.android.update.OfficialCoreRelease
import com.tsubasa.android.update.UpdateChecker
import com.tsubasa.android.vpn.EnginePathStat
import com.tsubasa.android.vpn.EngineStats
import com.tsubasa.android.vpn.TsubasaVpnService
import com.tsubasa.android.vpn.VpnState
import com.tsubasa.android.vpn.VpnStatus
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 黑白极简主题：以纸白、墨黑、细分隔线建立层级；深色模式整体反转。
private data class AppPalette(
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentAlt: Color,
    val accentCyan: Color,
    val positive: Color,
    val danger: Color,
    val ringOff: Color,
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val dialog: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val softSurface: Color,
    val softBorder: Color,
    val softAccent: Color,
    val settingsBg: Color,
    val linkText: Color,
    val logBg: Color,
    val logText: Color,
    val heroText: Color,
    val logoBox: Color,
    val primaryContainer: Color,
    val surfaceVariant: Color,
    val panel: Color,
    val panelInk: Color,
    val panelMuted: Color,
)

private val DarkPalette = AppPalette(
    ink = Color(0xFFF4F4F2),
    inkSecondary = Color(0xFFB0B0AC),
    inkMuted = Color(0xFF9C9C98),
    accent = Color(0xFFF4F4F2),
    accentAlt = Color(0xFFF4F4F2),
    accentCyan = Color(0xFFF4F4F2),
    positive = Color(0xFF1D9D57),
    danger = Color(0xFFD43A2F),
    ringOff = Color(0xFF3A3A38),
    top = Color(0xFF0A0A0A),
    mid = Color(0xFF0A0A0A),
    bottom = Color(0xFF0A0A0A),
    dialog = Color(0xFF141414),
    cardSurface = Color(0xFF141414),
    cardBorder = Color(0xFF262624),
    softSurface = Color(0xFF1E1E1C),
    softBorder = Color(0xFF262624),
    softAccent = Color(0xFFF4F4F2),
    settingsBg = Color(0xFF0A0A0A),
    linkText = Color(0xFFF4F4F2),
    logBg = Color(0xFF141414),
    logText = Color(0xFFCFCFCA),
    heroText = Color(0xFFF4F4F2),
    logoBox = Color(0xFF1E1E1C),
    primaryContainer = Color(0xFFF4F4F2),
    surfaceVariant = Color(0xFF1E1E1C),
    panel = Color(0xFFF4F4F2),
    panelInk = Color(0xFF111110),
    panelMuted = Color(0xFF6D6D69),
)

private val LightPalette = AppPalette(
    ink = Color(0xFF111110),
    inkSecondary = Color(0xFF4B4B48),
    inkMuted = Color(0xFF767672),
    accent = Color(0xFF111110),
    accentAlt = Color(0xFF111110),
    accentCyan = Color(0xFF111110),
    positive = Color(0xFF1D9D57),
    danger = Color(0xFFD43A2F),
    ringOff = Color(0xFFC9C9C5),
    top = Color(0xFFFBFBFA),
    mid = Color(0xFFFBFBFA),
    bottom = Color(0xFFFBFBFA),
    dialog = Color(0xFFFFFFFF),
    cardSurface = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE7E7E4),
    softSurface = Color(0xFFF0F0EE),
    softBorder = Color(0xFFE7E7E4),
    softAccent = Color(0xFF111110),
    settingsBg = Color(0xFFFBFBFA),
    linkText = Color(0xFF111110),
    logBg = Color(0xFFF3F3F1),
    logText = Color(0xFF333330),
    heroText = Color(0xFF111110),
    logoBox = Color(0xFFF0F0EE),
    primaryContainer = Color(0xFF111110),
    surfaceVariant = Color(0xFFF0F0EE),
    panel = Color(0xFF111110),
    panelInk = Color(0xFFFFFFFF),
    panelMuted = Color(0xFFA8A8A4),
)

private val LocalAppPalette = staticCompositionLocalOf { DarkPalette }

private val Ink: Color
    @Composable get() = LocalAppPalette.current.ink
private val InkSecondary: Color
    @Composable get() = LocalAppPalette.current.inkSecondary
private val InkMuted: Color
    @Composable get() = LocalAppPalette.current.inkMuted
private val Accent: Color
    @Composable get() = LocalAppPalette.current.accent
private val AccentAlt: Color
    @Composable get() = LocalAppPalette.current.accentAlt
private val AccentCyan: Color
    @Composable get() = LocalAppPalette.current.accentCyan
private val Positive: Color
    @Composable get() = LocalAppPalette.current.positive
private val Danger: Color
    @Composable get() = LocalAppPalette.current.danger
private val RingOff: Color
    @Composable get() = LocalAppPalette.current.ringOff
private val DarkTop: Color
    @Composable get() = LocalAppPalette.current.top
private val DarkBottom: Color
    @Composable get() = LocalAppPalette.current.bottom
private val DarkDialog: Color
    @Composable get() = LocalAppPalette.current.dialog
private val CardSurface: Color
    @Composable get() = LocalAppPalette.current.cardSurface
private val CardBorder: Color
    @Composable get() = LocalAppPalette.current.cardBorder
private val SoftSurface: Color
    @Composable get() = LocalAppPalette.current.softSurface
private val SoftBorder: Color
    @Composable get() = LocalAppPalette.current.softBorder
private val SoftAccent: Color
    @Composable get() = LocalAppPalette.current.softAccent
private val SettingsBg: Color
    @Composable get() = LocalAppPalette.current.settingsBg
private val LinkText: Color
    @Composable get() = LocalAppPalette.current.linkText
private val LogBg: Color
    @Composable get() = LocalAppPalette.current.logBg
private val LogText: Color
    @Composable get() = LocalAppPalette.current.logText
private val HeroText: Color
    @Composable get() = LocalAppPalette.current.heroText
private val LogoBox: Color
    @Composable get() = LocalAppPalette.current.logoBox
private val PanelBg: Color
    @Composable get() = LocalAppPalette.current.panel
private val PanelInk: Color
    @Composable get() = LocalAppPalette.current.panelInk
private val PanelMuted: Color
    @Composable get() = LocalAppPalette.current.panelMuted
private val PanelShape = RoundedCornerShape(24.dp)

@Composable
fun TsubasaTheme(content: @Composable () -> Unit) {
    val mode by AppSettings.themeMode.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val palette = if (dark) DarkPalette else LightPalette
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalAppPalette provides palette) {
        MaterialTheme(
            colorScheme = if (dark) {
                darkColorScheme(
                    primary = palette.accent,
                    onPrimary = if (dark) Color(0xFF111110) else Color.White,
                    primaryContainer = palette.panel,
                    onPrimaryContainer = palette.panelInk,
                    background = palette.bottom,
                    onBackground = palette.ink,
                    surface = palette.dialog,
                    onSurface = palette.ink,
                    surfaceVariant = palette.surfaceVariant,
                    onSurfaceVariant = palette.inkMuted,
                    outline = palette.cardBorder,
                    error = palette.danger,
                )
            } else {
                lightColorScheme(
                    primary = palette.accent,
                    onPrimary = Color.White,
                    primaryContainer = palette.panel,
                    onPrimaryContainer = palette.panelInk,
                    background = palette.bottom,
                    onBackground = palette.ink,
                    surface = palette.dialog,
                    onSurface = palette.ink,
                    surfaceVariant = palette.surfaceVariant,
                    onSurfaceVariant = palette.inkMuted,
                    outline = palette.cardBorder,
                    error = palette.danger,
                )
            },
            content = content,
        )
    }
}

@Composable
private fun UnifiedCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardSurface)
            .border(1.dp, CardBorder, shape),
    ) {
        content()
    }
}

@Composable
fun AppScreen() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val profiles by ProfileStore.profiles.collectAsStateWithLifecycle()
    val selectedId by ProfileStore.selectedId.collectAsStateWithLifecycle()
    val vpnState by VpnStatus.state.collectAsStateWithLifecycle()
    val logs by VpnStatus.logs.collectAsStateWithLifecycle()
    val stats by VpnStatus.stats.collectAsStateWithLifecycle()
    val splitConfig by SplitTunnelStore.config.collectAsStateWithLifecycle()
    val selected = profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showImport by remember { mutableStateOf(false) }
    var importSeed by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<TunnelProfile?>(null) }
    var editTarget by remember { mutableStateOf<TunnelProfile?>(null) }
    var showSplitTunnel by remember { mutableStateOf(false) }
    var pendingConnectId by remember { mutableStateOf<String?>(null) }
    var crashText by remember { mutableStateOf(CrashLog.last?.let(::crashSummary)) }
    val statsConnected = vpnState is VpnState.Connected
    val connectionDuration = rememberConnectionDuration(statsConnected)

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingConnectId
        pendingConnectId = null
        if (id != null && result.resultCode == Activity.RESULT_OK) {
            VpnStatus.setConnecting(id)
            TsubasaVpnService.connect(context, id)
        } else if (id != null) {
            scope.launch { snackbar.showSnackbar(resources.getString(R.string.vpn_permission_reason)) }
        }
    }

    fun connect(profile: TunnelProfile) {
        val prepare = runCatching { VpnService.prepare(context) }.getOrNull()
        if (prepare != null) {
            pendingConnectId = profile.id
            vpnLauncher.launch(prepare)
        } else {
            VpnStatus.setConnecting(profile.id)
            TsubasaVpnService.connect(context, profile.id)
        }
    }

    fun toggleConnection() {
        when (vpnState) {
            is VpnState.Connected, is VpnState.Connecting ->
                TsubasaVpnService.disconnect(context)
            else -> selected?.let { connect(it) }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val incoming by LinkInbox.link.collectAsStateWithLifecycle()
    LaunchedEffect(incoming) {
        val link = incoming
        if (!link.isNullOrBlank()) {
            importSeed = link
            showImport = true
            LinkInbox.consume()
        }
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    var settingsOverlay by remember { mutableStateOf<SettingsPage?>(null) }
    BackHandler(enabled = tab != 0) { tab = 0 }

    fun requestQuickTile(enable: Boolean) {
        if (!enable) return
        // The tile service is declared in the manifest; Android has no public
        // API to add it programmatically, so guide the user to the panel.
        runCatching {
            context.startActivity(
                Intent("android.settings.QUICK_SETTINGS")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(DarkBottom)) {
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> MinimalRunPage(
                        profile = selected,
                        state = vpnState,
                        stats = stats,
                        duration = connectionDuration,
                        onPower = { toggleConnection() },
                        onImport = {
                            importSeed = ""
                            showImport = true
                        },
                    )
                    1 -> MinimalNodesPage(
                        profile = selected,
                        profiles = profiles,
                        state = vpnState,
                        stats = stats,
                        duration = connectionDuration,
                        splitConfig = splitConfig,
                        crashText = crashText,
                        onPower = { toggleConnection() },
                        onImport = {
                            importSeed = ""
                            showImport = true
                        },
                        onSelect = { profile ->
                            ProfileStore.select(profile.id)
                            val activeId = when (val state = vpnState) {
                                is VpnState.Connected -> state.profileId
                                is VpnState.Connecting -> state.profileId
                                else -> null
                            }
                            if (activeId != null && activeId != profile.id) {
                                TsubasaVpnService.switchTo(context, profile.id)
                            }
                        },
                        onRename = { renameTarget = it },
                        onEdit = { editTarget = it },
                        onDelete = { profile ->
                            val activeId = when (val state = vpnState) {
                                is VpnState.Connected -> state.profileId
                                is VpnState.Connecting -> state.profileId
                                else -> null
                            }
                            if (activeId == profile.id) {
                                scope.launch {
                                    snackbar.showSnackbar(resources.getString(R.string.delete_active_blocked))
                                }
                            } else {
                                ProfileStore.delete(profile.id)
                                scope.launch {
                                    snackbar.showSnackbar(resources.getString(R.string.deleted, profile.name))
                                }
                            }
                        },
                        onSplit = { showSplitTunnel = true },
                        onClearCrash = {
                            crashText = null
                            CrashLog.clear(context)
                        },
                    )
                    else -> MinimalSettingsPage(
                        profile = selected,
                        onOpenPage = { settingsOverlay = it },
                        onOpenBattery = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        onRequestTile = { enable -> requestQuickTile(enable) },
                    )
                }
            }
            MinimalTabBar(selected = tab, onSelect = { tab = it })
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 12.dp, end = 12.dp, bottom = 82.dp),
        )
    }

    if (showImport) {
        ImportDialog(
            initialText = importSeed,
            onDismiss = { showImport = false },
            onImport = { raw ->
                if (raw.isBlank()) {
                    return@ImportDialog resources.getString(R.string.empty_link)
                }
                try {
                    val parsed = TunnelProfile.parseLink(raw)
                    val saved = ProfileStore.upsert(parsed)
                    scope.launch {
                        snackbar.showSnackbar(resources.getString(R.string.imported, saved.name))
                    }
                    null
                } catch (t: Throwable) {
                    resources.getString(R.string.import_failed, t.message ?: "格式错误")
                }
            }
        )
    }

    settingsOverlay?.let { page ->
        SettingsPanel(
            profile = selected,
            initialPage = page,
            onDismiss = { settingsOverlay = null },
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            profile = target,
            onDismiss = { renameTarget = null },
            onRename = { newName ->
                val clean = newName.trim()
                if (clean.isEmpty()) {
                    return@RenameDialog resources.getString(R.string.profile_name_empty)
                }
                if (clean.length > 80) {
                    return@RenameDialog resources.getString(R.string.profile_name_too_long)
                }
                if (!ProfileStore.rename(target.id, clean)) {
                    return@RenameDialog resources.getString(R.string.rename_failed)
                }
                if (clean != target.name) {
                    scope.launch {
                        snackbar.showSnackbar(resources.getString(R.string.renamed, clean))
                    }
                }
                null
            }
        )
    }

    editTarget?.let { target ->
        ProfileEditDialog(
            profile = target,
            onDismiss = { editTarget = null },
            onSave = { updated ->
                if (!ProfileStore.update(updated)) {
                    return@ProfileEditDialog "保存失败"
                }
                val activeId = when (val state = vpnState) {
                    is VpnState.Connected -> state.profileId
                    is VpnState.Connecting -> state.profileId
                    else -> null
                }
                scope.launch {
                    snackbar.showSnackbar(
                        if (activeId == target.id) "参数已保存，重连后生效" else "线路参数已保存"
                    )
                }
                null
            },
        )
    }

    if (showSplitTunnel) {
        SplitTunnelDialog(
            initial = splitConfig,
            onDismiss = { showSplitTunnel = false },
            onApply = { mode, packages ->
                SplitTunnelStore.update(mode, packages)
                val active = vpnState is VpnState.Connected || vpnState is VpnState.Connecting
                scope.launch {
                    snackbar.showSnackbar(
                        resources.getString(
                            if (active) R.string.split_saved_reconnect else R.string.split_saved
                        )
                    )
                }
            }
        )
    }
}

@Composable
private fun Modifier.backdrop(): Modifier {
    val palette = LocalAppPalette.current
    return drawBehind {
    drawRect(
        Brush.linearGradient(
            colors = listOf(palette.top, palette.mid, palette.bottom),
            start = Offset(0f, 0f),
            end = Offset(size.width, size.height),
        )
    )
    // Subtle cyan/violet atmosphere, kept well below the card contrast.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x1F00E5FF), Color.Transparent),
            center = Offset(size.width * 0.92f, 0f),
            radius = size.width * 0.9f,
        ),
        radius = size.width * 0.9f,
        center = Offset(size.width * 0.92f, 0f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x147C3AED), Color.Transparent),
            center = Offset(size.width * 0.08f, size.height * 0.78f),
            radius = size.width * 0.9f,
        ),
        radius = size.width * 0.9f,
        center = Offset(size.width * 0.08f, size.height * 0.78f),
    )
    }
}

@Composable
private fun MinimalRunPage(
    profile: TunnelProfile?,
    state: VpnState,
    stats: EngineStats?,
    duration: String,
    onPower: () -> Unit,
    onImport: () -> Unit,
) {
    val connected = state is VpnState.Connected
    val active = connected || state is VpnState.Connecting
    val downHistory = remember { mutableStateListOf<Float>() }
    val upHistory = remember { mutableStateListOf<Float>() }

    LaunchedEffect(stats) {
        if (stats == null) return@LaunchedEffect
        downHistory.add(((stats.downRateBps ?: 0L).coerceAtLeast(0L)).toFloat())
        upHistory.add(((stats.upRateBps ?: 0L).coerceAtLeast(0L)).toFloat())
        while (downHistory.size > 48) downHistory.removeAt(0)
        while (upHistory.size > 48) upHistory.removeAt(0)
    }
    LaunchedEffect(connected) {
        if (!connected) {
            downHistory.clear()
            upHistory.clear()
        }
    }

    val appLoss = applicationLossPercent(stats)
    val fecPct = fecRecoveredPercent(stats)
    val score = linkScore(stats, appLoss)
    val grade = score?.let(::scoreGrade) ?: "—"
    val latency = if (connected) stats?.latencyMs else null
    val minRtt = if (connected) stats?.minRttMs else null
    val jitter = if (connected) stats?.jitterMs else null
    val numeric = TextStyle(fontFeatureSettings = "tnum")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            MinimalWordmark(upper = true)
            Spacer(Modifier.weight(1f))
            MinimalPowerButton(active = active, onClick = {
                if (profile == null) onImport() else onPower()
            })
        }

        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MinimalStatusDot(state)
            Spacer(Modifier.width(8.dp))
            Text(vpnStatusText(state), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (profile != null) {
                Spacer(Modifier.width(7.dp))
                Text("/", color = InkMuted, fontSize = 14.sp)
                Spacer(Modifier.width(7.dp))
                Text(
                    text = profile.name,
                    color = InkMuted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = latency?.toString() ?: "—",
                color = Ink,
                fontSize = 84.sp,
                lineHeight = 84.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-4).sp,
                style = numeric,
            )
            Text(
                text = "ms",
                color = InkMuted,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 11.dp),
            )
        }
        Row(
            modifier = Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("当前延迟 · 最低 ", color = InkMuted, fontSize = 13.sp)
            Text(
                text = minRtt?.let { "$it ms" } ?: "—",
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = numeric,
            )
            Text(" · 抖动 ", color = InkMuted, fontSize = 13.sp)
            Text(
                text = jitter?.let { "+$it ms" } ?: "—",
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = numeric,
            )
        }

        Spacer(Modifier.height(24.dp))
        Column(modifier = Modifier.alpha(if (connected) 1f else 0.36f)) {
            MinimalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Ink),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(grade, color = DarkBottom, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = score?.toString() ?: "—",
                            color = Ink,
                            fontSize = 30.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1).sp,
                            style = numeric,
                        )
                        Text(
                            text = "分",
                            color = InkMuted,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                    Text("链路健康", color = InkMuted, fontSize = 13.sp)
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatPercent(appLoss),
                        color = Ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        style = numeric,
                    )
                    Text("应用层丢包 · 目标 ≤ 0.1%", color = InkMuted, fontSize = 11.sp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                MinimalMetric(
                    label = "公网丢包",
                    value = formatPercent(stats?.lossPercent),
                    sub = "下行恢复前",
                    tint = if ((stats?.lossPercent ?: 0.0) > 1.0) Danger else Ink,
                    modifier = Modifier.weight(1.15f),
                )
                MinimalVerticalDivider()
                MinimalMetric(
                    label = "FEC 补回",
                    value = formatPercent(fecPct),
                    sub = "${stats?.recovered ?: 0} 包",
                    modifier = Modifier
                        .weight(0.85f)
                        .padding(start = 14.dp),
                )
                MinimalVerticalDivider()
                MinimalMetric(
                    label = "传输通道",
                    value = "UDP",
                    sub = "PMTU ${stats?.maxWire?.let { "$it B" } ?: "—"}",
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp),
                )
            }

            Spacer(Modifier.height(26.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text("实时速率", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("↓ ", color = InkMuted, fontSize = 13.sp)
                    Text(
                        formatRate(stats?.downRateBps ?: 0L),
                        color = Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = numeric,
                    )
                    Spacer(Modifier.width(14.dp))
                    Text("↑ ", color = InkMuted, fontSize = 13.sp)
                    Text(
                        formatRate(stats?.upRateBps ?: 0L),
                        color = Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = numeric,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            MinimalRateChart(downHistory, upHistory)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(16.dp).height(2.dp).background(Ink))
                Spacer(Modifier.width(6.dp))
                Text("下行", color = InkMuted, fontSize = 12.sp)
                Spacer(Modifier.width(18.dp))
                Box(Modifier.width(16.dp).height(2.dp).background(InkMuted.copy(alpha = 0.45f)))
                Spacer(Modifier.width(6.dp))
                Text("上行", color = InkMuted, fontSize = 12.sp)
            }

            Spacer(Modifier.height(22.dp))
            MinimalDivider()
            MinimalValueRow(
                title = "累计下行",
                subtitle = "交付 ${stats?.delivered ?: 0} 包",
                value = formatBytes(stats?.bytesDown ?: 0L),
            )
            MinimalValueRow(
                title = "累计上行",
                subtitle = "运行 $duration",
                value = formatBytes(stats?.bytesUp ?: 0L),
            )

            MinimalSectionHead("多路径轨道", "${stats?.activePaths ?: 0}/${stats?.totalPaths ?: 0} 条活跃")
            val paths = stats?.paths.orEmpty()
            if (paths.isEmpty()) {
                Text("连接后显示路径遥测", color = InkMuted, fontSize = 13.sp)
            } else {
                paths.forEach { path -> MinimalTrackRow(path) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MinimalNodesPage(
    profile: TunnelProfile?,
    profiles: List<TunnelProfile>,
    state: VpnState,
    stats: EngineStats?,
    duration: String,
    splitConfig: SplitTunnelConfig,
    crashText: String?,
    onPower: () -> Unit,
    onImport: () -> Unit,
    onSelect: (TunnelProfile) -> Unit,
    onRename: (TunnelProfile) -> Unit,
    onEdit: (TunnelProfile) -> Unit,
    onDelete: (TunnelProfile) -> Unit,
    onSplit: () -> Unit,
    onClearCrash: () -> Unit,
) {
    val connected = state is VpnState.Connected
    val splitSummary = when (splitConfig.mode) {
        SplitTunnelMode.ALL -> "全部应用"
        SplitTunnelMode.ONLY_SELECTED -> "仅 ${splitConfig.packages.size} 个应用"
        SplitTunnelMode.EXCLUDE_SELECTED -> "排除 ${splitConfig.packages.size} 个应用"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            MinimalWordmark(upper = false)
            Spacer(Modifier.weight(1f))
            MinimalImportPill(onImport)
        }
        if (crashText != null) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = crashText,
                    color = Danger,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "清除",
                    color = Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable(onClick = onClearCrash)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        MinimalConnectionPanel(
            profile = profile,
            state = state,
            stats = stats,
            duration = duration,
            onPower = onPower,
            onImport = onImport,
        )

        MinimalSectionHead("线路", "${profiles.size} 条")
        if (profiles.isEmpty()) {
            Text("还没有线路，点击右上角「导入」添加", color = InkMuted, fontSize = 13.sp)
        } else {
            MinimalDivider()
            profiles.forEach { item ->
                MinimalNodeRow(
                    profile = item,
                    selected = item.id == profile?.id,
                    onSelect = { onSelect(item) },
                    onRename = { onRename(item) },
                    onEdit = { onEdit(item) },
                    onDelete = { onDelete(item) },
                )
            }
        }

        Spacer(Modifier.height(26.dp))
        MinimalSplitRow(summary = splitSummary, onClick = onSplit)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MinimalSettingsPage(
    profile: TunnelProfile?,
    onOpenPage: (SettingsPage) -> Unit,
    onOpenBattery: () -> Unit,
    onRequestTile: (Boolean) -> Unit,
) {
    val themeMode by AppSettings.themeMode.collectAsStateWithLifecycle()
    val autoConnect by AppSettings.autoConnectOnBoot.collectAsStateWithLifecycle()
    val powerSaving by AppSettings.powerSaving.collectAsStateWithLifecycle()
    var tileRequested by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
    ) {
        Spacer(Modifier.height(22.dp))
        Text(
            text = "设置",
            color = Ink,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1).sp,
        )

        MinimalGroupLabel("连接")
        MinimalGroup {
            MinimalActionRow(
                title = "连接日志",
                subtitle = "查看 / 复制 / 清空",
                onClick = { onOpenPage(SettingsPage.LOGS) },
            )
            MinimalActionRow(
                title = "连接参数",
                subtitle = "传输 · MTU · DNS",
                onClick = { onOpenPage(SettingsPage.PARAMS) },
            )
            MinimalSwitchRow(
                title = "快捷设置磁贴",
                subtitle = "在快捷设置中一键开关",
                checked = tileRequested,
                onCheckedChange = {
                    tileRequested = it
                    onRequestTile(it)
                },
            )
            MinimalSwitchRow(
                title = "开机自动连接",
                subtitle = "设备重启后恢复连接",
                checked = autoConnect,
                onCheckedChange = AppSettings::setAutoConnectOnBoot,
            )
            MinimalSwitchRow(
                title = "省电模式",
                subtitle = "锁屏后降低遥测频率",
                checked = powerSaving,
                onCheckedChange = AppSettings::setPowerSaving,
            )
        }

        MinimalGroupLabel("通用")
        MinimalGroup {
            Column(modifier = Modifier.padding(horizontal = 2.dp, vertical = 14.dp)) {
                Text("外观", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text("深色 / 浅色 / 跟随系统", color = InkMuted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                MinimalSegmented(
                    selected = themeMode,
                    onSelected = AppSettings::setThemeMode,
                )
            }
            MinimalDivider()
            MinimalActionRow(
                title = "后台与电池优化",
                subtitle = "减少系统限制 VPN 后台运行",
                onClick = onOpenBattery,
            )
        }

        MinimalGroupLabel("关于")
        MinimalGroup {
            MinimalActionRow(
                title = "版本信息",
                subtitle = "App ${BuildConfig.VERSION_NAME} · 核心 ${BuildConfig.CORE_VERSION}",
                onClick = { onOpenPage(SettingsPage.VERSION) },
            )
            MinimalActionRow(
                title = "关于",
                subtitle = "配置仅保存在本机",
                onClick = { onOpenPage(SettingsPage.ABOUT) },
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun MinimalTabBar(selected: Int, onSelect: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().background(DarkBottom)) {
        MinimalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MinimalTabItem("运行", R.drawable.ic_power, selected == 0, Modifier.weight(1f)) { onSelect(0) }
            MinimalTabItem("节点", R.drawable.ic_shield, selected == 1, Modifier.weight(1f)) { onSelect(1) }
            MinimalTabItem("设置", R.drawable.ic_settings, selected == 2, Modifier.weight(1f)) { onSelect(2) }
        }
    }
}

@Composable
private fun MinimalTabItem(
    label: String,
    icon: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = if (selected) Ink else InkMuted,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = if (selected) Ink else InkMuted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
        Spacer(Modifier.height(2.dp))
        Box(
            Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(Ink)
                .alpha(if (selected) 1f else 0f)
        )
    }
}

@Composable
private fun MinimalWordmark(upper: Boolean) {
    Column {
        Text(
            text = if (upper) "TSUBASA" else "tsubasa",
            color = Ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = "UDP · FEC · VPN",
            color = InkMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.2.sp,
        )
    }
}

@Composable
private fun MinimalPowerButton(active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (active) Ink else Color.Transparent)
            .border(1.5.dp, if (active) Color.Transparent else CardBorder, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_power),
            contentDescription = if (active) "断开连接" else "连接",
            tint = if (active) DarkBottom else InkMuted,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun MinimalStatusDot(state: VpnState) {
    val color = when (state) {
        is VpnState.Connected -> Positive
        is VpnState.Connecting -> Accent
        is VpnState.Error -> Danger
        else -> InkMuted.copy(alpha = 0.55f)
    }
    Box(
        Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
    )
}

private fun vpnStatusText(state: VpnState): String = when (state) {
    is VpnState.Connected -> "已连接"
    is VpnState.Connecting -> "连接中"
    is VpnState.Error -> "连接失败"
    else -> "未连接"
}

@Composable
private fun MinimalConnectionPanel(
    profile: TunnelProfile?,
    state: VpnState,
    stats: EngineStats?,
    duration: String,
    onPower: () -> Unit,
    onImport: () -> Unit,
) {
    val connected = state is VpnState.Connected
    val numeric = TextStyle(fontFeatureSettings = "tnum")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelBg)
            .padding(start = 24.dp, end = 24.dp, top = 30.dp, bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when (state) {
                            is VpnState.Connected -> Positive
                            is VpnState.Connecting -> PanelInk
                            is VpnState.Error -> Danger
                            else -> PanelMuted
                        }
                    )
            )
            Spacer(Modifier.width(8.dp))
            Text(
                vpnStatusText(state),
                color = PanelInk,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
            )
            Spacer(Modifier.width(8.dp))
            Text("·", color = PanelMuted, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            Text(
                profile?.name ?: "未选择节点",
                color = PanelMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.padding(top = 14.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = if (connected) stats?.latencyMs?.toString() ?: "—" else "—",
                color = PanelInk,
                fontSize = 72.sp,
                lineHeight = 72.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-3.5).sp,
                style = numeric,
            )
            Text(
                text = "ms",
                color = PanelMuted,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 9.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(duration, color = PanelMuted, fontSize = 14.sp, style = numeric)
            Spacer(Modifier.weight(1f))
            Text(
                text = when {
                    profile == null -> "导入线路"
                    connected || state is VpnState.Connecting -> "点按断开"
                    else -> "点按连接"
                },
                color = PanelInk,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .border(1.dp, PanelMuted, RoundedCornerShape(99.dp))
                    .clickable(onClick = { if (profile == null) onImport() else onPower() })
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
        if (profile != null) {
            MinimalDivider(color = PanelMuted.copy(alpha = 0.5f))
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MinimalPanelTag(if (profile.fec) "FEC ${profile.fecGen}" else "FEC off")
                MinimalPanelTag("${profile.paths} 路")
                MinimalPanelTag("↓ ${formatRate(stats?.downRateBps ?: 0L)}")
            }
        }
    }
}

@Composable
private fun MinimalPanelTag(text: String) {
    Text(
        text = text,
        color = PanelInk,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .border(1.dp, PanelMuted, RoundedCornerShape(99.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun MinimalImportPill(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(Ink)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_add),
            contentDescription = null,
            tint = DarkBottom,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text("导入", color = DarkBottom, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MinimalNodeRow(
    profile: TunnelProfile,
    selected: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val foreground = if (selected) DarkBottom else Ink
    val secondary = if (selected) DarkBottom.copy(alpha = 0.62f) else InkMuted
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) Ink else Color.Transparent)
                .combinedClickable(
                    role = Role.RadioButton,
                    onClick = onSelect,
                    onLongClick = { menuExpanded = true },
                )
                .heightIn(min = 66.dp)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, if (selected) DarkBottom else InkMuted, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(DarkBottom))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    color = foreground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (selected) "当前线路" else "备用线路",
                    color = secondary,
                    fontSize = 13.sp,
                )
            }
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = DarkBottom,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text("—", color = InkMuted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!selected) MinimalDivider()
    }
    DropdownMenu(
        expanded = menuExpanded,
        onDismissRequest = { menuExpanded = false },
    ) {
        DropdownMenuItem(
            text = { Text("编辑参数", color = Ink) },
            onClick = {
                menuExpanded = false
                onEdit()
            },
        )
        DropdownMenuItem(
            text = { Text("重命名", color = Ink) },
            onClick = {
                menuExpanded = false
                onRename()
            },
        )
        DropdownMenuItem(
            text = { Text("删除", color = Danger) },
            onClick = {
                menuExpanded = false
                onDelete()
            },
        )
    }
}

@Composable
private fun MinimalSplitRow(summary: String, onClick: () -> Unit) {
    MinimalDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SoftSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_apps),
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("分应用代理", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(summary, color = InkMuted, fontSize = 13.sp)
        }
        MinimalChevron()
    }
}

@Composable
private fun MinimalGroupLabel(label: String) {
    Text(
        text = label,
        color = InkMuted,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 2.sp,
        modifier = Modifier.padding(top = 26.dp, bottom = 6.dp),
    )
}

@Composable
private fun MinimalGroup(content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        MinimalDivider()
        content()
    }
}

@Composable
private fun MinimalActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = InkMuted, fontSize = 13.sp)
            }
            MinimalChevron()
        }
        MinimalDivider()
    }
}

@Composable
private fun MinimalSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = InkMuted, fontSize = 13.sp)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        MinimalDivider()
    }
}

@Composable
private fun MinimalSegmented(selected: ThemeMode, onSelected: (ThemeMode) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SoftSurface)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        listOf(
            ThemeMode.LIGHT to "浅色",
            ThemeMode.DARK to "深色",
            ThemeMode.SYSTEM to "跟随系统",
        ).forEach { (mode, label) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected == mode) CardSurface else Color.Transparent)
                    .clickable(role = Role.Button) { onSelected(mode) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (selected == mode) Ink else InkMuted,
                    fontSize = 14.sp,
                    fontWeight = if (selected == mode) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun MinimalChevron() {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = InkMuted,
        modifier = Modifier.size(18.dp),
    )
}

@Composable
private fun MinimalDivider(color: Color = CardBorder) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
private fun MinimalVerticalDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(CardBorder))
}

@Composable
private fun MinimalMetric(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    tint: Color = Ink,
) {
    Column(modifier = modifier.padding(top = 18.dp, bottom = 4.dp)) {
        Text(label, color = InkMuted, fontSize = 12.sp, maxLines = 1)
        Spacer(Modifier.height(7.dp))
        Text(
            text = value,
            color = tint,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.7).sp,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.height(5.dp))
        Text(sub, color = InkMuted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun MinimalSectionHead(title: String, trailing: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Text(trailing, color = InkMuted, fontSize = 13.sp)
    }
}

@Composable
private fun MinimalValueRow(title: String, subtitle: String, value: String) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = InkMuted, fontSize = 13.sp)
            }
            Text(
                text = value,
                color = Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        MinimalDivider()
    }
}

@Composable
private fun MinimalTrackRow(path: EnginePathStat) {
    val loss = path.lossPercent ?: 0.0
    val quality = if (path.active) (1f - (loss / 100.0)).toFloat().coerceIn(0f, 1f) else 0f
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "轨道 ${path.id + 1}",
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(52.dp),
            )
            Text(
                if (path.active) "活跃" else "未活跃",
                color = if (path.active) Ink else InkMuted,
                fontSize = 12.sp,
                fontWeight = if (path.active) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.width(40.dp),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(CardBorder),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(quality)
                        .height(3.dp)
                        .background(Ink)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = if (path.active) {
                    path.minRttMs?.let { "$it ms · ${String.format(java.util.Locale.US, "%.1f%%", loss)}" } ?: "—"
                } else {
                    "—"
                },
                color = InkMuted,
                fontSize = 13.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
        MinimalDivider()
    }
}

@Composable
private fun MinimalRateChart(down: List<Float>, up: List<Float>) {
    val gridColor = CardBorder
    val downColor = Ink
    val upColor = InkMuted.copy(alpha = 0.38f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        val w = size.width
        val h = size.height
        for (i in 1..3) {
            drawLine(
                color = gridColor,
                start = Offset(0f, h * i / 4f),
                end = Offset(w, h * i / 4f),
                strokeWidth = 1.dp.toPx(),
            )
        }
        val maxValue = ((down.maxOrNull() ?: 0f).coerceAtLeast(up.maxOrNull() ?: 0f)).coerceAtLeast(1f)
        fun drawSeries(values: List<Float>, color: Color, width: Float, dashed: Boolean) {
            if (values.isEmpty()) return
            val points = if (values.size == 1) listOf(values[0], values[0]) else values
            val path = Path()
            points.forEachIndexed { index, value ->
                val x = w * index / (points.size - 1).toFloat()
                val y = h * (1f - (value / maxValue).coerceIn(0f, 1f))
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = width,
                    cap = StrokeCap.Round,
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 7.dp.toPx())) else null,
                ),
            )
        }
        drawSeries(down, downColor, 2.dp.toPx(), false)
        drawSeries(up, upColor, 1.6.dp.toPx(), true)
    }
}

@Composable
private fun rememberConnectionDuration(connected: Boolean): String {
    var since by remember { mutableStateOf<Long?>(null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connected) {
        if (!connected) {
            since = null
            return@LaunchedEffect
        }
        since = System.currentTimeMillis()
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    return since?.let { formatDuration(now - it) } ?: "—"
}

@Composable
private fun RunDashboard(
    profile: TunnelProfile?,
    state: VpnState,
    stats: EngineStats?,
    onPower: () -> Unit,
    onImport: () -> Unit,
    onNodes: () -> Unit,
    onSettings: () -> Unit,
) {
    val connected = state is VpnState.Connected
    val connecting = state is VpnState.Connecting
    val history = remember { mutableStateListOf<Float>() }
    var connectedSince by remember { mutableStateOf<Long?>(null) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(stats) {
        if (stats == null) return@LaunchedEffect
        history.add(((stats.downRateBps ?: 0L).coerceAtLeast(0L)).toFloat())
        while (history.size > 48) history.removeAt(0)
    }
    LaunchedEffect(connected) {
        if (!connected) {
            connectedSince = null
            history.clear()
            return@LaunchedEffect
        }
        connectedSince = System.currentTimeMillis()
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }

    val statusText = when (state) {
        is VpnState.Connected -> "已连接"
        is VpnState.Connecting -> "连接中"
        is VpnState.Error -> "连接失败"
        else -> "未连接"
    }
    val appLoss = applicationLossPercent(stats)
    val fecPct = fecRecoveredPercent(stats)
    val score = linkScore(stats, appLoss)
    val jitter = stats?.jitterMs
    val duration = connectedSince?.let { formatDuration(nowMs - it) } ?: "—"
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .backdrop()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {},
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tsubasa",
                            color = Ink,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = profile?.name ?: "未选择节点",
                            color = InkMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            connected -> Positive
                                            connecting -> AccentCyan
                                            state is VpnState.Error -> Danger
                                            else -> InkMuted
                                        }
                                    )
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(statusText, color = InkSecondary, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (connected) Positive else SoftSurface)
                                .border(1.dp, if (connected) Positive else CardBorder, CircleShape)
                                .clickable(role = Role.Button, onClick = onPower),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(if (profile == null) R.drawable.ic_add else R.drawable.ic_power),
                                contentDescription = if (connected) "断开" else "连接",
                                tint = if (connected) Color.White else Ink,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                if (profile == null) {
                    TelemetryCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("还没有节点", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Text("导入 tsubasa:// 链接后显示实时遥测", color = InkMuted, fontSize = 12.sp)
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = onImport, shape = RoundedCornerShape(99.dp)) {
                                Text("导入链接")
                            }
                        }
                    }
                } else {
                    TelemetryCard {
                        Column(Modifier.padding(16.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                HealthMetric(
                                    label = "公网丢包",
                                    value = formatPercent(stats?.lossPercent),
                                    caption = "下行恢复前",
                                    modifier = Modifier.weight(1f),
                                    tint = if ((stats?.lossPercent ?: 0.0) > 1.0) Danger else Ink,
                                )
                                HealthMetric(
                                    label = "FEC 补回",
                                    value = formatPercent(fecPct),
                                    caption = "${stats?.recovered ?: 0} 包",
                                    modifier = Modifier.weight(1f),
                                    tint = Positive,
                                )
                                HealthMetric(
                                    label = "应用层丢包",
                                    value = formatPercent(appLoss),
                                    caption = "目标 ≤ 0.1%",
                                    modifier = Modifier.weight(1f),
                                    tint = if ((appLoss ?: 0.0) > 0.1) Danger else Positive,
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val grade = score?.let(::scoreGrade) ?: "—"
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if ((score ?: 0) >= 80) Positive.copy(alpha = 0.18f) else Accent.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(grade, color = if ((score ?: 0) >= 80) Positive else Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("${score ?: "—"} 分", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = "链路健康 · 抖动 ${jitter?.let { "+${it} ms" } ?: "—"}",
                                    color = InkMuted,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    TelemetryCard {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("实时速率", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = "↓ ${formatRate(stats?.downRateBps ?: 0L)}   ↑ ${formatRate(stats?.upRateBps ?: 0L)}",
                                    color = Positive,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            RateChart(history)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ValueCard(
                            label = "当前延迟",
                            value = stats?.latencyMs?.let { "$it ms" } ?: "—",
                            caption = "最低 ${stats?.minRttMs?.let { "$it ms" } ?: "—"}",
                            modifier = Modifier.weight(1f),
                        )
                        ValueCard(
                            label = "传输通道",
                            value = "UDP",
                            caption = "PMTU ${stats?.maxWire?.let { "$it B" } ?: "—"}",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ValueCard(
                            label = "累计下行",
                            value = formatBytes(stats?.bytesDown ?: 0L),
                            caption = "交付 ${stats?.delivered ?: 0} 包",
                            modifier = Modifier.weight(1f),
                        )
                        ValueCard(
                            label = "累计上行",
                            value = formatBytes(stats?.bytesUp ?: 0L),
                            caption = "运行 $duration",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    TelemetryCard {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("多路径轨道", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "${stats?.activePaths ?: 0}/${stats?.totalPaths ?: 0} 条活跃",
                                    color = InkMuted,
                                    fontSize = 11.sp,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val paths = stats?.paths.orEmpty()
                            if (paths.isEmpty()) {
                                Text("连接后显示路径遥测", color = InkMuted, fontSize = 12.sp)
                            } else {
                                paths.forEach { path -> PathTrackRow(path) }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
            AppBottomNav(
                selected = 0,
                onRun = {},
                onNodes = onNodes,
                onSettings = onSettings,
            )
        }
    }
}

@Composable
private fun TelemetryCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardSurface)
            .border(1.dp, CardBorder, shape),
    ) {
        content()
    }
}

@Composable
private fun HealthMetric(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
    tint: Color = Ink,
) {
    Column(modifier) {
        Text(label, color = InkMuted, fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = tint, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(caption, color = InkMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ValueCard(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    TelemetryCard(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, color = InkMuted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            Text(value, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(caption, color = InkMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RateChart(values: List<Float>) {
    val lineColor = Positive
    val gridColor = CardBorder
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
    ) {
        val width = size.width
        val height = size.height
        for (i in 1..3) {
            drawLine(
                color = gridColor,
                start = Offset(0f, height * i / 4f),
                end = Offset(width, height * i / 4f),
                strokeWidth = 1.dp.toPx(),
            )
        }
        if (values.size < 2) return@Canvas
        val maxValue = values.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = width * index / (values.size - 1).toFloat()
            val y = height * (1f - (value / maxValue).coerceIn(0f, 1f))
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun PathTrackRow(path: EnginePathStat) {
    val loss = path.lossPercent ?: 0.0
    val quality = (1f - (loss / 100.0)).toFloat().coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (path.active) Positive else InkMuted)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "轨道 ${path.id + 1}",
            color = Ink,
            fontSize = 12.sp,
            modifier = Modifier.width(48.dp),
        )
        Text(
            text = if (path.active) "活跃" else "备用",
            color = if (path.active) Positive else InkMuted,
            fontSize = 10.sp,
            modifier = Modifier.width(30.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(5.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(SoftSurface),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(quality)
                    .height(5.dp)
                    .background(if (path.active) Positive else InkMuted),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = path.minRttMs?.let { "$it ms" } ?: "—",
            color = InkSecondary,
            fontSize = 10.sp,
            modifier = Modifier.width(48.dp),
        )
        Text(
            text = String.format(java.util.Locale.US, "%.1f%%", loss),
            color = InkMuted,
            fontSize = 10.sp,
            modifier = Modifier.width(42.dp),
        )
    }
}

@Composable
private fun AppBottomNav(
    selected: Int,
    onRun: () -> Unit,
    onNodes: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavItem("运行", R.drawable.ic_power, selected == 0, onRun)
        NavItem("节点", R.drawable.ic_shield, selected == 1, onNodes)
        NavItem("设置", R.drawable.ic_settings, selected == 2, onSettings)
    }
}

@Composable
private fun NavItem(label: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) SoftAccent else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = if (selected) Accent else InkMuted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(label, color = if (selected) Ink else InkMuted, fontSize = 10.sp)
    }
}

private fun applicationLossPercent(stats: EngineStats?): Double? {
    val sent = stats?.sent ?: return null
    val delivered = stats.delivered ?: return null
    if (sent <= 0L) return null
    return ((sent - delivered).coerceAtLeast(0L).toDouble() / sent * 100.0)
}

private fun fecRecoveredPercent(stats: EngineStats?): Double? {
    val sent = stats?.sent ?: return null
    val delivered = stats.delivered ?: return null
    val recovered = stats.recovered ?: return null
    val lostBefore = sent - delivered + recovered
    if (lostBefore <= 0L) return null
    return (recovered.toDouble() / lostBefore * 100.0).coerceIn(0.0, 100.0)
}

private fun linkScore(stats: EngineStats?, appLoss: Double?): Int? {
    if (stats == null) return null
    val loss = appLoss ?: stats.lossPercent ?: return null
    val jitter = stats.jitterMs ?: 0
    return (100.0 - loss * 2.0 - jitter * 0.28).roundToInt().coerceIn(0, 100)
}

private fun scoreGrade(score: Int): String = when {
    score >= 90 -> "A"
    score >= 80 -> "B"
    score >= 70 -> "C"
    else -> "D"
}

private fun formatPercent(value: Double?): String = if (value == null) {
    "—"
} else {
    String.format(java.util.Locale.US, "%.2f%%", value)
}

@Composable
private fun AppHeader(onAdd: () -> Unit, onSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.brand_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp)),
        )
        Spacer(Modifier.width(11.dp))
        Column {
            Text(
                text = "tsubasa",
                color = Ink,
                fontSize = 22.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            )
            Text(
                text = stringResource(R.string.brand_tagline),
                color = InkMuted,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                letterSpacing = 1.3.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SoftSurface)
                .border(1.dp, CardBorder, CircleShape)
                .clickable(role = Role.Button, onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = "设置",
                tint = InkSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        // A single clipped action: no nested circular Surface/shadow, which
        // used to leave a square-ish halo around the old plus button.
        Box(
            modifier = Modifier
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(99.dp),
                    ambientColor = Color(0x552E7CF6),
                    spotColor = Color(0x552E7CF6),
                )
                .clip(RoundedCornerShape(99.dp))
                .background(Brush.linearGradient(listOf(Accent, AccentAlt)))
                .clickable(role = Role.Button, onClick = onAdd)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.import_link_action),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun HeroCard(
    profile: TunnelProfile,
    state: VpnState,
    logs: List<String>,
    liveLatencyMs: Int?,
    onPower: () -> Unit,
) {
    val connected = state is VpnState.Connected
    val connecting = state is VpnState.Connecting
    val error = state as? VpnState.Error
    val ringTarget = when {
        connected -> Positive
        connecting -> AccentCyan
        error != null -> Danger
        else -> RingOff
    }
    val ringColor by animateColorAsState(
        targetValue = ringTarget,
        animationSpec = tween(durationMillis = 300),
        label = "connection-ring-color",
    )
    val infinite = rememberInfiniteTransition(label = "connection-ring")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
        ),
        label = "connection-ring-spin",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "connection-ring-pulse",
    )
    val glow = when {
        connected -> pulse
        connecting -> 0.9f
        else -> 0f
    }
    val logLatency = remember(logs) { averageLatencyMs(logs) }
    val latency = liveLatencyMs ?: logLatency
    var connectedSince by remember { mutableStateOf<Long?>(null) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connected) {
        if (connected) {
            connectedSince = System.currentTimeMillis()
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000)
            }
        } else {
            connectedSince = null
        }
    }
    val duration = connectedSince?.let { formatDuration(nowMs - it) }.orEmpty()
    val arcColor = HeroText

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(168.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onPower),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 4.dp.toPx()
                val radius = size.minDimension / 2f - 10.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val arcSize = Size(radius * 2f, radius * 2f)
                val arcTopLeft = Offset(center.x - radius, center.y - radius)
                if (glow > 0f) {
                    drawCircle(
                        color = ringColor.copy(alpha = 0.10f * glow),
                        radius = radius + 4.dp.toPx(),
                        style = Stroke(width = 22.dp.toPx()),
                    )
                    drawCircle(
                        color = ringColor.copy(alpha = 0.18f * glow),
                        radius = radius,
                        style = Stroke(width = 11.dp.toPx()),
                    )
                }
                drawCircle(
                    color = ringColor,
                    radius = radius,
                    style = Stroke(width = stroke),
                )
                if (connecting) {
                    drawArc(
                        color = arcColor,
                        startAngle = spin,
                        sweepAngle = 78f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    connected -> {
                        Text(
                            text = latency?.let { "$it ms" } ?: "已连接",
                            color = Ink,
                            fontSize = 32.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (duration.isNotEmpty()) "已连接 · $duration" else "已连接",
                            color = InkSecondary,
                            fontSize = 10.5.sp,
                        )
                        Text(
                            text = "点按断开",
                            color = InkMuted,
                            fontSize = 10.5.sp,
                        )
                    }
                    connecting -> {
                        Text(
                            text = "连接中…",
                            color = Ink,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "正在建立隧道",
                            color = InkSecondary,
                            fontSize = 11.5.sp,
                        )
                        Text(
                            text = "点按取消",
                            color = InkMuted,
                            fontSize = 10.5.sp,
                        )
                    }
                    error != null -> {
                        Text(
                            text = "连接失败",
                            color = Ink,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "点按重试",
                            color = InkMuted,
                            fontSize = 10.5.sp,
                        )
                    }
                    else -> {
                        Text(
                            text = "未连接",
                            color = Ink,
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "点按连接",
                            color = InkMuted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = error.message,
                color = Danger,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            TextButton(onClick = onPower) {
                Text("重试", color = AccentCyan)
            }
        }
    }
}

@Composable
private fun ParameterPills(profile: TunnelProfile, connected: Boolean, downRate: Long?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        if (profile.fec) {
            FeatureChip(stringResource(R.string.feature_fec, profile.fecGen))
        } else {
            FeatureChip("FEC 关")
        }
        Spacer(Modifier.width(8.dp))
        FeatureChip(stringResource(R.string.feature_paths, profile.paths))
        Spacer(Modifier.width(8.dp))
        val third = if (connected && downRate != null) {
            "↓ ${formatRate(downRate)}"
        } else if (profile.look == "quic") {
            "QUIC"
        } else if (profile.obfs) {
            "混淆开"
        } else {
            "混淆关"
        }
        FeatureChip(third)
    }
}

private fun formatRate(bytesPerSecond: Long): String = when {
    bytesPerSecond >= 1024L * 1024L ->
        String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSecond / 1024.0 / 1024.0)
    bytesPerSecond >= 1024L ->
        String.format(java.util.Locale.US, "%.0f KB/s", bytesPerSecond / 1024.0)
    else -> "$bytesPerSecond B/s"
}

@Composable
private fun FeatureChip(text: String) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(SoftSurface)
            .border(1.dp, SoftBorder, shape)
    ) {
        Text(
            text = text,
            color = InkSecondary,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            maxLines = 1,
        )
    }
}

private fun averageLatencyMs(logs: List<String>): Int? {
    val line = logs.lastOrNull { it.contains("paths (") } ?: return null
    val values = Regex("(\\d+)\\s*ms").findAll(line)
        .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
        .toList()
    if (values.isEmpty()) return null
    return values.average().roundToInt()
}

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(total / 3600, (total % 3600) / 60, total % 60)
}

@Composable
private fun PowerButton(
    connectedOrActive: Boolean,
    connecting: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(
        if (connectedOrActive) R.string.disconnect else R.string.connect
    )
    val brush = Brush.linearGradient(listOf(Accent, AccentAlt))
    Box(
        modifier = Modifier
            .size(74.dp)
            .clip(CircleShape)
            .background(SoftAccent)
            .border(1.dp, SoftBorder, CircleShape)
            .padding(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    ambientColor = Color(0x554C7DFF),
                    spotColor = Color(0x554C7DFF),
                )
                .clip(CircleShape)
                .background(brush)
                .border(1.dp, Color(0x55FFFFFF), CircleShape)
                .clickable(role = Role.Button) { onClick() },
            contentAlignment = Alignment.Center,
        ) {
            if (connecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_power),
                    contentDescription = description,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyHero(onImport: () -> Unit) {
    UnifiedCard(shape = PanelShape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(LogoBox),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.brand_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.no_profiles_title),
                color = Ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                text = stringResource(R.string.no_profiles_desc),
                color = InkSecondary,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onImport,
                shape = RoundedCornerShape(99.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Color.White,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.import_link))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProfileRow(
    profile: TunnelProfile,
    selected: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    if (selected) Color(0x1A2E7CF6) else CardSurface
                )
                .border(
                    1.dp,
                    if (selected) Accent.copy(alpha = 0.85f) else CardBorder,
                    shape,
                )
                .combinedClickable(
                    role = Role.RadioButton,
                    onClick = onSelect,
                    onLongClick = { menuExpanded = true },
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    color = Ink,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (selected) "当前线路" else "备用线路",
                    color = InkMuted,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = LinkText,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = InkMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("编辑参数", color = Ink) },
                onClick = {
                    menuExpanded = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text("重命名", color = Ink) },
                onClick = {
                    menuExpanded = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text("删除", color = Danger) },
                onClick = {
                    menuExpanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun LogsCard(lines: List<String>) {
    UnifiedCard {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Accent)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.logs_title),
                    color = InkSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(9.dp))
            val panelShape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(panelShape)
                    .background(SoftSurface)
                    .border(1.dp, SoftBorder, panelShape)
                    .padding(horizontal = 11.dp, vertical = 9.dp)
            ) {
                if (lines.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_logs),
                        color = InkMuted,
                        fontSize = 11.sp,
                    )
                } else {
                    lines.forEach { line ->
                        Text(
                            text = line,
                            color = InkMuted,
                            fontSize = 10.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionDetailsCard(profile: TunnelProfile) {
    val server = when {
        profile.servers.isEmpty() -> "—"
        profile.servers.size > 1 -> stringResource(
            R.string.details_server_more, profile.servers.first(), profile.servers.size
        )
        else -> profile.servers.first()
    }
    val transport = if (profile.fec) {
        stringResource(R.string.details_udp_fec, profile.fecGen)
    } else {
        stringResource(R.string.details_udp)
    }
    val obfs = when {
        profile.look == "quic" -> "QUIC 伪装 · ${profile.lookName}"
        !profile.obfs -> "混淆关"
        profile.obfsPrefix.isBlank() || profile.obfsPrefix.equals("none", ignoreCase = true) -> "混淆开"
        else -> "混淆开 · ${profile.obfsPrefix}"
    }
    val mtu = stringResource(R.string.details_mtu_value, profile.tunMtu, profile.wireMtu)
    val dns = if (profile.dns.isEmpty()) "—" else profile.dns.joinToString(" · ")
    val hop = when {
        profile.serverPorts > 0 -> "连续 ${profile.serverPorts} 个端口（自动发现）"
        profile.hopSeconds > 0 -> "每 ${profile.hopSeconds} 秒"
        else -> "关"
    }

    UnifiedCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SoftAccent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_shield),
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(9.dp))
                Column {
                    Text(
                        text = stringResource(R.string.details_title),
                        color = InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.details_encrypted),
                        color = InkMuted,
                        fontSize = 9.5.sp,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            DetailRow(stringResource(R.string.details_server), server)
            DetailDivider()
            DetailRow(stringResource(R.string.details_transport), transport)
            DetailDivider()
            DetailRow(stringResource(R.string.details_paths), stringResource(R.string.details_paths_value, profile.paths))
            DetailDivider()
            DetailRow(stringResource(R.string.details_obfs), obfs)
            DetailDivider()
            DetailRow(stringResource(R.string.details_mtu), mtu)
            DetailDivider()
            DetailRow(stringResource(R.string.details_dns), dns)
            DetailDivider()
            DetailRow("端口跳跃", hop)
            DetailDivider()
            DetailRow("IPv6", if (profile.blockIPv6) "已屏蔽" else "已启用（双栈）")
        }
    }
}

@Composable
private fun ConnectionQualityCard(stats: EngineStats?) {
    UnifiedCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = "链路质量",
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            if (stats == null) {
                Text(
                    text = "连接后显示实时路径延迟、丢包率、带宽和流量。",
                    color = InkMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            } else {
                DetailRow("当前延迟", stats.latencyMs?.let { "${it} ms" } ?: "—")
                DetailDivider()
                DetailRow("最小 RTT", stats.minRttMs?.let { "${it} ms" } ?: "—")
                DetailDivider()
                DetailRow(
                    "丢包率",
                    stats.lossPercent?.let { String.format(java.util.Locale.US, "%.2f%%", it) } ?: "—",
                )
                DetailDivider()
                DetailRow(
                    "活跃路径",
                    if (stats.activePaths != null && stats.totalPaths != null) {
                        "${stats.activePaths}/${stats.totalPaths}"
                    } else {
                        "—"
                    },
                )
                DetailDivider()
                DetailRow("实时下行", stats.downRateBps?.let { formatRate(it) } ?: "—")
                DetailDivider()
                DetailRow("估算带宽", stats.btlBwBps?.let { formatRate(it) } ?: "—")
                DetailDivider()
                DetailRow(
                    "累计流量",
                    if (stats.bytesUp != null || stats.bytesDown != null) {
                        "↑ ${formatBytes(stats.bytesUp ?: 0L)} / ↓ ${formatBytes(stats.bytesDown ?: 0L)}"
                    } else {
                        "—"
                    },
                )
                DetailDivider()
                DetailRow("安全握手", if (stats.secured == true) "已加密" else if (stats.secured == false) "否" else "—")
                if (stats.paths.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("路径明细", color = InkMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    stats.paths.forEach { path ->
                        Text(
                            text = "路径 ${path.id + 1} · ${if (path.active) "活跃" else "备用"} · " +
                                "${path.minRttMs?.let { "${it}ms" } ?: "—"} · " +
                                (path.lossPercent?.let { String.format(java.util.Locale.US, "丢包 %.2f%%", it) } ?: "丢包 —"),
                            color = InkSecondary,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L ->
        String.format(java.util.Locale.US, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
    bytes >= 1024L * 1024L ->
        String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024L ->
        String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            color = InkMuted,
            fontSize = 11.sp,
            modifier = Modifier.width(74.dp),
        )
        Text(
            text = value,
            color = InkSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DetailDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(SoftBorder)
    )
}

@Composable
private fun FooterNote() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_shield),
                contentDescription = null,
                tint = InkMuted,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.footer_privacy),
                color = InkMuted,
                fontSize = 10.sp,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.footer_version, BuildConfig.VERSION_NAME),
            color = InkMuted.copy(alpha = 0.65f),
            fontSize = 9.5.sp,
            letterSpacing = 0.3.sp,
        )
    }
}

@Composable
private fun RenameDialog(
    profile: TunnelProfile,
    onDismiss: () -> Unit,
    onRename: (String) -> String?,
) {
    val resources = LocalResources.current
    var text by remember(profile.id, profile.name) { mutableStateOf(profile.name) }
    var error by remember(profile.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkDialog,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = stringResource(R.string.rename_profile_title),
                color = Ink,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.profile_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error.orEmpty(),
                        color = Danger,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onRename(text)
                    if (err == null) onDismiss() else error = err
                },
                shape = RoundedCornerShape(99.dp),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ProfileEditDialog(
    profile: TunnelProfile,
    onDismiss: () -> Unit,
    onSave: (TunnelProfile) -> String?,
) {
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var paths by remember(profile.id) { mutableStateOf(profile.paths.toString()) }
    var fec by remember(profile.id) { mutableStateOf(profile.fec) }
    var fecGen by remember(profile.id) { mutableStateOf(profile.fecGen.toString()) }
    var fecMin by remember(profile.id) { mutableStateOf(profile.fecMin.toString()) }
    var fecTarget by remember(profile.id) { mutableStateOf(profile.fecTarget.toString()) }
    var harq by remember(profile.id) { mutableStateOf(profile.harq) }
    var obfs by remember(profile.id) { mutableStateOf(profile.obfs) }
    var obfsPrefix by remember(profile.id) { mutableStateOf(profile.obfsPrefix) }
    var look by remember(profile.id) { mutableStateOf(profile.look) }
    var lookName by remember(profile.id) { mutableStateOf(profile.lookName) }
    var wireMtu by remember(profile.id) { mutableStateOf(profile.wireMtu.toString()) }
    var tunMtu by remember(profile.id) { mutableStateOf(profile.tunMtu.toString()) }
    var dnsText by remember(profile.id) { mutableStateOf(profile.dns.joinToString(", ")) }
    var keepalive by remember(profile.id) { mutableStateOf(profile.keepaliveSeconds.toString()) }
    var hop by remember(profile.id) { mutableStateOf(profile.hopSeconds.toString()) }
    var blockIPv6 by remember(profile.id) { mutableStateOf(profile.blockIPv6) }
    var calibrate by remember(profile.id) { mutableStateOf(profile.calibrate) }
    var pmtu by remember(profile.id) { mutableStateOf(profile.pmtu) }
    var reorder by remember(profile.id) { mutableStateOf(profile.reorder) }
    var error by remember(profile.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkDialog,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = "编辑线路参数",
                color = Ink,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                ProfileField("线路名称", name) { name = it; error = null }
                ProfileField("路径数（1–16）", paths) { paths = it; error = null }
                ProfileSwitchRow("FEC 前向纠错", fec) { fec = it; error = null }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileField("FEC gen", fecGen, Modifier.weight(1f)) { fecGen = it; error = null }
                    ProfileField("FEC min", fecMin, Modifier.weight(1f)) { fecMin = it; error = null }
                }
                ProfileField("FEC target（0–1）", fecTarget) { fecTarget = it; error = null }
                ProfileSwitchRow("HARQ", harq) { harq = it; error = null }
                ProfileSwitchRow("混淆", obfs) { obfs = it; error = null }
                ProfileField("混淆前缀（none / tls）", obfsPrefix) { obfsPrefix = it; error = null }
                ProfileSwitchRow("QUIC 伪装（look quic）", look == "quic") {
                    look = if (it) "quic" else ""
                    if (it) obfs = false
                    error = null
                }
                ProfileField("look 域名（如 www.cloudflare.com）", lookName) { lookName = it; error = null }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileField("Wire MTU", wireMtu, Modifier.weight(1f)) { wireMtu = it; error = null }
                    ProfileField("TUN MTU", tunMtu, Modifier.weight(1f)) { tunMtu = it; error = null }
                }
                ProfileField("DNS（逗号分隔，最多 4 个）", dnsText) { dnsText = it; error = null }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileField("Keepalive 秒", keepalive, Modifier.weight(1f)) { keepalive = it; error = null }
                    ProfileField("端口跳跃秒", hop, Modifier.weight(1f)) { hop = it; error = null }
                }
                ProfileSwitchRow("屏蔽 IPv6（关闭后启用双栈）", blockIPv6) { blockIPv6 = it; error = null }
                ProfileSwitchRow("PMTU 探测", pmtu) { pmtu = it; error = null }
                ProfileSwitchRow("路径校准", calibrate) { calibrate = it; error = null }
                ProfileSwitchRow("乱序恢复", reorder) { reorder = it; error = null }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error.orEmpty(), color = Danger, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = runCatching {
                        profile.copy(
                            name = name.trim(),
                            paths = paths.trim().toInt(),
                            fec = fec,
                            fecGen = fecGen.trim().toInt(),
                            fecMin = fecMin.trim().toInt(),
                            fecTarget = fecTarget.trim().toDouble(),
                            harq = harq,
                            obfs = obfs,
                            obfsPrefix = obfsPrefix.trim().ifBlank { "none" },
                            look = look,
                            lookName = if (look == "quic") lookName.trim() else "",
                            wireMtu = wireMtu.trim().toInt(),
                            tunMtu = tunMtu.trim().toInt(),
                            dns = dnsText.split(',', ' ', '\n')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .distinct(),
                            keepaliveSeconds = keepalive.trim().toInt(),
                            hopSeconds = hop.trim().toInt(),
                            blockIPv6 = blockIPv6,
                            calibrate = calibrate,
                            pmtu = pmtu,
                            reorder = reorder,
                        ).also { it.validate() }
                    }.getOrElse {
                        error = it.message ?: "参数格式错误"
                        null
                    }
                    if (updated != null) {
                        val err = onSave(updated)
                        if (err == null) onDismiss() else error = err
                    }
                },
                shape = RoundedCornerShape(99.dp),
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun ProfileField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
    )
}

@Composable
private fun ProfileSwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SplitTunnelPill(
    config: SplitTunnelConfig,
    onClick: () -> Unit,
) {
    val summary = when (config.mode) {
        SplitTunnelMode.ALL -> stringResource(R.string.split_all_summary)
        SplitTunnelMode.ONLY_SELECTED ->
            stringResource(R.string.split_only_summary, config.packages.size)
        SplitTunnelMode.EXCLUDE_SELECTED ->
            stringResource(R.string.split_exclude_summary, config.packages.size)
    }
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardSurface)
            .border(1.dp, CardBorder, shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SoftSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_apps),
                    contentDescription = null,
                    tint = InkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.split_tunnel_title),
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = summary,
                    color = InkMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = InkMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private data class AppEntry(
    val packageName: String,
    val label: String,
    val lastUpdateTime: Long,
)

private fun loadLaunchableApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, 0)
    }
    return resolved.mapNotNull { info ->
        val activity = info.activityInfo ?: return@mapNotNull null
        val appInfo = activity.applicationInfo ?: return@mapNotNull null
        val pkg = appInfo.packageName
        if (pkg == context.packageName) return@mapNotNull null
        val label = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(pkg)
        val lastUpdate = runCatching {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0).lastUpdateTime
        }.getOrDefault(0L)
        AppEntry(pkg, label, lastUpdate)
    }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
}

@Composable
private fun SplitModeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(99.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = shape,
        color = if (selected) Accent else SoftSurface,
        border = BorderStroke(1.dp, if (selected) Accent else SoftBorder),
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else InkSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SplitTunnelDialog(
    initial: SplitTunnelConfig,
    onDismiss: () -> Unit,
    onApply: (SplitTunnelMode, Set<String>) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var mode by remember(initial) { mutableStateOf(initial.mode) }
    var selected by remember(initial) { mutableStateOf(initial.packages) }
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    var sortRecent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }

    val filtered = remember(apps, query, sortRecent) {
        val base = apps.orEmpty().let { list ->
            if (sortRecent) list.sortedByDescending { it.lastUpdateTime } else list
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) base else base.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }
    val modeDescription = when (mode) {
        SplitTunnelMode.ALL -> stringResource(R.string.split_mode_all_desc)
        SplitTunnelMode.ONLY_SELECTED -> stringResource(R.string.split_mode_only_desc)
        SplitTunnelMode.EXCLUDE_SELECTED -> stringResource(R.string.split_mode_exclude_desc)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkDialog,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = stringResource(R.string.split_tunnel_title),
                color = Ink,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SplitModeChip(
                        label = stringResource(R.string.split_mode_all),
                        selected = mode == SplitTunnelMode.ALL,
                        modifier = Modifier.weight(1f),
                    ) {
                        mode = SplitTunnelMode.ALL
                        error = null
                    }
                    SplitModeChip(
                        label = stringResource(R.string.split_mode_only),
                        selected = mode == SplitTunnelMode.ONLY_SELECTED,
                        modifier = Modifier.weight(1f),
                    ) {
                        mode = SplitTunnelMode.ONLY_SELECTED
                        error = null
                    }
                    SplitModeChip(
                        label = stringResource(R.string.split_mode_exclude),
                        selected = mode == SplitTunnelMode.EXCLUDE_SELECTED,
                        modifier = Modifier.weight(1f),
                    ) {
                        mode = SplitTunnelMode.EXCLUDE_SELECTED
                        error = null
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = modeDescription,
                    color = InkSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )

                if (mode != SplitTunnelMode.ALL) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.split_search_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = {
                            selected = selected + filtered.map { it.packageName }
                            error = null
                        }) { Text("全选") }
                        TextButton(onClick = {
                            val next = selected.toMutableSet()
                            filtered.forEach { app ->
                                if (!next.add(app.packageName)) next.remove(app.packageName)
                            }
                            selected = next
                            error = null
                        }) { Text("反选") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { sortRecent = !sortRecent }) {
                            Text(if (sortRecent) "按名称" else "最近更新")
                        }
                    }
                    Spacer(Modifier.height(2.dp))

                    when (val list = apps) {
                        null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(96.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Accent,
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.split_loading),
                                        color = InkMuted,
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                        }
                        else -> {
                            if (list.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.split_no_apps),
                                    color = InkMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            } else if (filtered.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.split_no_match),
                                    color = InkMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 250.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    items(filtered, key = { it.packageName }) { app ->
                                        val checked = app.packageName in selected
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable(role = Role.Checkbox) {
                                                    selected = if (checked) {
                                                        selected - app.packageName
                                                    } else {
                                                        selected + app.packageName
                                                    }
                                                    error = null
                                                }
                                                .padding(vertical = 5.dp, horizontal = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(SoftAccent),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = app.label.take(1).uppercase(),
                                                    color = InkSecondary,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                            Spacer(Modifier.width(9.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = app.label,
                                                    color = Ink,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = app.packageName,
                                                    color = InkMuted,
                                                    fontSize = 9.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { checkedNow ->
                                                    selected = if (checkedNow) {
                                                        selected + app.packageName
                                                    } else {
                                                        selected - app.packageName
                                                    }
                                                    error = null
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.split_selected_count, selected.size),
                                color = InkMuted,
                                fontSize = 10.5.sp,
                            )
                        }
                    }
                }

                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error.orEmpty(),
                        color = Danger,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (mode != SplitTunnelMode.ALL && selected.isEmpty()) {
                        error = resources.getString(R.string.split_empty)
                    } else {
                        onApply(mode, selected)
                        onDismiss()
                    }
                },
                shape = RoundedCornerShape(99.dp),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ImportDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onImport: (String) -> String?,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var text by remember(initialText) { mutableStateOf(initialText) }
    var error by remember(initialText) { mutableStateOf<String?>(null) }

    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = SettingsBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.import_link),
                    color = Ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, SoftBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier.fillMaxSize(),
                    textStyle = TextStyle(color = Ink, fontSize = 13.sp, lineHeight = 19.sp),
                    maxLines = Int.MAX_VALUE,
                    cursorBrush = SolidColor(Accent),
                    decorationBox = { inner ->
                        if (text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.import_link_hint),
                                color = InkMuted,
                                fontSize = 13.sp,
                            )
                        }
                        inner()
                    },
                )
            }
            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Text(text = error.orEmpty(), color = Danger, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        val clip = runCatching {
                            val manager = context.getSystemService(ClipboardManager::class.java)
                            manager?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        }.getOrNull()
                        if (clip.isNullOrBlank()) {
                            error = resources.getString(R.string.paste_empty)
                        } else {
                            text = clip
                            error = null
                        }
                    }
                ) {
                    Text(stringResource(R.string.paste))
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        if (text.isBlank()) {
                            error = resources.getString(R.string.empty_link)
                        } else {
                            val err = onImport(text)
                            if (err == null) onDismiss() else error = err
                        }
                    },
                    shape = RoundedCornerShape(99.dp),
                ) {
                    Text(stringResource(R.string.import_link_action))
                }
            }
        }
    }
}

private fun crashSummary(raw: String): String =
    raw.lineSequence().take(30).joinToString("\n").take(3000)

@Composable
private fun CrashBanner(summary: String, onClear: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0x26F87171),
        border = BorderStroke(1.dp, Color(0x55F87171)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "上次崩溃",
                    color = Danger,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClear) {
                    Text("清除")
                }
            }
            Text(
                text = summary,
                color = Ink,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 30,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VersionPanel(profile: TunnelProfile?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var official by remember { mutableStateOf<OfficialCoreRelease?>(null) }
    var update by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var checkError by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var pendingPermissionFile by remember { mutableStateOf<File?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val file = pendingPermissionFile
        pendingPermissionFile = null
        if (file != null) {
            if (UpdateChecker.canInstallPackages(context)) {
                runCatching { UpdateChecker.installApk(context, file) }.onFailure {
                    actionError = "打开系统安装器失败：${it.message ?: "未知错误"}"
                }
            } else {
                actionError = "尚未授予安装未知应用权限，请授权后再点安装"
            }
        }
    }

    fun checkUpdates() {
        if (checking) return
        checking = true
        checkError = null
        scope.launch {
            val officialResult = UpdateChecker.checkOfficialLatest()
            val appResult = UpdateChecker.checkAppUpdate()
            official = officialResult.getOrNull()
            update = appResult.getOrNull()
            val errors = buildList {
                officialResult.exceptionOrNull()?.let {
                    add("官方核心检查失败：${it.message ?: "网络错误"}")
                }
                appResult.exceptionOrNull()?.let {
                    add("客户端更新信息获取失败：${it.message ?: "网络错误"}")
                }
            }
            checkError = errors.joinToString("\n").ifEmpty { null }
            checking = false
        }
    }

    fun install(file: File) {
        actionError = null
        if (!UpdateChecker.canInstallPackages(context)) {
            pendingPermissionFile = file
            runCatching {
                permissionLauncher.launch(UpdateChecker.unknownSourcesSettingsIntent(context))
            }.onFailure {
                actionError = "打开系统设置失败：${it.message ?: "未知错误"}"
            }
            return
        }
        runCatching { UpdateChecker.installApk(context, file) }.onFailure {
            actionError = "打开系统安装器失败：${it.message ?: "未知错误"}"
        }
    }

    fun downloadAndInstall() {
        val info = update ?: return
        if (downloading) return
        downloading = true
        actionError = null
        scope.launch {
            val result = UpdateChecker.downloadApk(context, info)
            downloading = false
            result.onSuccess { file ->
                downloadedFile = file
                install(file)
            }.onFailure {
                actionError = "下载失败：${it.message ?: "网络错误"}"
            }
        }
    }

    LaunchedEffect(Unit) {
        checkUpdates()
    }

    BackHandler(onBack = onDismiss)

    val officialNewer = official?.let {
        UpdateChecker.isNewerVersion(it.version, BuildConfig.CORE_VERSION)
    } ?: false
    // An update is only offered when the manifest's Android versionCode is
    // strictly newer. The core version on its own must never resurrect an
    // update prompt for the version already installed.
    val appNewer = update?.let {
        it.versionCode > BuildConfig.VERSION_CODE &&
            it.versionName != BuildConfig.VERSION_NAME
    } ?: false

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = SettingsBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "版本信息",
                    color = Ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("返回", color = LinkText)
                }
            }
            Spacer(Modifier.height(12.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CardSurface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, CardBorder),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "版本信息",
                        color = Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsInfoRow(
                        label = "App 版本",
                        value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    )
                    SettingsInfoRow(
                        label = "核心版本",
                        value = "tsubasa ${BuildConfig.CORE_VERSION}",
                    )
                    val serverCore = profile?.serverCore.orEmpty()
                    SettingsInfoRow(
                        label = "服务端核心",
                        value = serverCore.ifBlank { "未知（旧链接）" },
                    )
                    if (serverCore.isNotBlank() && serverCore != BuildConfig.CORE_VERSION) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "服务端与客户端核心不一致：服务端 $serverCore / 客户端 ${BuildConfig.CORE_VERSION}",
                            color = Accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    SettingsInfoRow(
                        label = "官方最新核心",
                        value = when {
                            official != null -> official?.version.orEmpty()
                            checking -> "检查中…"
                            else -> "—"
                        },
                    )
                    if (official != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (officialNewer) {
                                "官方有新核心 ${official?.version}"
                            } else {
                                "官方核心已是最新"
                            },
                            color = if (officialNewer) Accent else Positive,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (checkError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = checkError.orEmpty(),
                            color = Danger,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { checkUpdates() },
                            enabled = !checking,
                            shape = RoundedCornerShape(99.dp),
                        ) {
                            if (checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else {
                                Text("检查更新")
                            }
                        }
                        if (official?.htmlUrl?.isNotBlank() == true) {
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(official?.htmlUrl))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }) {
                                Text("官方 Release")
                            }
                        }
                    }
                }
            }

            if (update != null && appNewer) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0x1F2E7CF6),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, Color(0x552E7CF6)),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "发现客户端更新",
                            color = Ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "v${update?.versionName} (${update?.versionCode}) · 核心 ${update?.coreVersion}",
                            color = Ink,
                            fontSize = 13.sp,
                        )
                        if (!update?.notes.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = update?.notes.orEmpty(),
                                color = InkMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { downloadAndInstall() },
                                enabled = !downloading,
                                shape = RoundedCornerShape(99.dp),
                            ) {
                                if (downloading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("正在下载…")
                                } else {
                                    Text("下载并安装")
                                }
                            }
                            if (downloadedFile != null && !downloading) {
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = {
                                    downloadedFile?.let { install(it) }
                                }) {
                                    Text("重新安装")
                                }
                            }
                        }
                    }
                }
            } else if (official != null && officialNewer) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = CardSurface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, CardBorder),
                ) {
                    Text(
                        text = "官方已有新核心 ${official?.version}，当前客户端更新包尚未适配或发布。",
                        color = InkMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            if (actionError != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = actionError.orEmpty(),
                    color = Danger,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

private enum class SettingsPage {
    HOME, VERSION, LOGS, PARAMS, QUICK, APPEARANCE, ABOUT
}

@Composable
private fun SettingsPanel(
    profile: TunnelProfile?,
    initialPage: SettingsPage = SettingsPage.HOME,
    onDismiss: () -> Unit,
) {
    var page by remember { mutableStateOf(initialPage) }
    when (page) {
        SettingsPage.HOME -> SettingsHome(
            onDismiss = onDismiss,
            onOpen = { page = it },
        )
        SettingsPage.VERSION -> VersionPanel(profile, onDismiss = onDismiss)
        SettingsPage.LOGS -> LogsPanel(onDismiss = onDismiss)
        SettingsPage.PARAMS -> ParamsPanel(profile, onDismiss = onDismiss)
        SettingsPage.QUICK -> QuickActionsPanel(onDismiss = onDismiss)
        SettingsPage.APPEARANCE -> AppearancePanel(onDismiss = onDismiss)
        SettingsPage.ABOUT -> AboutPanel(onDismiss = onDismiss)
    }
}

@Composable
private fun SettingsHome(
    onDismiss: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = SettingsBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "设置",
                    color = Ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("关闭", color = LinkText)
                }
            }
            Spacer(Modifier.height(14.dp))
            SettingsEntry(
                title = "版本信息",
                subtitle = "App ${BuildConfig.VERSION_NAME} · 核心 ${BuildConfig.CORE_VERSION}",
                onClick = { onOpen(SettingsPage.VERSION) },
            )
            Spacer(Modifier.height(12.dp))
            SettingsEntry(
                title = "连接日志",
                subtitle = "查看 / 复制 / 清空",
                onClick = { onOpen(SettingsPage.LOGS) },
            )
            Spacer(Modifier.height(12.dp))
            SettingsEntry(
                title = "连接参数",
                subtitle = "传输 · MTU · DNS",
                onClick = { onOpen(SettingsPage.PARAMS) },
            )
            Spacer(Modifier.height(12.dp))
            SettingsEntry(
                title = "快捷操作",
                subtitle = "快捷设置磁贴 / 开机自动连接",
                onClick = { onOpen(SettingsPage.QUICK) },
            )
            Spacer(Modifier.height(12.dp))
            SettingsEntry(
                title = "外观",
                subtitle = "深色 / 浅色 / 跟随系统",
                onClick = { onOpen(SettingsPage.APPEARANCE) },
            )
            Spacer(Modifier.height(12.dp))
            SettingsEntry(
                title = "关于",
                subtitle = "配置仅保存在本机",
                onClick = { onOpen(SettingsPage.ABOUT) },
            )
        }
    }
}

@Composable
private fun SettingsEntry(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardSurface)
            .border(1.dp, CardBorder, shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = InkMuted,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                painter = painterResource(if (selected) R.drawable.ic_check else R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = if (selected) Accent else InkMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LogsPanel(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lines by VpnStatus.logs.collectAsStateWithLifecycle()
    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = SettingsBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "连接日志",
                    color = Ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    val manager = context.getSystemService(ClipboardManager::class.java)
                    manager?.setPrimaryClip(
                        ClipData.newPlainText("Tsubasa logs", lines.joinToString("\n"))
                    )
                }) {
                    Text("复制", color = LinkText)
                }
                TextButton(onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Tsubasa 连接日志")
                        putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n"))
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(share, "分享连接日志")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) {
                    Text("分享", color = LinkText)
                }
            }
            Spacer(Modifier.height(12.dp))
            val logShape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(logShape)
                    .background(LogBg)
                    .border(1.dp, CardBorder, logShape)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                if (lines.isEmpty()) {
                    Text(
                        text = "暂无日志",
                        color = InkMuted,
                        fontSize = 12.sp,
                    )
                } else {
                    lines.forEach { line ->
                        Text(
                            text = line,
                            color = LogText,
                            fontSize = 11.sp,
                            lineHeight = 19.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            SettingsEntry(
                title = "清空日志",
                subtitle = "移除当前全部连接日志",
                onClick = {
                    VpnStatus.clearLogs()
                },
            )
        }
    }
}

@Composable
private fun ParamsPanel(profile: TunnelProfile?, onDismiss: () -> Unit) {
    val stats by VpnStatus.stats.collectAsStateWithLifecycle()
    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = SettingsBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "连接参数",
                    color = Ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("返回", color = LinkText)
                }
            }
            Spacer(Modifier.height(14.dp))
            if (profile == null) {
                Text(text = "还没有线路", color = InkMuted, fontSize = 13.sp)
            } else {
                ConnectionDetailsCard(profile)
                Spacer(Modifier.height(12.dp))
                ConnectionQualityCard(stats)
            }
        }
    }
}

@Composable
private fun AppearancePanel(onDismiss: () -> Unit) {
    val mode by AppSettings.themeMode.collectAsStateWithLifecycle()
    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = SettingsBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "外观",
                    color = Ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("返回", color = LinkText)
                }
            }
            Spacer(Modifier.height(14.dp))
            SettingsEntry(
                title = "深海翼（深色）",
                subtitle = "与品牌 Logo 同源的深海军蓝主题",
                selected = mode == ThemeMode.DARK,
                onClick = { AppSettings.setThemeMode(ThemeMode.DARK) },
            )
            Spacer(Modifier.height(10.dp))
            SettingsEntry(
                title = "浅色",
                subtitle = "明亮背景，适合白天使用",
                selected = mode == ThemeMode.LIGHT,
                onClick = { AppSettings.setThemeMode(ThemeMode.LIGHT) },
            )
            Spacer(Modifier.height(10.dp))
            SettingsEntry(
                title = "跟随系统",
                subtitle = "随手机深色模式自动切换",
                selected = mode == ThemeMode.SYSTEM,
                onClick = { AppSettings.setThemeMode(ThemeMode.SYSTEM) },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "主题会立即生效并保存；主页、设置、日志和弹窗都会同步切换。",
                color = InkMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun QuickActionsPanel(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val autoConnect by AppSettings.autoConnectOnBoot.collectAsStateWithLifecycle()
    val powerSaving by AppSettings.powerSaving.collectAsStateWithLifecycle()
    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = SettingsBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "快捷操作",
                    color = Ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("返回", color = LinkText)
                }
            }
            Spacer(Modifier.height(14.dp))
            val shape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(CardSurface)
                    .border(1.dp, CardBorder, shape)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("开机自动连接", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "重启后自动连接当前线路；需要已授予 VPN 权限",
                        color = InkMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = autoConnect,
                    onCheckedChange = { AppSettings.setAutoConnectOnBoot(it) },
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(CardSurface)
                    .border(1.dp, CardBorder, shape)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("省电模式", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "锁屏后降低通知/速率统计频率，减少后台唤醒",
                        color = InkMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = powerSaving,
                    onCheckedChange = { AppSettings.setPowerSaving(it) },
                )
            }
            Spacer(Modifier.height(12.dp))
            SettingsEntry(
                title = "快捷设置磁贴",
                subtitle = "在系统快捷设置中添加 Tsubasa，一键连接或断开",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent("android.settings.QUICK_SETTINGS")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
            SettingsEntry(
                title = "后台与电池优化",
                subtitle = "打开系统电池优化设置，减少系统限制 VPN 后台运行",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "连接通知会显示当前线路、延迟和实时下行速率。",
                color = InkMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun AboutPanel(onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = SettingsBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "关于",
                    color = Ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("返回", color = LinkText)
                }
            }
            Spacer(Modifier.height(14.dp))
            SettingsEntry(
                title = "Tsubasa",
                subtitle = "配置仅保存在本机",
                onClick = {},
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "App ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · 核心 ${BuildConfig.CORE_VERSION}",
                color = InkMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = InkMuted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
