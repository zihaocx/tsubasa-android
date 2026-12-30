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
#   sudo bash install.sh upgrade [--version VERSION | --latest] [--force]
#   sudo tsubasa-vps upgrade [--version VERSION | --latest] [--force]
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

VERSION="313.71"
TARGET_VERSION=""
UPGRADE=0
FORCE_UPGRADE=0
UPGRADING=0
PORT="15300"
HOST=""
NAME=""
PASSWORD=""
NEW_PASSWORD=0
FEC=1
OBFS=1
FAKETCP=1
FAKETCP_EXPLICIT=0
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
PC_LINK_FILE="$CONF_DIR/client-link-pc.txt"
STATE_FILE="$CONF_DIR/install-state.json"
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
            --faketcp) FAKETCP=1; FAKETCP_EXPLICIT=1; shift ;;
            --no-faketcp) FAKETCP=0; FAKETCP_EXPLICIT=1; shift ;;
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
            upgrade|--upgrade) UPGRADE=1; shift ;;
            --version) TARGET_VERSION="${2:?--version 需要参数}"; shift 2 ;;
            --latest) TARGET_VERSION=""; shift ;;
            --force) FORCE_UPGRADE=1; shift ;;
            -h|--help)
                sed -n '2,30p' "$0"; exit 0 ;;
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
    if [ -n "$TARGET_VERSION" ]; then
        case "$TARGET_VERSION" in
            *[!0-9.]*|.*|*..*|*.) die "版本格式不对：$TARGET_VERSION" ;;
        esac
    fi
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

read_env_password() {
    python3 - "$ENV_FILE" <<'PY'
import sys
value = ""
with open(sys.argv[1], encoding="utf-8") as f:
    for line in f:
        line = line.strip()
        if line.startswith("TSUBASA_PASSWORD="):
            value = line.split("=", 1)[1].strip().strip("'\"")
            break
print(value)
PY
}

load_existing() {
    local cli_password="$PASSWORD"
    if [ -f "$ENV_FILE" ]; then
        TSUBASA_PASSWORD=$(read_env_password)
        if [ -n "$cli_password" ]; then
            PASSWORD="$cli_password"
        fi
    fi
}

binary_version() {
    [ -x "$BIN" ] || return 0
    "$BIN" -version 2>/dev/null | awk 'NR==1 {print $2}' || true
}

write_state() {
    python3 - "$STATE_FILE" "$VERSION" "$HOST" "$NAME" "$PORT" "$HOP" "$HOP_PORTS" "$PATHS" "$FEC" "$OBFS" "$LOOK" "$LOOK_SITE" "$MULTI" "$WIRE_MTU" "$TUN_MTU" "$TUN_ADDR" "$TUN_ADDR6" "$FAKETCP" <<'PY'
import json, os, sys
path, version, host, name, port, hop, hop_ports, paths, fec, obfs, look, look_site, multi, wire_mtu, tun_mtu, tun_addr, tun_addr6, faketcp = sys.argv[1:]
doc = {
    "stateVersion": 1,
    "version": version,
    "host": host,
    "name": name,
    "port": int(port),
    "hop": int(hop),
    "hopPorts": int(hop_ports),
    "paths": int(paths),
    "fec": int(fec),
    "obfs": int(obfs),
    "faketcp": int(faketcp),
    "look": look,
    "lookSite": look_site,
    "multi": int(multi),
    "wireMtu": int(wire_mtu),
    "tunMtu": int(tun_mtu),
    "tunAddr": tun_addr,
    "tunAddr6": tun_addr6,
}
tmp = path + ".tmp"
with open(tmp, "w", encoding="utf-8") as f:
    json.dump(doc, f, ensure_ascii=False, indent=2)
    f.write("\n")
os.chmod(tmp, 0o600)
os.replace(tmp, path)
PY
}

load_state() {
    [ -f "$STATE_FILE" ] || die "找不到升级配置：${STATE_FILE}；请先重新运行一次新版 install.sh"
    eval "$(python3 - "$STATE_FILE" <<'PY'
import json, shlex, sys
with open(sys.argv[1], encoding="utf-8") as f:
    d = json.load(f)
values = {
    "VERSION": d.get("version", ""),
    "HOST": d.get("host", ""),
    "NAME": d.get("name", ""),
    "PORT": d.get("port", 15300),
    "HOP": d.get("hop", 0),
    "HOP_PORTS": d.get("hopPorts", 8),
    "PATHS": d.get("paths", 4),
    "FEC": d.get("fec", 1),
    "OBFS": d.get("obfs", 0),
    "FAKETCP": d.get("faketcp", 1),
    "LOOK": d.get("look", ""),
    "LOOK_SITE": d.get("lookSite", ""),
    "MULTI": d.get("multi", 0),
    "WIRE_MTU": d.get("wireMtu", 1452),
    "TUN_MTU": d.get("tunMtu", 1380),
    "TUN_ADDR": d.get("tunAddr", "10.9.0.1/24"),
    "TUN_ADDR6": d.get("tunAddr6", "fd09::2/64"),
}
for key, value in values.items():
    print(f"{key}={shlex.quote(str(value))}")
PY
)"
    if [ "$LOOK" = "quic" ] && [ -z "$LOOK_SITE" ]; then
        LOOK_SITE="www.cloudflare.com:443"
    fi
}

load_password() {
    [ -f "$ENV_FILE" ] || die "找不到 ${ENV_FILE}"
    TSUBASA_PASSWORD=$(read_env_password)
    [ -n "${TSUBASA_PASSWORD:-}" ] || die "找不到已有密码，无法保留原配置"
    PASSWORD="$TSUBASA_PASSWORD"
}

# Older installs only kept tun.env and the client link. Reconstruct enough state
# from those two files so the first upgrade does not require re-running install.
migrate_state_from_existing() {
    say "未找到 install-state.json，从现有 tun.env 和 client-link.txt 还原配置"
    [ -f "$ENV_FILE" ] || die "找不到 ${ENV_FILE}"
    [ -f "$LINK_FILE" ] || die "找不到 ${LINK_FILE}，无法还原 paths/端口跳跃；请先手动重新安装一次"
    local installed
    installed=$(binary_version || true)
    python3 - "$STATE_FILE" "$ENV_FILE" "$LINK_FILE" "${installed:-$VERSION}" <<'PY'
import base64, json, os, re, shlex, sys
state_path, env_path, link_path, script_version = sys.argv[1:]
env = {}
with open(env_path, encoding="utf-8") as f:
    for line in f:
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        env[key] = value
flags = shlex.split(env.get("TSUBASA_FLAGS", ""))
def flag_value(name):
    try:
        return flags[flags.index(name) + 1]
    except (ValueError, IndexError):
        return ""
listen = flag_value("-listen")
listen_start = listen_end = None
match = re.match(r"^:?([0-9]+)(?:-([0-9]+))?$", listen or "")
if match:
    listen_start = int(match.group(1))
    listen_end = int(match.group(2) or match.group(1))
link = {}
try:
    for line in open(link_path, encoding="utf-8"):
        line = line.strip()
        if line.startswith("tsubasa://import/v1/"):
            payload = line.split("/", 4)[4]
            payload += "=" * (-len(payload) % 4)
            link = json.loads(base64.urlsafe_b64decode(payload).decode("utf-8"))
            break
except Exception:
    link = {}
if not link:
    raise SystemExit("client-link.txt 解析失败")
server = (link.get("servers") or [""])[0]
if server.startswith("["):
    host, _, port_text = server[1:].partition("]:")
    port = int(port_text.split("-", 1)[0])
else:
    host, _, port_text = server.rpartition(":")
    port = int(port_text.split("-", 1)[0]) if port_text.isdigit() else (listen_start or 15300)
port = int(link["port"]) if "port" in link else port
paths = int(link.get("paths", 4))
fec = 1 if bool(link.get("fec", True)) else 0
obfs = 1 if bool(link.get("obfs", ("-obfs" in flags))) else 0
transport_flag = flag_value("-transport")
faketcp = 1 if transport_flag in ("", "auto", "faketcp") else 0
look = link.get("look", "") or (flag_value("-look") or "")
look_name = link.get("lookName", "") or ""
look_site = flag_value("-look-site") or ((look_name + ":443") if look_name else "")
if look == "quic" and not look_site:
    look_site = "www.cloudflare.com:443"
server_ports = int(link.get("serverPorts", 0) or 0)
if server_ports <= 0 and listen_start is not None and listen_end > listen_start:
    server_ports = listen_end - listen_start + 1
hop = 1 if server_ports > 0 else 0
hop_ports = server_ports if server_ports > 0 else 8
name = link.get("name", "") or f"Tsubasa-{host}"
wire_mtu = int(link.get("wireMtu", 1452))
tun_mtu = int(link.get("tunMtu", 1380))
tun_addr = flag_value("-tun-addr") or "10.9.0.1/24"
tun_addr6 = link.get("tunAddr6", "fd09::2/64")
doc = {
    "stateVersion": 1,
    "version": script_version,
    "host": host,
    "name": name,
    "port": port,
    "hop": hop,
    "hopPorts": hop_ports,
    "paths": paths,
    "fec": fec,
    "obfs": obfs,
    "faketcp": faketcp,
    "look": look if look in ("", "quic") else "",
    "lookSite": look_site,
    "multi": 1 if "-multi" in flags else 0,
    "wireMtu": wire_mtu,
    "tunMtu": tun_mtu,
    "tunAddr": tun_addr,
    "tunAddr6": tun_addr6,
}
if not doc["host"]:
    raise SystemExit("无法从 client-link.txt 识别 host")
tmp = state_path + ".tmp"
with open(tmp, "w", encoding="utf-8") as f:
    json.dump(doc, f, ensure_ascii=False, indent=2)
    f.write("\n")
os.chmod(tmp, 0o600)
os.replace(tmp, state_path)
PY
    load_state
}

load_existing_state() {
    if [ -f "$STATE_FILE" ]; then
        load_state
    else
        migrate_state_from_existing
    fi
}

uninstall_all() {
    say "停止并移除 tsubasa 服务"
    systemctl disable --now "$SERVICE" >/dev/null 2>&1 || true
    rm -f "/etc/systemd/system/$SERVICE" /usr/local/bin/tsubasa-tun "$ENV_FILE" "$LINK_FILE" "$STATE_FILE" /usr/local/bin/tsubasa-vps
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
    rm -rf "$tmp"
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
    [ "$FAKETCP" -eq 1 ] && flags="$flags -transport auto"
    # 313.05+ detects obfs/look from what each client sends. The server needs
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
        if [ "${UPGRADING:-0}" -eq 1 ]; then
            return 1
        fi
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
                [ "$FAKETCP" -eq 1 ] && ufw allow "${p}/tcp" >/dev/null || true
                p=$((p + 1))
            done
        else
            ufw allow "${PORT}/udp" >/dev/null || true
            [ "$FAKETCP" -eq 1 ] && ufw allow "${PORT}/tcp" >/dev/null || true
        fi
        if [ "$FAKETCP" -eq 1 ]; then
            say "已放行 ufw UDP+TCP ${port_label}"
        else
            say "已放行 ufw UDP ${port_label}"
        fi
    fi
    if command -v firewall-cmd >/dev/null 2>&1 && firewall-cmd --state >/dev/null 2>&1; then
        firewall-cmd --permanent --add-port="${port_label}/udp" >/dev/null || true
        [ "$FAKETCP" -eq 1 ] && firewall-cmd --permanent --add-port="${port_label}/tcp" >/dev/null || true
        firewall-cmd --reload >/dev/null || true
        if [ "$FAKETCP" -eq 1 ]; then
            say "已放行 firewalld UDP+TCP ${port_label}"
        else
            say "已放行 firewalld UDP ${port_label}"
        fi
    fi
    if [ "$FAKETCP" -eq 1 ]; then
        say "提醒：如使用云厂商安全组，请另外放行 UDP+TCP ${port_label}"
    else
        say "提醒：如使用云厂商安全组，请另外放行 UDP ${port_label}"
    fi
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

make_pc_link() {
    [ -x "$BIN" ] || { warn "找不到 ${BIN}，跳过 PC 链接生成"; rm -f "$PC_LINK_FILE"; return 0; }
    local listen="$PORT" end
    if [ "$HOP" -eq 1 ]; then
        end=$(port_range_end)
        [ "$end" -gt "$PORT" ] && listen="${PORT}-${end}"
    fi
    local transport="udp"
    [ "$FAKETCP" -eq 1 ] && transport="auto"
    local args=(-mode server -listen ":${listen}" -tun-addr "$TUN_ADDR" -link "$HOST" -transport "$transport")
    [ "$FEC" -eq 1 ] && args+=(-fec)
    [ "$MULTI" -eq 1 ] && args+=(-multi)
    if [ "$LOOK" = "quic" ]; then
        args+=(-look quic -look-site "$LOOK_SITE")
    fi
    local pc_link
    if ! pc_link=$(TSUBASA_PASSWORD="$PASSWORD" "$BIN" "${args[@]}" 2>/dev/null); then
        warn "PC/yamabiko 链接生成失败（服务端仍可正常使用）"
        rm -f "$PC_LINK_FILE"
        return 0
    fi
    printf '%s\n' "$pc_link" > "$PC_LINK_FILE"
    chmod 600 "$PC_LINK_FILE"
}

print_result() {
    local link link_hint pc_link transport_label
    link=$(cat "$LINK_FILE")
    pc_link=""
    [ -f "$PC_LINK_FILE" ] && pc_link=$(cat "$PC_LINK_FILE")
    transport_label="UDP"
    [ "$FAKETCP" -eq 1 ] && transport_label="UDP+TCP"
    if [ "$HOP" -eq 1 ]; then
        local end
        end=$(port_range_end)
        if [ "$end" -gt "$PORT" ]; then
            link_hint="${HOST}:${PORT}-${end} (${transport_label}，端口跳跃已启用，连续 ${HOP_PORTS} 个端口)"
        else
            link_hint="${HOST}:${PORT} (${transport_label}，端口跳跃已启用，范围 1 个端口)"
        fi
    else
        link_hint="${HOST}:${PORT} (${transport_label}，端口跳跃未启用)"
    fi
    echo
    printf '\033[1;32m=== tsubasa 已就绪 ===\033[0m\n'
    echo "服务器: ${link_hint}"
    echo "客户端首次连接使用起始端口，握手后自动发现并使用端口范围"
    echo "密码已保存在 ${ENV_FILE} (600，root only)"
    echo "查看服务日志: journalctl -u ${SERVICE} -f"
    echo
    echo "在 Android 的 Tsubasa App 中点击 +，粘贴或直接打开（UDP 链接）："
    echo
    printf '%s\n' "$link"
    echo
    if [ -n "$pc_link" ]; then
        echo "PC / yamabiko 链接（$([ "$FAKETCP" -eq 1 ] && echo "faketcp-auto" || echo "UDP")）："
        echo
        printf '%s\n' "$pc_link"
        echo
    fi
    if command -v qrencode >/dev/null 2>&1; then
        qrencode -t ANSIUTF8 "$link"
    fi
}

latest_version() {
    local version
    version=$(curl -fsSL --max-time 20 -H 'Accept: application/vnd.github+json'         https://api.github.com/repos/AFK-in-RL/tsubasa/releases/latest         | python3 -c 'import json,sys; print(str(json.load(sys.stdin).get("tag_name", "")).lstrip("v"))')         || die "无法查询官方最新版本，请用 --version 313.71 指定"
    [ -n "$version" ] || die "无法解析官方最新版本"
    echo "$version"
}

backup_for_upgrade() {
    ROLLBACK_DIR=$(mktemp -d /tmp/tsubasa-upgrade.XXXXXX)
    cp -a "$BIN" "$ROLLBACK_DIR/tsubasa-tun" 2>/dev/null || die "无法备份当前二进制"
    cp -a "$ENV_FILE" "$ROLLBACK_DIR/tun.env" 2>/dev/null || true
    cp -a "$LINK_FILE" "$ROLLBACK_DIR/client-link.txt" 2>/dev/null || true
    cp -a "$PC_LINK_FILE" "$ROLLBACK_DIR/client-link-pc.txt" 2>/dev/null || true
    cp -a "/etc/systemd/system/$SERVICE" "$ROLLBACK_DIR/$SERVICE" 2>/dev/null || true
    [ -f "$STATE_FILE" ] && cp -a "$STATE_FILE" "$ROLLBACK_DIR/install-state.json" 2>/dev/null || true
    ROLLBACK_ARMED=1
    trap 'rc=$?; trap - EXIT; if [ "$ROLLBACK_ARMED" -eq 1 ]; then rollback_upgrade; fi; exit $rc' EXIT
}

rollback_upgrade() {
    ROLLBACK_ARMED=0
    warn "升级失败，正在回滚到旧核心"
    [ -f "$ROLLBACK_DIR/tsubasa-tun" ] && install -m 0755 "$ROLLBACK_DIR/tsubasa-tun" "$BIN" 2>/dev/null || true
    [ -f "$ROLLBACK_DIR/tun.env" ] && cp -a "$ROLLBACK_DIR/tun.env" "$ENV_FILE" 2>/dev/null || true
    [ -f "$ROLLBACK_DIR/client-link.txt" ] && cp -a "$ROLLBACK_DIR/client-link.txt" "$LINK_FILE" 2>/dev/null || true
    if [ -f "$ROLLBACK_DIR/client-link-pc.txt" ]; then
        cp -a "$ROLLBACK_DIR/client-link-pc.txt" "$PC_LINK_FILE" 2>/dev/null || true
    else
        rm -f "$PC_LINK_FILE"
    fi
    [ -f "$ROLLBACK_DIR/$SERVICE" ] && cp -a "$ROLLBACK_DIR/$SERVICE" "/etc/systemd/system/$SERVICE" 2>/dev/null || true
    [ -f "$ROLLBACK_DIR/install-state.json" ] && cp -a "$ROLLBACK_DIR/install-state.json" "$STATE_FILE" 2>/dev/null || true
    systemctl daemon-reload || true
    systemctl restart "$SERVICE" || true
    warn "已尝试恢复旧服务，请检查 journalctl -u ${SERVICE} -n 50"
    rm -rf "$ROLLBACK_DIR"
}

install_helper() {
    local src="${BASH_SOURCE[0]:-}"
    local target=/usr/local/bin/tsubasa-vps
    if [ -n "$src" ] && [ -f "$src" ]; then
        local resolved_src resolved_target
        resolved_src=$(readlink -f "$src" 2>/dev/null || echo "$src")
        resolved_target=$(readlink -f "$target" 2>/dev/null || true)
        if [ "$resolved_src" != "$resolved_target" ]; then
            install -m 0755 "$src" "$target" 2>/dev/null || true
        fi
        return 0
    fi
    local tmp
    tmp=$(mktemp)
    if curl -fsSL --max-time 20 https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/server/install.sh -o "$tmp" 2>/dev/null; then
        install -m 0755 "$tmp" "$target" 2>/dev/null || true
    fi
    rm -f "$tmp"
}

upgrade_all() {
    need_root
    install_deps
    local cli_faketcp="$FAKETCP"
    local cli_faketcp_explicit="$FAKETCP_EXPLICIT"
    load_existing_state
    if [ "$cli_faketcp_explicit" -eq 1 ]; then
        FAKETCP="$cli_faketcp"
    fi
    load_password
    local current="$VERSION"
    local actual
    actual=$(binary_version || true)
    if [ -n "$actual" ] && [ "$actual" != "$current" ]; then
        current="$actual"
    fi
    local target="${TARGET_VERSION:-}"
    if [ -z "$target" ]; then
        target=$(latest_version)
    fi
    say "当前核心：${current}，目标核心：${target}"
    if [ "$FAKETCP" -eq 1 ]; then
        grep -q -- '-transport auto' "$ENV_FILE" || FORCE_UPGRADE=1
    else
        grep -q -- '-transport auto' "$ENV_FILE" && FORCE_UPGRADE=1
    fi
    if [ "$target" = "$current" ] && [ "$FORCE_UPGRADE" -ne 1 ]; then
        say "已经是目标版本；刷新节点链接；如需重装使用 --force"
        VERSION="$current"
        open_firewall
        make_link
        make_pc_link
        write_state
        install_helper
        return 0
    fi
    VERSION="$target"
    UPGRADING=1
    backup_for_upgrade
    say "开始原地升级，保留端口、路径数、端口跳跃、look 和现有密码"
    download_release
    if ! write_config; then
        die "升级后服务启动失败"
    fi
    open_firewall
    make_link
    make_pc_link
    write_state
    UPGRADING=0
    ROLLBACK_ARMED=0
    rm -rf "$ROLLBACK_DIR"
    trap - EXIT
    install_helper
    print_result
}

main() {
    need_root
    parse_args "$@"

    if [ "$UNINSTALL" -eq 1 ]; then
        uninstall_all
        return 0
    fi

    if [ "$UPGRADE" -eq 1 ]; then
        upgrade_all
        return 0
    fi

    if [ -n "$TARGET_VERSION" ]; then
        VERSION="$TARGET_VERSION"
    fi

    if [ "$SHOW_LINK_ONLY" -eq 1 ]; then
        [ -f "$LINK_FILE" ] || die "还没有生成过链接，请先运行安装"
        [ -f "$STATE_FILE" ] && load_state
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
    make_pc_link
    open_firewall
    write_state
    install_helper
    print_result
}

# Always run when executed normally, including through `curl ... | bash -s --`.
# TSUBASA_LIB_ONLY=1 is used only by tests that source the function library.
if [ "${TSUBASA_LIB_ONLY:-0}" != "1" ]; then
    main "$@"
fi
