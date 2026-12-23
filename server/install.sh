#!/usr/bin/env bash
# tsubasa VPS one-click installer / link generator
#
# Tested target: Debian/Ubuntu VPS with systemd as root.
# Usage:
#   sudo bash install.sh [--host IP_OR_DOMAIN] [--port 15300]
#                        [--name NAME] [--paths 1..16] [--fec|--no-fec]
#                        [--obfs|--no-obfs] [--password PW]
#                        [--new-password] [--wire-mtu 1452] [--tun-mtu 1380]
#                        [--show-link] [--uninstall]
#
# If --paths is omitted in an interactive terminal, the script asks for the
# parallel path count and uses 4 when Enter is pressed. Without a terminal it
# falls back to 4; pass --paths N for non-interactive installations.
#
# The script downloads a pinned tsubasa release, verifies its SHA-256,
# installs a systemd service, enables IP forwarding/NAT through tsubasa-tun's
# -gateway mode, opens the UDP port on common firewalls, and prints a
# tsubasa://import/v1/<base64url> link for the Android app.
set -euo pipefail

VERSION="310.29"
PORT="15300"
HOST=""
NAME=""
PASSWORD=""
NEW_PASSWORD=0
FEC=1
OBFS=1
PATHS="4"
PATHS_EXPLICIT=0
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
            --port) PORT="${2:?--port 需要参数}"; shift 2 ;;
            --name) NAME="${2:?--name 需要参数}"; shift 2 ;;
            --password) PASSWORD="${2:?--password 需要参数}"; shift 2 ;;
            --paths) PATHS="${2:?--paths 需要参数}"; PATHS_EXPLICIT=1; shift 2 ;;
            --wire-mtu) WIRE_MTU="${2:?--wire-mtu 需要参数}"; shift 2 ;;
            --tun-mtu) TUN_MTU="${2:?--tun-mtu 需要参数}"; shift 2 ;;
            --fec) FEC=1; shift ;;
            --no-fec) FEC=0; shift ;;
            --obfs) OBFS=1; shift ;;
            --no-obfs) OBFS=0; shift ;;
            --new-password) NEW_PASSWORD=1; shift ;;
            --show-link) SHOW_LINK_ONLY=1; shift ;;
            --uninstall) UNINSTALL=1; shift ;;
            -h|--help)
                sed -n '2,25p' "$0"; exit 0 ;;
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
    case "$WIRE_MTU" in ''|*[!0-9]*) die "wire-mtu 必须是数字" ;; esac
    case "$TUN_MTU" in ''|*[!0-9]*) die "tun-mtu 必须是数字" ;; esac
    [ "$WIRE_MTU" -ge 576 ] && [ "$WIRE_MTU" -le 9000 ] || die "wire-mtu 超出范围"
    [ "$TUN_MTU" -ge 576 ] && [ "$TUN_MTU" -le 9000 ] || die "tun-mtu 超出范围"
    [ "$TUN_MTU" -le "$WIRE_MTU" ] || die "tun-mtu 不应大于 wire-mtu"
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

write_config() {
    mkdir -p "$CONF_DIR"
    chmod 700 "$CONF_DIR"
    local flags="-mode server -listen :${PORT} -tun-addr ${TUN_ADDR} -gateway -fec"
    [ "$FEC" -eq 0 ] && flags="${flags/ -fec/}"
    [ "$OBFS" -eq 1 ] && flags="$flags -obfs"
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
    if command -v ufw >/dev/null 2>&1 && ufw status 2>/dev/null | grep -q "Status: active"; then
        ufw allow "${PORT}/udp" >/dev/null || true
        say "已放行 ufw ${PORT}/udp"
    fi
    if command -v firewall-cmd >/dev/null 2>&1 && firewall-cmd --state >/dev/null 2>&1; then
        firewall-cmd --permanent --add-port="${PORT}/udp" >/dev/null || true
        firewall-cmd --reload >/dev/null || true
        say "已放行 firewalld ${PORT}/udp"
    fi
    say "提醒：如使用云厂商安全组，请另外放行 UDP ${PORT}"
}

make_link() {
    local host_for_link="$HOST"
    case "$host_for_link" in
        *:*) host_for_link="[$host_for_link]" ;;
    esac
    local server_json="${host_for_link}:${PORT}"
    LINK=$(python3 - "$NAME" "$server_json" "$PASSWORD" "$FEC" "$OBFS" "$PATHS" "$WIRE_MTU" "$TUN_MTU" <<'PY'
import base64, json, sys
name, server, password, fec, obfs, paths, wire_mtu, tun_mtu = sys.argv[1:]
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
    local link
    link=$(cat "$LINK_FILE")
    echo
    printf '\033[1;32m=== tsubasa 安装完成 ===\033[0m\n'
    echo "服务器: ${HOST}:${PORT} (UDP)"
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
