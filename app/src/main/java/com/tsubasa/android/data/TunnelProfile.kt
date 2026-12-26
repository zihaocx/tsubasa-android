package com.tsubasa.android.data

import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * A self-contained VPN profile imported from a tsubasa:// link.
 *
 * Keep this schema in sync with server/install.sh. Passwords are bearer
 * credentials: the JSON is stored in app-private SharedPreferences and must
 * never be logged or exported with the profile.
 */
data class TunnelProfile(
    val id: String,
    val name: String,
    val servers: List<String>,
    val password: String,
    val fec: Boolean,
    val fecGen: Int,
    val fecMin: Int,
    val fecTarget: Double,
    val harq: Boolean,
    val paths: Int,
    val obfs: Boolean,
    val obfsPrefix: String,
    val transport: String,
    val wireMtu: Int,
    val tunMtu: Int,
    val tunAddr: String,
    val tunAddr6: String,
    val dns: List<String>,
    val blockIPv6: Boolean,
    val calibrate: Boolean,
    val pmtu: Boolean,
    val reorder: Boolean,
    val keepaliveSeconds: Int,
    val hopSeconds: Int,
    val serverCore: String = "",
    val look: String = "",
    val lookName: String = "",
    val serverPorts: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("v", 1)
        put("id", id)
        put("name", name)
        put("servers", JSONArray(servers))
        put("password", password)
        put("fec", fec)
        put("fecGen", fecGen)
        put("fecMin", fecMin)
        put("fecTarget", fecTarget)
        put("harq", harq)
        put("paths", paths)
        put("obfs", obfs)
        put("obfsPrefix", obfsPrefix)
        put("transport", transport)
        put("wireMtu", wireMtu)
        put("tunMtu", tunMtu)
        put("tunAddr", tunAddr)
        put("tunAddr6", tunAddr6)
        put("dns", JSONArray(dns))
        put("blockIPv6", blockIPv6)
        put("calibrate", calibrate)
        put("pmtu", pmtu)
        put("reorder", reorder)
        put("keepaliveSeconds", keepaliveSeconds)
        put("hopSeconds", hopSeconds)
        if (serverCore.isNotBlank()) put("serverCore", serverCore)
        if (look.isNotBlank()) put("look", look)
        if (lookName.isNotBlank()) put("lookName", lookName)
        if (serverPorts > 0) put("serverPorts", serverPorts)
    }

    companion object {
        fun fromJson(obj: JSONObject): TunnelProfile {
            val servers = obj.optJSONArray("servers")?.let { array ->
                (0 until array.length()).map { array.getString(it) }
            }.orEmpty()
            val dns = obj.optJSONArray("dns")?.let { array ->
                (0 until array.length()).map { array.getString(it) }
            } ?: listOf("1.1.1.1")
            val transport = obj.optString("transport", "udp")
            require(transport == "udp") { "Android 客户端第一版仅支持 UDP transport" }
            val look = obj.optString("look", "").trim()
            var lookName = obj.optString("lookName", "").trim()
            if (look == "quic" && lookName.isBlank()) {
                // Older server link generators wrote look=quic without lookName.
                // Importing should still work; the user can edit this in profile settings.
                lookName = "www.cloudflare.com"
            }
            val profile = TunnelProfile(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                name = obj.optString("name", "Tsubasa").ifBlank { "Tsubasa" },
                servers = servers,
                password = obj.optString("password"),
                fec = obj.optBoolean("fec", true),
                fecGen = obj.optInt("fecGen", 16),
                fecMin = obj.optInt("fecMin", 0),
                fecTarget = obj.optDouble("fecTarget", 0.001),
                harq = obj.optBoolean("harq", true),
                paths = obj.optInt("paths", 4),
                obfs = obj.optBoolean("obfs", false),
                obfsPrefix = obj.optString("obfsPrefix", "none").ifBlank { "none" },
                transport = transport,
                wireMtu = obj.optInt("wireMtu", 1452),
                tunMtu = obj.optInt("tunMtu", 1380),
                tunAddr = obj.optString("tunAddr", "10.9.0.2/24"),
                tunAddr6 = obj.optString("tunAddr6", "fd09::2/64"),
                dns = dns,
                blockIPv6 = obj.optBoolean("blockIPv6", true),
                calibrate = obj.optBoolean("calibrate", true),
                pmtu = obj.optBoolean("pmtu", true),
                reorder = obj.optBoolean("reorder", true),
                keepaliveSeconds = obj.optInt("keepaliveSeconds", 15),
                hopSeconds = obj.optInt("hopSeconds", 0),
                serverCore = obj.optString("serverCore", "").trim(),
                look = look,
                lookName = lookName,
                serverPorts = obj.optInt("serverPorts", 0),
            )
            profile.validate()
            return profile
        }

        fun parseLink(raw: String): TunnelProfile {
            val text = raw.trim()
            require(text.isNotEmpty()) { "链接为空" }

            val payload = if (text.startsWith("tsubasa://")) {
                val uri = Uri.parse(text)
                require(uri.host == "import") { "链接 host 必须是 import" }
                val segments = uri.pathSegments
                when {
                    segments.size >= 2 && segments[0] == "v1" -> segments[1]
                    !uri.getQueryParameter("d").isNullOrBlank() -> uri.getQueryParameter("d")!!
                    !uri.getQueryParameter("data").isNullOrBlank() -> uri.getQueryParameter("data")!!
                    else -> throw IllegalArgumentException("链接里没有 v1 配置数据")
                }
            } else {
                // Also accept the bare base64 payload for manual pasting.
                text
            }

            val padding = (4 - payload.length % 4) % 4
            val bytes = Base64.decode(
                payload + "=".repeat(padding),
                Base64.URL_SAFE or Base64.NO_WRAP,
            )
            val json = String(bytes, StandardCharsets.UTF_8)
            val obj = JSONObject(json)
            val version = obj.optInt("v", 1)
            require(version == 1) { "不支持的链接版本：$version" }
            return fromJson(obj)
        }
    }

    fun validate() {
        require(name.length in 1..80) { "线路名称长度不对" }
        require(password.isNotEmpty()) { "链接缺少密码" }
        require(servers.isNotEmpty()) { "链接里没有服务器地址" }
        for (server in servers) {
            val colon = server.lastIndexOf(':')
            require(colon > 0 && colon < server.length - 1) { "服务器地址格式应为 host:port" }
            val port = server.substring(colon + 1).toIntOrNull()
            require(port != null && port in 1..65535) { "服务器端口无效" }
        }
        require(fecGen in 0..255) { "fecGen 超出范围" }
        require(fecMin in 0..fecGen) { "fecMin 超出范围" }
        require(fecTarget.isFinite() && fecTarget >= 0.0 && fecTarget < 1.0) { "fecTarget 超出范围" }
        require(paths in 1..16) { "paths 须在 1..16" }
        require(wireMtu in 576..9000) { "wireMtu 超出范围" }
        require(tunMtu in 576..9000) { "tunMtu 超出范围" }
        require(tunAddr.contains('/')) { "tunAddr 格式应为 CIDR" }
        require(obfsPrefix in listOf("none", "tls")) { "obfsPrefix 只支持 none 或 tls" }
        require(keepaliveSeconds in 1..3600) { "keepaliveSeconds 超出范围" }
        require(hopSeconds in 0..86400) { "hopSeconds 超出范围" }
        require(dns.size <= 4) { "DNS 最多 4 个" }
        require(serverPorts in 0..64) { "serverPorts 须在 0..64" }
        require(look.isEmpty() || look == "quic") { "look 只支持 quic 或留空" }
        if (look == "quic") {
            require(!obfs) { "QUIC 伪装与混淆不能同时开启" }
            require(lookName.isNotBlank()) { "QUIC 伪装需要填写 look 域名" }
        }
    }

    val connectSummary: String
        get() = buildString {
            append(if (fec) "FEC" else "无 FEC")
            append(" · ")
            append(paths).append(" 路")
            if (obfs) append(" · 混淆")
            if (look == "quic") append(" · QUIC")
        }

}
