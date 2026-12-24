package com.tsubasa.android.ui

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tsubasa.android.BuildConfig
import com.tsubasa.android.CrashLog
import com.tsubasa.android.LinkInbox
import com.tsubasa.android.R
import com.tsubasa.android.data.ProfileStore
import com.tsubasa.android.data.SplitTunnelConfig
import com.tsubasa.android.data.SplitTunnelMode
import com.tsubasa.android.data.SplitTunnelStore
import com.tsubasa.android.data.TunnelProfile
import com.tsubasa.android.update.AppUpdateInfo
import com.tsubasa.android.update.OfficialCoreRelease
import com.tsubasa.android.update.UpdateChecker
import com.tsubasa.android.vpn.TsubasaVpnService
import com.tsubasa.android.vpn.VpnState
import com.tsubasa.android.vpn.VpnStatus
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF172033)
private val InkSecondary = Color(0xFF56637C)
private val InkMuted = Color(0xFF8B97AE)
private val Accent = Color(0xFF4C7DFF)
private val AccentAlt = Color(0xFF8A6BFF)
private val Positive = Color(0xFF1F8F73)
private val Danger = Color(0xFFC65E6B)
private val PanelShape = RoundedCornerShape(28.dp)

// One shared surface palette for every card on the main screen. Keeping these
// opaque prevents the background gradient from tinting cards differently.
private val CardSurface = Color(0xFFFCFDFF)
private val CardBorder = Color(0xFFE1E8F3)
private val SoftSurface = Color(0xFFF2F5FB)
private val SoftBorder = Color(0xFFDDE6F3)
private val SoftAccent = Color(0xFFEEF3FF)

@Composable
fun TsubasaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE3EBFF),
            onPrimaryContainer = Color(0xFF142350),
            background = Color(0xFFF4F6FB),
            onBackground = Ink,
            surface = Color.White,
            onSurface = Ink,
            surfaceVariant = Color(0xFFE8EDF7),
            onSurfaceVariant = InkSecondary,
            outline = Color(0xFFDCE3EF),
            error = Danger,
        ),
        content = content,
    )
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
            .shadow(
                elevation = 4.dp,
                shape = shape,
                ambientColor = Color(0x142A3A63),
                spotColor = Color(0x182A3A63),
            )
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
    val splitConfig by SplitTunnelStore.config.collectAsStateWithLifecycle()
    val selected = profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showImport by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var importSeed by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<TunnelProfile?>(null) }
    var showSplitTunnel by remember { mutableStateOf(false) }
    var pendingConnectId by remember { mutableStateOf<String?>(null) }
    var crashText by remember { mutableStateOf(CrashLog.last?.let(::crashSummary)) }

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

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdrop()
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp)
        ) {
            AppHeader(
                onAdd = {
                    importSeed = ""
                    showImport = true
                },
                onSettings = { showSettings = true },
            )
            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
            ) {
                if (crashText != null) {
                    item(key = "crash") {
                        CrashBanner(crashText.orEmpty()) {
                            crashText = null
                            CrashLog.clear(context)
                        }
                    }
                }
                item(key = "hero") {
                    if (selected != null) {
                        HeroCard(
                            profile = selected,
                            state = vpnState,
                            onPower = {
                                when (vpnState) {
                                    is VpnState.Connected, is VpnState.Connecting ->
                                        TsubasaVpnService.disconnect(context)
                                    else -> connect(selected)
                                }
                            }
                        )
                    } else {
                        EmptyHero(
                            onImport = {
                                importSeed = ""
                                showImport = true
                            }
                        )
                    }
                }

                if (selected != null) {
                    item(key = "split") {
                        SplitTunnelPill(
                            config = splitConfig,
                            onClick = { showSplitTunnel = true },
                        )
                    }
                    item(key = "profiles_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.profiles_title),
                                color = Ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = stringResource(R.string.profile_count, profiles.size),
                                color = InkMuted,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    items(profiles, key = { it.id }) { profile ->
                        ProfileRow(
                            profile = profile,
                            selected = profile.id == selected?.id,
                            onSelect = {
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
                            onRename = { renameTarget = profile },
                            onDelete = {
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
                            }
                        )
                    }
                    item(key = "logs") {
                        LogsCard(logs.takeLast(5))
                    }
                    item(key = "details") {
                        ConnectionDetailsCard(selected)
                    }
                }

                item(key = "footer") {
                    FooterNote()
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp),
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

        if (showSettings) {
            SettingsPanel(onDismiss = { showSettings = false })
        }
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

private fun Modifier.backdrop(): Modifier = drawBehind {
    drawRect(
        Brush.verticalGradient(
            listOf(Color(0xFFF2F6FF), Color(0xFFF8F9FF), Color(0xFFEDF3FF))
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFDCE7FF), Color.Transparent),
            center = Offset(size.width, 0f),
            radius = size.width * 0.95f,
        ),
        radius = size.width * 0.95f,
        center = Offset(size.width, 0f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFE8E0FF), Color.Transparent),
            center = Offset(-size.width * 0.12f, size.height * 0.30f),
            radius = size.width * 0.75f,
        ),
        radius = size.width * 0.75f,
        center = Offset(-size.width * 0.12f, size.height * 0.30f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFDDE8FF), Color.Transparent),
            center = Offset(size.width * 0.62f, size.height),
            radius = size.width * 0.9f,
        ),
        radius = size.width * 0.9f,
        center = Offset(size.width * 0.62f, size.height),
    )
    drawCircle(
        color = Color(0x144C7DFF),
        radius = 190.dp.toPx(),
        center = Offset(size.width * 0.92f, size.height * 0.10f),
        style = Stroke(width = 1.dp.toPx()),
    )
    drawCircle(
        color = Color(0x0C4C7DFF),
        radius = 260.dp.toPx(),
        center = Offset(size.width * 0.92f, size.height * 0.10f),
        style = Stroke(width = 1.dp.toPx()),
    )
    drawCircle(
        color = Color(0x124C7DFF),
        radius = 120.dp.toPx(),
        center = Offset(size.width * 0.04f, size.height * 0.58f),
        style = Stroke(width = 1.dp.toPx()),
    )
}

@Composable
private fun AppHeader(onAdd: () -> Unit, onSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(14.dp),
                    ambientColor = Color(0x554C7DFF),
                    spotColor = Color(0x554C7DFF),
                )
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0B1028)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.brand_logo),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(11.dp))
        Column {
            Text(
                text = "tsubasa",
                color = Ink,
                fontSize = 21.sp,
                lineHeight = 23.sp,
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
        IconButton(onClick = onSettings, modifier = Modifier.size(40.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = "设置",
                tint = InkMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(2.dp))
        // A single clipped action: no nested circular Surface/shadow, which
        // used to leave a square-ish halo around the old plus button.
        Box(
            modifier = Modifier
                .shadow(
                    elevation = 6.dp,
                    shape = RoundedCornerShape(16.dp),
                    ambientColor = Color(0x334C7DFF),
                    spotColor = Color(0x334C7DFF),
                )
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Accent, AccentAlt)))
                .clickable(role = Role.Button, onClick = onAdd)
                .padding(horizontal = 14.dp, vertical = 10.dp)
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
    onPower: () -> Unit,
) {
    val connected = state is VpnState.Connected && state.profileId == profile.id
    val connecting = state is VpnState.Connecting && state.profileId == profile.id
    val active = state is VpnState.Connected || state is VpnState.Connecting
    val statusText: String
    val statusColor: Color
    when {
        connected -> {
            statusText = stringResource(R.string.status_connected)
            statusColor = Positive
        }
        connecting -> {
            statusText = stringResource(R.string.status_connecting)
            statusColor = Accent
        }
        state is VpnState.Error -> {
            statusText = stringResource(R.string.status_error)
            statusColor = Danger
        }
        state is VpnState.Connected -> {
            statusText = stringResource(R.string.status_connected_other)
            statusColor = Positive
        }
        else -> {
            statusText = stringResource(R.string.status_disconnected)
            statusColor = InkMuted
        }
    }
    val statusBg = when {
        connected || state is VpnState.Connected -> Color(0xFFEAF5F1)
        connecting -> SoftAccent
        state is VpnState.Error -> Color(0xFFFFF0F2)
        else -> SoftSurface
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = PanelShape,
                ambientColor = Color(0x1A2A3A63),
                spotColor = Color(0x1F2A3A63),
            )
            .clip(PanelShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFF9FBFF),
                        Color(0xFFF1F5FF),
                    )
                )
            )
            .border(1.dp, CardBorder, PanelShape)
    ) {
        Column(Modifier.padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.current_profile),
                    color = InkMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(statusBg)
                        .border(1.dp, SoftBorder, RoundedCornerShape(99.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(13.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        color = Ink,
                        fontSize = 25.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = profile.servers.firstOrNull().orEmpty(),
                        color = InkMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(11.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (profile.fec) {
                            FeatureChip(
                                stringResource(R.string.feature_fec, profile.fecGen)
                            )
                        } else {
                            FeatureChip(stringResource(R.string.feature_plain))
                        }
                        FeatureChip(stringResource(R.string.feature_paths, profile.paths))
                        if (profile.obfs) FeatureChip(stringResource(R.string.feature_obfs))
                    }
                }
                Spacer(Modifier.width(10.dp))
                PowerButton(
                    connectedOrActive = active,
                    connecting = connecting,
                    onClick = onPower,
                )
            }
        }
    }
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
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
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
                    .background(Color(0xFF0B1028)),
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

@Composable
private fun ProfileRow(
    profile: TunnelProfile,
    selected: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (selected) 4.dp else 1.dp,
                shape = shape,
                ambientColor = Color(0x122A3A63),
                spotColor = Color(0x162A3A63),
            )
            .clip(shape)
            .background(CardSurface)
            .border(
                1.dp,
                if (selected) Accent.copy(alpha = 0.55f) else CardBorder,
                shape,
            )
            .clickable(role = Role.RadioButton, onClick = onSelect),
    ) {
        Row(
            modifier = Modifier.padding(start = 13.dp, end = 3.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) {
                            Brush.linearGradient(listOf(Accent, AccentAlt))
                        } else {
                            Brush.linearGradient(listOf(SoftAccent, SoftAccent))
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = profile.name.take(1).uppercase(),
                    color = if (selected) Color.White else Color(0xFF3958A8),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    color = Ink,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = profile.servers.firstOrNull().orEmpty(),
                    color = InkMuted,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = profile.connectSummary,
                    color = InkMuted,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                )
            }
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onRename, modifier = Modifier.size(36.dp)) {
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(CircleShape)
                        .background(SoftSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(R.string.edit_profile, profile.name),
                        tint = Accent,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(CircleShape)
                        .background(SoftSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.delete_profile, profile.name),
                        tint = Danger,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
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
    val obfs = if (profile.obfs) {
        stringResource(R.string.details_obfs_on, profile.obfsPrefix)
    } else {
        stringResource(R.string.details_obfs_off)
    }
    val mtu = stringResource(R.string.details_mtu_value, profile.tunMtu, profile.wireMtu)
    val dns = if (profile.dns.isEmpty()) "—" else profile.dns.joinToString(" · ")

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
        }
    }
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
        containerColor = Color.White,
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
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 2.dp,
                shape = shape,
                ambientColor = Color(0x122A3A63),
                spotColor = Color(0x142A3A63),
            )
            .clip(shape)
            .background(CardSurface)
            .border(1.dp, CardBorder, shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(27.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(SoftAccent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_apps),
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Text(
                text = stringResource(R.string.split_tunnel_pill, summary),
                color = InkSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = InkMuted,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

private data class AppEntry(val packageName: String, val label: String)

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
        AppEntry(pkg, label)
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
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }

    val filtered = remember(apps, query) {
        val list = apps.orEmpty()
        val q = query.trim().lowercase()
        if (q.isEmpty()) list else list.filter {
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
        containerColor = Color.White,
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
                    Spacer(Modifier.height(6.dp))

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
                                                    color = Color(0xFF3958A8),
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
        color = Color(0xFFF7F9FE),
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
        color = Color(0xFFFFF4F4),
        border = BorderStroke(1.dp, Color(0xFFFFD6D6)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "上次崩溃",
                    color = Color(0xFF9B1C1C),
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
private fun SettingsPanel(onDismiss: () -> Unit) {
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
    val appNewer = update?.let {
        UpdateChecker.isNewerVersion(it.coreVersion, BuildConfig.CORE_VERSION) ||
            it.versionCode > BuildConfig.VERSION_CODE
    } ?: false

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = Color(0xFFF7F9FE),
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
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("关闭")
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
                            color = if (officialNewer) Accent else Color(0xFF15803D),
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
                    color = Color(0xFFF0F7FF),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, Color(0xFFCFE2FF)),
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
