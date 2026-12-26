#!/usr/bin/env bash
# tsubasa VPS one-click installer / link generator
#
# Tested target: Debian/Ubuntu VPS with systemd as root.
# Usage:
#   sudo bash install.sh [--host IP_OR_DOMAIN] [--port 15300]
#                        [--port-hop 1..64 | --no-port-hop]
#                        [--name NAME] [--paths 1..16] [--fec|--no-fec]
#                        [--obfs|--no-obfs] [--password PW]
#                        [--look quic --look-site HOST:PORT | --no-look]
#                        [--multi | --no-multi]
#                        [--new-password] [--wire-mtu 1452] [--tun-mtu 1380]
#                        [--show-link] [--uninstall]
#
# In an interactive terminal the script asks for the node UDP port, the
# parallel path count, and whether to enable port hopping (default off; when
# enabled, choose 1-64 consecutive server ports). Pass --port,
# --port-hop N / --no-port-hop and --paths N for non-interactive installs.
#
# The script downloads a pinned tsubasa release, verifies its SHA-256,
# installs a systemd service, enables IP forwarding/NAT through tsubasa-tun's
# -gateway mode, opens the UDP port(s) on common firewalls, and prints a
# tsubasa://import/v1/<base64url> link for the Android app.
set -euo pipefail

VERSION="312.25"
PORT="15300"
HOST=""
NAME=""
PASSWORD=""
NEW_PASSWORD=0
FEC=1
OBFS=1
LOOK=""
LOOK_SITE=""
LOOK_EXPLICIT=0
MULTI=0
PATHS="4"
PATHS_EXPLICIT=0
HOP=0
HOP_PORTS="8"
PORT_EXPLICIT=0
HOP_EXPLICIT=0
WIRE_MTU="1452"
TUN_MTU="1380"
SHOW_LINK_ONLY=0
UNINSTALL=0
SERVER_TUN_IP="10.9.0.1"
CLIENT_TUN_IP="10.9.0.2"
PREFIX="10.9.0"
TUN_ADDR="${SERVER_TUN_IP}/24"
TUN_ADDR6="fd09::2/64"
DNS_JSON='["1.1.1.1"]'
BIN=/usr/local/bin/tsubasa-tun
CONF_DIR=/etc/tsubasa
ENV_FILE="$CONF_DIR/tun.env"
LINK_FILE="$CONF_DIR/client-link.txt"
SERVICE=tsubasa-tun.service
ARCHIVE_DIR=/opt/tsubasa

say()  { printf '\033[1;36m[tsubasa]\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33m[tsubasa]\033[0m %s\n' "$*" >&2; }
die()  { printf '\033[1;31m[tsubasa]\033[0m %s\n' "$*" >&2; exit 1; }

need_root() {
    [ "$(id -u)" -eq 0 ] || die "请用 root 或 sudo 运行：sudo bash $0"
}

install_deps() {
    local missing=0
    for cmd in curl tar sha256sum base64 systemctl python3 ip iptables modprobe; do
        command -v "$cmd" >/dev/null 2>&1 || missing=1
    done
    [ "$missing" -eq 0 ] && return 0
    say "安装基础依赖（curl / tar / coreutils / python3）"
    if command -v apt-get >/dev/null 2>&1; then
        DEBIAN_FRONTEND=noninteractive apt-get update -qq
        DEBIAN_FRONTEND=noninteractive apt-get install -y -qq curl ca-certificates tar coreutils python3 iproute2 iptables kmod
    elif command -v dnf >/dev/null 2>&1; then
        dnf install -y -q curl ca-certificates tar coreutils python3 iproute iptables kmod
    elif command -v yum >/dev/null 2>&1; then
        yum install -y -q curl ca-certificates tar coreutils python3 iproute iptables kmod
    else
        die "缺少依赖（curl、tar、sha256sum、base64、python3、systemctl、ip、iptables、modprobe），请先手动安装"
    fi
}

arch_name() {
    case "$(uname -m)" in
        x86_64|amd64) echo amd64 ;;
        aarch64|arm64) echo arm64 ;;
        *) die "不支持的 CPU 架构：$(uname -m)（支持 x86_64 / arm64）" ;;
    esac
}

parse_args() {
    while [ $# -gt 0 ]; do
        case "$1" in
            --host) HOST="${2:?--host 需要参数}"; shift 2 ;;
            --port) PORT="${2:?--port 需要参数}"; PORT_EXPLICIT=1; shift 2 ;;
            --port-hop) HOP=1; HOP_PORTS="${2:?--port-hop 需要参数}"; HOP_EXPLICIT=1; shift 2 ;;
            --no-port-hop) HOP=0; HOP_EXPLICIT=1; shift ;;
            --name) NAME="${2:?--name 需要参数}"; shift 2 ;;
            --password) PASSWORD="${2:?--password 需要参数}"; shift 2 ;;
            --paths) PATHS="${2:?--paths 需要参数}"; PATHS_EXPLICIT=1; shift 2 ;;
            --wire-mtu) WIRE_MTU="${2:?--wire-mtu 需要参数}"; shift 2 ;;
            --tun-mtu) TUN_MTU="${2:?--tun-mtu 需要参数}"; shift 2 ;;
            --fec) FEC=1; shift ;;
            --no-fec) FEC=0; shift ;;
            --obfs) OBFS=1; shift ;;
            --no-obfs) OBFS=0; shift ;;
            --look) LOOK="${2:?--look 需要参数}"; LOOK_EXPLICIT=1; shift 2 ;;
            --look-site) LOOK_SITE="${2:?--look-site 需要参数}"; LOOK_EXPLICIT=1; shift 2 ;;
            --no-look) LOOK=""; LOOK_SITE=""; LOOK_EXPLICIT=1; shift ;;
            --multi) MULTI=1; shift ;;
            --no-multi) MULTI=0; shift ;;
            --new-password) NEW_PASSWORD=1; shift ;;
            --show-link) SHOW_LINK_ONLY=1; shift ;;
            --uninstall) UNINSTALL=1; shift ;;
            -h|--help)
                sed -n '2,21p' "$0"; exit 0 ;;
            *) die "未知参数：$1（--help 查看用法）" ;;
        esac
    done
    case "$PORT" in
        ''|*[!0-9]*) die "端口必须是数字" ;;
    esac
    [ "$PORT" -ge 1 ] && [ "$PORT" -le 65535 ] || die "端口超出范围"
    case "$PATHS" in
        ''|*[!0-9]*) die "paths 必须是数字" ;;
    esac
    [ "$PATHS" -ge 1 ] && [ "$PATHS" -le 16 ] || die "paths 须在 1..16"
    case "$HOP_PORTS" in
        ''|*[!0-9]*) die "port-hop 必须是数字" ;;
    esac
    [ "$HOP_PORTS" -ge 1 ] && [ "$HOP_PORTS" -le 64 ] || die "port-hop 范围须为 1..64"
    if [ "$HOP" -eq 1 ]; then
        [ $((PORT + HOP_PORTS - 1)) -le 65535 ] || die "端口 ${PORT} + 跳跃范围 ${HOP_PORTS} 超过 65535"
    fi
    case "$WIRE_MTU" in ''|*[!0-9]*) die "wire-mtu 必须是数字" ;; esac
    case "$TUN_MTU" in ''|*[!0-9]*) die "tun-mtu 必须是数字" ;; esac
    [ "$WIRE_MTU" -ge 576 ] && [ "$WIRE_MTU" -le 9000 ] || die "wire-mtu 超出范围"
    [ "$TUN_MTU" -ge 576 ] && [ "$TUN_MTU" -le 9000 ] || die "tun-mtu 超出范围"
    [ "$TUN_MTU" -le "$WIRE_MTU" ] || die "tun-mtu 不应大于 wire-mtu"
    case "$LOOK" in
        ''|quic) ;;
        *) die "look 只支持 quic 或留空" ;;
    esac
    if [ "$LOOK" = "quic" ] && [ -z "$LOOK_SITE" ]; then
        LOOK_SITE="www.cloudflare.com:443"
    fi
}

prompt_paths() {
    if [ "$PATHS_EXPLICIT" -eq 1 ]; then
        return 0
    fi
    local answer number
    # The script itself is often read from stdin (`curl ... | sudo bash`), so
    # ask the controlling terminal rather than consuming the piped script.
    if ! { : </dev/tty; } 2>/dev/null; then
        say "未检测到交互终端，并行路径数使用默认值 ${PATHS}"
        return 0
    fi
    while :; do
        printf '\n[tsubasa] 请选择并行路径数（1-16，回车默认 %s）：' "$PATHS" >/dev/tty
        if ! IFS= read -r answer < /dev/tty; then
            printf '\n未收到输入，使用默认值 %s\n' "$PATHS" >/dev/tty
            return 0
        fi
        answer="${answer:-$PATHS}"
        case "$answer" in
            ''|*[!0-9]*) printf '请输入 1 到 16 之间的数字。\n' >/dev/tty; continue ;;
        esac
        if [ "${#answer}" -gt 2 ]; then
            printf '范围是 1 到 16。\n' >/dev/tty
            continue
        fi
        number=$((10#$answer))
        if [ "$number" -ge 1 ] && [ "$number" -le 16 ]; then
            PATHS="$number"
            say "并行路径数：${PATHS}"
            return 0
        fi
        printf '范围是 1 到 16。\n' >/dev/tty
    done
}

prompt_look() {
    if [ "$LOOK_EXPLICIT" -eq 1 ]; then
        if [ "$LOOK" = "quic" ]; then
            OBFS=0
            [ -n "$LOOK_SITE" ] || LOOK_SITE="www.cloudflare.com:443"
            say "QUIC 伪装已启用，伪装站点：${LOOK_SITE}"
        fi
        return 0
    fi
    if ! { : </dev/tty; } 2>/dev/null; then
        say "未检测到交互终端，QUIC 伪装默认关闭"
        return 0
    fi
    local answer site
    while :; do
        printf '\n[tsubasa] 是否启用 QUIC 伪装 look？[y/N]（默认不启用）：' >/dev/tty
        IFS= read -r answer < /dev/tty || { LOOK=""; break; }
        answer="${answer//[[:space:]]/}"
        case "${answer,,}" in
            ''|n|no|0|否) LOOK=""; break ;;
            y|yes|1|是)
                LOOK="quic"
                site="www.cloudflare.com:443"
                printf 'QUIC 伪装站点（HOST:PORT，回车默认 %s）：' "$site" >/dev/tty
                IFS= read -r answer < /dev/tty || answer=""
                answer="${answer//[[:space:]]/}"
                LOOK_SITE="${answer:-$site}"
                OBFS=0
                break
                ;;
            *) printf '请输入 y 或 n。\n' >/dev/tty ;;
        esac
    done
}

prompt_connection() {
    local answer number max_hop default_hop
    # Ask the controlling terminal, not stdin: with `curl ... | sudo bash`
    # stdin is the script itself.
    if ! { : </dev/tty; } 2>/dev/null; then
        [ "$PORT_EXPLICIT" -eq 0 ] && say "未检测到交互终端，节点端口使用默认值 ${PORT}"
        [ "$HOP_EXPLICIT" -eq 0 ] && say "未检测到交互终端，端口跳跃默认关闭"
        return 0
    fi

    if [ "$PORT_EXPLICIT" -eq 0 ]; then
        while :; do
            printf '\n[tsubasa] 请选择节点 UDP 端口（1-65535，回车默认 %s）：' "$PORT" >/dev/tty
            if ! IFS= read -r answer < /dev/tty; then
                printf '\n未收到输入，节点端口使用默认值 %s\n' "$PORT" >/dev/tty
                break
            fi
            answer="${answer//[[:space:]]/}"
            answer="${answer:-$PORT}"
            case "$answer" in
                ''|*[!0-9]*) printf '请输入 1 到 65535 之间的数字。\n' >/dev/tty; continue ;;
            esac
            if [ "${#answer}" -gt 5 ]; then
                printf '请输入 1 到 65535 之间的数字。\n' >/dev/tty
                continue
            fi
            number=$((10#$answer))
            if [ "$number" -lt 1 ] || [ "$number" -gt 65535 ]; then
                printf '请输入 1 到 65535 之间的数字。\n' >/dev/tty
                continue
            fi
            if [ "$HOP" -eq 1 ] && [ $((number + HOP_PORTS - 1)) -gt 65535 ]; then
                printf '该端口加上当前跳跃范围会超过 65535，请换一个端口。\n' >/dev/tty
                continue
            fi
            PORT="$number"
            break
        done
    fi

    if [ "$HOP_EXPLICIT" -eq 0 ]; then
        while :; do
            printf '\n[tsubasa] 是否启用端口跳跃？[y/N]（默认不启用，回车跳过）：' >/dev/tty
            if ! IFS= read -r answer < /dev/tty; then
                HOP=0
                break
            fi
            answer="${answer//[[:space:]]/}"
            case "${answer,,}" in
                ''|n|no|0|否) HOP=0; break ;;
                y|yes|1|是) HOP=1; break ;;
                *) printf '请输入 y 或 n。\n' >/dev/tty ;;
            esac
        done
        if [ "$HOP" -eq 1 ]; then
            while :; do
                max_hop=$((65536 - PORT))
                [ "$max_hop" -gt 64 ] && max_hop=64
                default_hop="$HOP_PORTS"
                [ "$default_hop" -gt "$max_hop" ] && default_hop="$max_hop"
                printf '\n[tsubasa] 端口跳跃范围（连续端口数，1-64，当前最多 %s，回车默认 %s）：' "$max_hop" "$default_hop" >/dev/tty
                if ! IFS= read -r answer < /dev/tty; then
                    HOP_PORTS="$default_hop"
                    break
                fi
                answer="${answer//[[:space:]]/}"
                answer="${answer:-$default_hop}"
                case "$answer" in
                    ''|*[!0-9]*) printf '请输入 1 到 %s 之间的数字。\n' "$max_hop" >/dev/tty; continue ;;
                esac
                if [ "${#answer}" -gt 2 ]; then
                    printf '请输入 1 到 %s 之间的数字。\n' "$max_hop" >/dev/tty
                    continue
                fi
                number=$((10#$answer))
                if [ "$number" -lt 1 ] || [ "$number" -gt 64 ] || [ "$number" -gt "$max_hop" ]; then
                    printf '请输入 1 到 %s 之间的数字。\n' "$max_hop" >/dev/tty
                    continue
                fi
                HOP_PORTS="$number"
                break
            done
        fi
    fi

    if [ "$HOP" -eq 1 ]; then
        say "节点端口：${PORT}，端口跳跃已启用，连续端口数 ${HOP_PORTS}（${PORT}-$((PORT + HOP_PORTS - 1))）"
    else
        say "节点端口：${PORT}，端口跳跃未启用"
    fi
}

load_existing() {
    local cli_password="$PASSWORD"
    if [ -f "$ENV_FILE" ]; then
        # shellcheck disable=SC1090
        . "$ENV_FILE"
        if [ -n "$cli_password" ]; then
            PASSWORD="$cli_password"
        fi
    fi
}

uninstall_all() {
    say "停止并移除 tsubasa 服务"
    systemctl disable --now "$SERVICE" >/dev/null 2>&1 || true
    rm -f "/etc/systemd/system/$SERVICE" /usr/local/bin/tsubasa-tun "$ENV_FILE" "$LINK_FILE"
    systemctl daemon-reload || true
    rm -rf "$ARCHIVE_DIR"
    say "已移除 tsubasa（/etc/tsubasa 目录保留，如无需要请自行删除）"
}

guess_host() {
    if [ -n "$HOST" ]; then return; fi
    local ip url
    for url in \
        "https://api.ipify.org" \
        "https://ipv4.icanhazip.com" \
        "https://ifconfig.me/ip" \
        "https://checkip.amazonaws.com" \
        "https://ipinfo.io/ip"; do
        ip=$(curl -4 -fsS --max-time 8 "$url" 2>/dev/null | tr -d '[:space:]' || true)
        if [ -n "$ip" ]; then HOST="$ip"; return; fi
    done
    # IPv6-only VPS: fall back to the ordinary address lookup.
    for url in "https://api64.ipify.org" "https://ifconfig.me/ip"; do
        ip=$(curl -fsS --max-time 8 "$url" 2>/dev/null | tr -d '[:space:]' || true)
        if [ -n "$ip" ] && case "$ip" in *:*) true ;; *) false ;; esac; then
            HOST="$ip"
            return
        fi
    done
    die "无法自动识别公网 IP，请用 --host 你的服务器IP或域名 指定"
}

generate_password() {
    if [ -z "$PASSWORD" ] && [ "$NEW_PASSWORD" -eq 0 ] && [ -n "${TSUBASA_PASSWORD:-}" ]; then
        PASSWORD="$TSUBASA_PASSWORD"
    fi
    if [ -z "$PASSWORD" ]; then
        if command -v openssl >/dev/null 2>&1; then
            PASSWORD=$(openssl rand -hex 24)
        else
            PASSWORD=$(head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n')
        fi
    fi
    [ ${#PASSWORD} -ge 12 ] || die "密码至少需要 12 个字符"
    case "$PASSWORD" in
        *[!A-Za-z0-9._~-]*) die "密码只能包含字母、数字和 . _ ~ -，请换一个或使用自动生成" ;;
    esac
}

download_release() {
    local arch asset base tmp
    arch=$(arch_name)
    asset="tsubasa-${VERSION}-linux-${arch}.tar.gz"
    base="https://github.com/AFK-in-RL/tsubasa/releases/download/v${VERSION}"
    tmp=$(mktemp -d)
    # shellcheck disable=SC2064
    trap "rm -rf '$tmp'" EXIT
    say "下载 tsubasa ${VERSION} (${arch})"
    curl -fL --retry 4 --connect-timeout 15 -o "$tmp/$asset" "$base/$asset"
    curl -fL --retry 4 --connect-timeout 15 -o "$tmp/SHA256SUMS-${VERSION}" "$base/SHA256SUMS-${VERSION}"
    say "校验 SHA-256"
    (cd "$tmp" && grep -E "[ *]${asset}$" "SHA256SUMS-${VERSION}" | sha256sum -c -) || die "发布包校验失败"
    mkdir -p "$ARCHIVE_DIR"
    tar -xzf "$tmp/$asset" -C "$ARCHIVE_DIR" --strip-components=1
    # The release tarball ships binaries with mode 0644; existence is what
    # matters here, and install below sets the executable bit.
    [ -f "$ARCHIVE_DIR/tsubasa-tun" ] || die "发布包里没有 tsubasa-tun"
    install -m 0755 "$ARCHIVE_DIR/tsubasa-tun" "$BIN"
    install -m 0644 "$ARCHIVE_DIR/LICENSE" /usr/local/share/tsubasa-LICENSE 2>/dev/null || true
    install -m 0644 "$ARCHIVE_DIR/NOTICE" /usr/local/share/tsubasa-NOTICE 2>/dev/null || true
    install -m 0644 "$ARCHIVE_DIR/THIRD-PARTY-LICENSES.txt" /usr/local/share/tsubasa-THIRD-PARTY-LICENSES.txt 2>/dev/null || true
}

port_range_end() {
    if [ "$HOP" -eq 1 ]; then
        echo $((PORT + HOP_PORTS - 1))
    else
        echo "$PORT"
    fi
}

write_config() {
    mkdir -p "$CONF_DIR"
    chmod 700 "$CONF_DIR"
    local listen="${PORT}" end
    if [ "$HOP" -eq 1 ]; then
        end=$(port_range_end)
        [ "$end" -gt "$PORT" ] && listen="${PORT}-${end}"
    fi
    local flags="-mode server -listen :${listen} -tun-addr ${TUN_ADDR} -gateway -fec"
    [ "$FEC" -eq 0 ] && flags="${flags/ -fec/}"
    # 312.25+ detects obfs/look from what each client sends. The server needs
    # neither -obfs nor -look; -look-site is only for stranger/probe fallback.
    if [ "$LOOK" = "quic" ] && [ -n "$LOOK_SITE" ]; then
        flags="$flags -look-site ${LOOK_SITE}"
    fi
    [ "$MULTI" -eq 1 ] && flags="$flags -multi"
    # Server always offers streams; a packet-only Android client simply does
    # not negotiate them and keeps carrying TCP inside the tunnel.
    flags="$flags -streams"
    cat > "$ENV_FILE" <<EOF
TSUBASA_PASSWORD=${PASSWORD}
TSUBASA_FLAGS=${flags}
EOF
    chmod 600 "$ENV_FILE"
    cat > "/etc/systemd/system/$SERVICE" <<'EOF'
[Unit]
Description=tsubasa VPN server
Documentation=https://github.com/AFK-in-RL/tsubasa
After=network-online.target
Wants=network-online.target

[Service]
Type=exec
EnvironmentFile=/etc/tsubasa/tun.env
ExecStart=/usr/local/bin/tsubasa-tun $TSUBASA_FLAGS
Restart=on-failure
RestartSec=5s
KillSignal=SIGTERM
TimeoutStopSec=20s
LimitNOFILE=1048576
AmbientCapabilities=CAP_NET_ADMIN CAP_NET_RAW
CapabilityBoundingSet=CAP_NET_ADMIN CAP_NET_RAW
DeviceAllow=/dev/net/tun rw
NoNewPrivileges=yes
ProtectHome=yes
ProtectControlGroups=yes
RestrictNamespaces=yes
LockPersonality=yes

[Install]
WantedBy=multi-user.target
EOF
    if [ ! -c /dev/net/tun ]; then
        modprobe tun 2>/dev/null || warn "无法加载 tun 模块，请确认 VPS 内核支持 TUN"
    fi
    systemctl daemon-reload
    systemctl enable "$SERVICE" >/dev/null
    systemctl restart "$SERVICE"
    sleep 1
    systemctl is-active --quiet "$SERVICE" || {
        journalctl -u "$SERVICE" --no-pager -n 30 || true
        die "tsubasa-tun 启动失败"
    }
}

open_firewall() {
    local end port_label
    end=$(port_range_end)
    if [ "$end" -gt "$PORT" ]; then
        port_label="${PORT}-${end}"
    else
        port_label="${PORT}"
    fi
    if command -v ufw >/dev/null 2>&1 && ufw status 2>/dev/null | grep -q "Status: active"; then
        if [ "$end" -gt "$PORT" ]; then
            local p="$PORT"
            while [ "$p" -le "$end" ]; do
                ufw allow "${p}/udp" >/dev/null || true
                p=$((p + 1))
            done
        else
            ufw allow "${PORT}/udp" >/dev/null || true
        fi
        say "已放行 ufw UDP ${port_label}"
    fi
    if command -v firewall-cmd >/dev/null 2>&1 && firewall-cmd --state >/dev/null 2>&1; then
        firewall-cmd --permanent --add-port="${port_label}/udp" >/dev/null || true
        firewall-cmd --reload >/dev/null || true
        say "已放行 firewalld UDP ${port_label}"
    fi
    say "提醒：如使用云厂商安全组，请另外放行 UDP ${port_label}"
}

make_link() {
    local host_for_link="$HOST"
    case "$host_for_link" in
        *:*) host_for_link="[$host_for_link]" ;;
    esac
    local server_json="${host_for_link}:${PORT}"
    LINK=$(python3 - "$NAME" "$server_json" "$PASSWORD" "$FEC" "$OBFS" "$PATHS" "$WIRE_MTU" "$TUN_MTU" "$VERSION" "$LOOK" "$LOOK_SITE" "$HOP" "$HOP_PORTS" <<'PY'
import base64, json, sys
name, server, password, fec, obfs, paths, wire_mtu, tun_mtu, server_core, look, look_site, hop, hop_ports = sys.argv[1:]
doc = {
    "v": 1,
    "name": name,
    "servers": [server],
    "password": password,
    "fec": fec == "1",
    "fecGen": 16,
    "fecMin": 0,
    "fecTarget": 0.001,
    "harq": True,
    "paths": int(paths),
    "obfs": obfs == "1",
    "obfsPrefix": "none",
    "transport": "udp",
    "wireMtu": int(wire_mtu),
    "tunMtu": int(tun_mtu),
    "tunAddr": "10.9.0.2/24",
    "tunAddr6": "fd09::2/64",
    "dns": ["1.1.1.1"],
    "blockIPv6": True,
    "calibrate": True,
    "pmtu": True,
    "reorder": True,
    "keepaliveSeconds": 15,
    "hopSeconds": 0,
    "serverCore": server_core,
    "look": look,
    "lookName": (look_site.rsplit(":", 1)[0] if look_site else "www.cloudflare.com") if look == "quic" else "",
    "serverPorts": int(hop_ports) if hop == "1" else 0,
}
raw = json.dumps(doc, ensure_ascii=False, separators=(",", ":")).encode()
payload = base64.urlsafe_b64encode(raw).decode().rstrip("=")
print("tsubasa://import/v1/" + payload)
PY
)
    printf '%s\n' "$LINK" > "$LINK_FILE"
    chmod 600 "$LINK_FILE"
}

print_result() {
    local link link_hint
    link=$(cat "$LINK_FILE")
    if [ "$HOP" -eq 1 ]; then
        local end
        end=$(port_range_end)
        if [ "$end" -gt "$PORT" ]; then
            link_hint="${HOST}:${PORT}-${end} (UDP，端口跳跃已启用，连续 ${HOP_PORTS} 个端口)"
        else
            link_hint="${HOST}:${PORT} (UDP，端口跳跃已启用，范围 1 个端口)"
        fi
    else
        link_hint="${HOST}:${PORT} (UDP，端口跳跃未启用)"
    fi
    echo
    printf '\033[1;32m=== tsubasa 安装完成 ===\033[0m\n'
    echo "服务器: ${link_hint}"
    echo "客户端首次连接使用起始端口，握手后自动发现并使用端口范围"
    echo "密码已保存在 ${ENV_FILE} (600，root only)"
    echo "查看服务日志: journalctl -u ${SERVICE} -f"
    echo
    echo "在 Android 的 Tsubasa App 中点击 +，粘贴或直接打开："
    echo
    printf '%s\n' "$link"
    echo
    if command -v qrencode >/dev/null 2>&1; then
        qrencode -t ANSIUTF8 "$link"
    fi
}

main() {
    need_root
    parse_args "$@"

    if [ "$UNINSTALL" -eq 1 ]; then
        uninstall_all
        return 0
    fi

    if [ "$SHOW_LINK_ONLY" -eq 1 ]; then
        [ -f "$LINK_FILE" ] || die "还没有生成过链接，请先运行安装"
        print_result
        return 0
    fi

    prompt_paths
    prompt_connection
    prompt_look
    install_deps
    load_existing
    guess_host
    generate_password
    if [ -z "$NAME" ]; then NAME="Tsubasa-${HOST}"; fi

    download_release
    write_config
    make_link
    open_firewall
    print_result
}

# Always run when executed normally, including through `curl ... | bash -s --`.
# TSUBASA_LIB_ONLY=1 is used only by tests that source the function library.
if [ "${TSUBASA_LIB_ONLY:-0}" != "1" ]; then
    main "$@"
fi
