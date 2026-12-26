package com.tsubasa.android.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tsubasa.android.MainActivity
import com.tsubasa.android.R
import com.tsubasa.android.data.AppSettings
import com.tsubasa.android.data.ProfileStore
import com.tsubasa.android.data.SplitTunnelMode
import com.tsubasa.android.data.SplitTunnelStore
import com.tsubasa.android.data.TunnelProfile
import com.tsubasa.android.engine.Engine
import com.tsubasa.android.engine.Events
import com.tsubasa.android.engine.Protector
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Android VPN service around the tsubasa TUN client.
 *
 * The service owns VpnService.Builder/routing, resolves server host names
 * before the VPN comes up, protects every tsubasa wire socket through the
 * Protector callback, and hands the TUN fd to the Go engine.
 */
class TsubasaVpnService : VpnService() {
    companion object {
        private const val CHANNEL_ID = "tsubasa_vpn"
        private const val NOTIFICATION_ID = 31029
        const val ACTION_CONNECT = "com.tsubasa.android.action.CONNECT"
        const val ACTION_SWITCH = "com.tsubasa.android.action.SWITCH"
        const val ACTION_DISCONNECT = "com.tsubasa.android.action.DISCONNECT"
        const val EXTRA_PROFILE_ID = "profile_id"

        fun connect(context: Context, profileId: String) {
            val intent = Intent(context, TsubasaVpnService::class.java)
                .setAction(ACTION_CONNECT)
                .putExtra(EXTRA_PROFILE_ID, profileId)
            ContextCompat.startForegroundService(context, intent)
        }

        fun switchTo(context: Context, profileId: String) {
            val intent = Intent(context, TsubasaVpnService::class.java)
                .setAction(ACTION_SWITCH)
                .putExtra(EXTRA_PROFILE_ID, profileId)
            ContextCompat.startForegroundService(context, intent)
        }

        fun disconnect(context: Context) {
            val intent = Intent(context, TsubasaVpnService::class.java)
                .setAction(ACTION_DISCONNECT)
            context.startService(intent)
        }
    }

    private val sessionIds = AtomicInteger(0)
    @Volatile private var activeSessionId = 0
    @Volatile private var stopping = false
    private var worker: Thread? = null
    private var connectingThread: Thread? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var activeProfileId: String? = null
    @Volatile private var retryAttempts = 0
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val trackedPhysicalNetworks = ConcurrentHashMap.newKeySet<Network>()
    private var networkCallbackRegisteredAt = 0L
    private var lastNetworkReconnectAt = 0L
    private var networkReconnectRunnable: Runnable? = null
    private var statsRunnable: Runnable? = null
    private var lastStatsBytes: Long? = null
    private var lastStatsUpBytes: Long? = null
    private var lastStatsAt = 0L

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.app_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        registerNetworkMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_CONNECT -> {
                val id = intent.getStringExtra(EXTRA_PROFILE_ID)
                if (id.isNullOrBlank()) {
                    finishWithError("缺少线路 ID")
                } else {
                    retryAttempts = 0
                    connectProfile(id)
                }
            }
            ACTION_SWITCH -> {
                val id = intent.getStringExtra(EXTRA_PROFILE_ID)
                if (id.isNullOrBlank()) {
                    finishWithError("缺少线路 ID")
                } else {
                    switchProfile(id)
                }
            }
            ACTION_DISCONNECT -> disconnectNow()
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        disconnectNow()
        super.onRevoke()
    }

    override fun onDestroy() {
        unregisterNetworkMonitor()
        stopStatsUpdates()
        if (!stopping) {
            stopping = true
            activeProfileId = null
            activeSessionId = sessionIds.incrementAndGet()
            runCatching { Engine.stop() }
            VpnStatus.setDisconnected()
        }
        super.onDestroy()
    }

    private fun registerNetworkMonitor() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return
                trackedPhysicalNetworks.add(network)
                scheduleNetworkReconnect()
            }

            override fun onLost(network: Network) {
                if (trackedPhysicalNetworks.remove(network)) {
                    scheduleNetworkReconnect()
                }
            }
        }
        networkCallbackRegisteredAt = SystemClock.elapsedRealtime()
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
        }
    }

    private fun unregisterNetworkMonitor() {
        networkCallback?.let { callback ->
            runCatching {
                getSystemService(ConnectivityManager::class.java)
                    ?.unregisterNetworkCallback(callback)
            }
        }
        networkCallback = null
        networkReconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        networkReconnectRunnable = null
    }

    private fun scheduleNetworkReconnect() {
        if (stopping || activeProfileId == null) return
        if (VpnStatus.state.value !is VpnState.Connected) return
        val now = SystemClock.elapsedRealtime()
        if (now - networkCallbackRegisteredAt < 2500) return
        if (now - lastNetworkReconnectAt < 3000) return
        networkReconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (stopping || activeProfileId == null) return@Runnable
            if (VpnStatus.state.value !is VpnState.Connected) return@Runnable
            val profileId = activeProfileId ?: return@Runnable
            lastNetworkReconnectAt = SystemClock.elapsedRealtime()
            VpnStatus.addLog("检测到网络切换，自动重连当前线路")
            switchProfile(profileId)
        }
        networkReconnectRunnable = runnable
        mainHandler.postDelayed(runnable, 1500)
    }

    private fun connectProfile(profileId: String) {
        if (activeSessionId != 0 && !stopping) return
        stopping = false
        activeProfileId = profileId
        val session = sessionIds.incrementAndGet()
        activeSessionId = session
        startConnectSession(profileId, session)
    }

    /**
     * Starts a new connection. The caller must already have assigned [session]
     * to activeSessionId; this is shared by normal connect and node switch.
     */
    private fun startConnectSession(profileId: String, session: Int) {
        activeProfileId = profileId
        VpnStatus.setConnecting(profileId)
        // Must be called promptly after startForegroundService, even if the
        // profile lookup below fails.
        startVpnForeground(getString(R.string.notification_connecting, profileId))
        val profile = ProfileStore.find(profileId)
        if (profile == null) {
            finishWithError("找不到这条线路")
            return
        }
        VpnStatus.addLog("准备连接 ${profile.name}")
        updateNotification(getString(R.string.notification_connecting, profile.name))

        connectingThread = Thread({
            try {
                val endpoints = resolveEndpoints(profile)
                mainHandler.post {
                    if (!stopping && activeSessionId == session) {
                        establishAndStart(session, profile, endpoints)
                    }
                }
            } catch (t: Throwable) {
                mainHandler.post {
                    if (activeSessionId == session) {
                        finishWithError(t.message ?: "解析服务器地址失败")
                    }
                }
            }
        }, "tsubasa-connect").apply { start() }
    }

    /**
     * Switches the active tunnel to another profile without tearing down the
     * VpnService. The old engine is stopped first; the new engine starts only
     * after the old worker has returned, because Engine.Start is process-wide.
     */
    private fun switchProfile(profileId: String) {
        stopStatsUpdates()
        activeProfileId = profileId
        retryAttempts = 0
        if (activeSessionId == 0 && worker == null && connectingThread == null) {
            connectingThread = null
            stopping = false
            val session = sessionIds.incrementAndGet()
            activeSessionId = session
            startConnectSession(profileId, session)
            return
        }

        val generation = sessionIds.incrementAndGet()
        activeSessionId = generation
        stopping = false
        VpnStatus.setConnecting(profileId)
        ProfileStore.find(profileId)?.let { profile ->
            VpnStatus.addLog("切换线路：${profile.name}")
            startVpnForeground(getString(R.string.notification_connecting, profile.name))
        }

        val oldWorker = worker
        val oldConnecting = connectingThread
        connectingThread = null
        runCatching { oldConnecting?.interrupt() }
        runCatching { Engine.stop() }

        Thread({
            try {
                oldWorker?.join(8000)
            } catch (_: InterruptedException) {
            }
            mainHandler.post {
                if (stopping || activeSessionId != generation) return@post
                worker = null
                startConnectSession(profileId, generation)
            }
        }, "tsubasa-switch").start()
    }

    /** Runs on the main thread: VpnService.Builder is small and purely local. */
    private fun establishAndStart(
        session: Int,
        profile: TunnelProfile,
        endpoints: List<String>,
    ) {
        if (stopping || activeSessionId != session) return
        val pfd = try {
            val builder = Builder()
                .setSession("Tsubasa")
                .setMtu(profile.tunMtu)
                .setBlocking(false)
            addCidrAddress(builder, profile.tunAddr)
            builder.addRoute("0.0.0.0", 0)
            if (profile.tunAddr6.isNotBlank()) {
                addCidrAddress(builder, profile.tunAddr6)
                builder.addRoute("::", 0)
            }
            profile.dns.forEach { dns ->
                runCatching { builder.addDnsServer(dns) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }
            applySplitTunnel(builder)?.let { message ->
                finishWithError(message)
                return
            }
            builder.establish()
        } catch (t: Throwable) {
            null
        }
        if (pfd == null) {
            finishWithError("建立 VPN/TUN 失败，请检查 VPN 权限和 tunAddr 配置")
            return
        }
        val tunFd = pfd.detachFd()
        val configJson = engineConfig(profile, endpoints).toString()

        val protector = object : Protector {
            override fun protect(fd: Long): Boolean = this@TsubasaVpnService.protect(fd.toInt())
        }
        val events = object : Events {
            override fun onLog(line: String) {
                VpnStatus.addLog(line)
            }

            override fun onState(state: String) {
                if (session != activeSessionId || stopping) return
                if (state == "connected") {
                    retryAttempts = 0
                    mainHandler.post {
                        if (session == activeSessionId && !stopping) {
                            VpnStatus.setConnected(profile.id)
                            VpnStatus.addLog("已连接 ${profile.name}")
                            updateNotification(getString(R.string.notification_connected, profile.name))
                            startStatsUpdates()
                        }
                    }
                }
            }
        }

        worker = Thread({
            var errorMessage: String? = null
            try {
                Engine.start(configJson, tunFd.toLong(), protector, events)
            } catch (t: Throwable) {
                errorMessage = t.message ?: "tsubasa 引擎异常"
            }
            mainHandler.post {
                finishEngine(session, errorMessage)
            }
        }, "tsubasa-engine").apply { start() }
    }

    /**
     * Applies the global per-app routing preference. Returns an error message
     * when an allow-list cannot be applied safely; null means success.
     */
    private fun applySplitTunnel(builder: Builder): String? {
        val config = SplitTunnelStore.config.value
        when (config.mode) {
            SplitTunnelMode.ALL -> return null
            SplitTunnelMode.ONLY_SELECTED -> {
                if (config.packages.isEmpty()) return "分应用代理还没有选择应用"
                var applied = 0
                config.packages.forEach { pkg ->
                    runCatching {
                        builder.addAllowedApplication(pkg)
                        applied++
                    }
                }
                if (applied == 0) {
                    return "分应用代理选中的应用已全部卸载，请重新选择"
                }
            }
            SplitTunnelMode.EXCLUDE_SELECTED -> {
                config.packages.forEach { pkg ->
                    runCatching { builder.addDisallowedApplication(pkg) }
                }
            }
        }
        return null
    }

    private fun engineConfig(profile: TunnelProfile, endpoints: List<String>): JSONObject =
        JSONObject().apply {
            put("name", profile.name)
            put("servers", JSONArray(endpoints))
            put("password", profile.password)
            put("fec", profile.fec)
            put("fecGen", profile.fecGen)
            put("fecMin", profile.fecMin)
            put("fecTarget", profile.fecTarget)
            put("harq", profile.harq)
            put("paths", profile.paths)
            put("obfs", profile.obfs)
            put("obfsPrefix", profile.obfsPrefix)
            put("look", profile.look)
            put("lookName", profile.lookName)
            put("transport", profile.transport)
            put("wireMtu", profile.wireMtu)
            put("reorder", profile.reorder)
            put("keepaliveSeconds", profile.keepaliveSeconds)
            put("hopSeconds", profile.hopSeconds)
            put("tunMtu", profile.tunMtu)
            put("tunAddr", profile.tunAddr)
            put("tunAddr6", profile.tunAddr6)
            put("blockIPv6", profile.blockIPv6)
            put("calibrate", profile.calibrate)
            put("pmtu", profile.pmtu)
        }

    private fun resolveEndpoints(profile: TunnelProfile): List<String> {
        val result = LinkedHashSet<String>()
        for (server in profile.servers) {
            val colon = server.lastIndexOf(':')
            require(colon > 0) { "服务器地址格式不对：$server" }
            val host = server.substring(0, colon).trim('[', ']')
            val port = server.substring(colon + 1).toIntOrNull()
                ?: throw IllegalArgumentException("服务器端口无效：$server")
            val all = InetAddress.getAllByName(host)
            val selected = all.filterIsInstance<Inet4Address>().ifEmpty { all.toList() }
            for (address in selected) {
                val literal = address.hostAddress ?: continue
                if (address is Inet6Address) {
                    result.add("[$literal]:$port")
                } else {
                    result.add("$literal:$port")
                }
            }
        }
        require(result.isNotEmpty()) { "没有解析到可用的服务器地址" }
        return result.toList()
    }

    private fun addCidrAddress(builder: Builder, cidr: String) {
        val slash = cidr.indexOf('/')
        require(slash > 0) { "地址不是 CIDR：$cidr" }
        val address = InetAddress.getByName(cidr.substring(0, slash))
        val prefix = cidr.substring(slash + 1).toInt()
        builder.addAddress(address, prefix)
    }

    private fun startVpnForeground(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, TsubasaVpnService::class.java).setAction(ACTION_DISCONNECT)
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(openPending)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.disconnect), stopPending)
            .build()
    }

    private fun startStatsUpdates() {
        stopStatsUpdates()
        lastStatsBytes = null
        lastStatsUpBytes = null
        lastStatsAt = 0L
        val runnable = object : Runnable {
            override fun run() {
                if (stopping || VpnStatus.state.value !is VpnState.Connected) return
                val raw = runCatching { Engine.stats() }.getOrNull()
                val parsed = raw?.takeIf { it.isNotBlank() }?.let(EngineStats::fromJson)
                if (parsed != null) {
                    var rate: Long? = null
                    var upRate: Long? = null
                    val down = parsed.bytesDown
                    val up = parsed.bytesUp
                    val now = SystemClock.elapsedRealtime()
                    val seconds = if (lastStatsAt > 0) (now - lastStatsAt) / 1000.0 else 0.0
                    if (down != null) {
                        val previous = lastStatsBytes
                        if (previous != null && seconds > 0) {
                            rate = ((down - previous).coerceAtLeast(0) / seconds).toLong()
                        }
                        lastStatsBytes = down
                    }
                    if (up != null) {
                        val previous = lastStatsUpBytes
                        if (previous != null && seconds > 0) {
                            upRate = ((up - previous).coerceAtLeast(0) / seconds).toLong()
                        }
                        lastStatsUpBytes = up
                    }
                    lastStatsAt = now
                    val snapshot = parsed.copy(downRateBps = rate, upRateBps = upRate)
                    VpnStatus.updateStats(snapshot)
                    val name = activeProfileId?.let { ProfileStore.find(it)?.name } ?: "Tsubasa"
                    val detail = buildString {
                        append(name)
                        snapshot.latencyMs?.let { append(" · ${it}ms") }
                        rate?.let { append(" · ↓ ${formatRate(it)}") }
                    }
                    updateNotification(getString(R.string.notification_connected, detail))
                }
                mainHandler.postDelayed(this, statsIntervalMs())
            }
        }
        statsRunnable = runnable
        mainHandler.postDelayed(runnable, 2000)
    }

    private fun stopStatsUpdates() {
        statsRunnable?.let { mainHandler.removeCallbacks(it) }
        statsRunnable = null
    }

    private fun statsIntervalMs(): Long {
        val interactive = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        return if (AppSettings.powerSaving.value && !interactive) 10_000L else 2_000L
    }

    private fun formatRate(bytesPerSecond: Long): String = when {
        bytesPerSecond >= 1024L * 1024L ->
            String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSecond / 1024.0 / 1024.0)
        bytesPerSecond >= 1024L ->
            String.format(java.util.Locale.US, "%.0f KB/s", bytesPerSecond / 1024.0)
        else -> "$bytesPerSecond B/s"
    }

    private fun finishWithError(message: String) {
        stopStatsUpdates()
        stopping = true
        activeProfileId = null
        activeSessionId = sessionIds.incrementAndGet()
        VpnStatus.setError(message)
        runCatching { Engine.stop() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun finishEngine(session: Int, errorMessage: String?) {
        if (session != activeSessionId) return
        stopStatsUpdates()
        activeSessionId = 0
        worker = null
        if (!stopping && errorMessage != null) {
            val retryingProfile = activeProfileId
            if (retryingProfile != null && retryAttempts < 2) {
                retryAttempts += 1
                VpnStatus.setConnecting(retryingProfile)
                VpnStatus.addLog("连接中断，准备第 ${retryAttempts} 次自动重连")
                ProfileStore.find(retryingProfile)?.let { profile ->
                    updateNotification(
                        getString(R.string.notification_connecting, profile.name)
                    )
                }
                val retryDelayMs = 1500L * retryAttempts
                mainHandler.postDelayed({
                    if (!stopping &&
                        activeProfileId == retryingProfile &&
                        activeSessionId == 0
                    ) {
                        connectProfile(retryingProfile)
                    }
                }, retryDelayMs)
                return
            }
        }
        activeProfileId = null
        if (stopping) {
            VpnStatus.setDisconnected()
        } else if (errorMessage != null) {
            VpnStatus.setError(errorMessage)
        } else {
            VpnStatus.setDisconnected()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun disconnectNow() {
        if (stopping) return
        stopStatsUpdates()
        stopping = true
        activeProfileId = null
        activeSessionId = sessionIds.incrementAndGet()
        connectingThread?.interrupt()
        runCatching { Engine.stop() }
        VpnStatus.setDisconnected()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
