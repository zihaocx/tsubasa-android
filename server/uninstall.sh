#!/usr/bin/env bash
# Tsubasa VPS one-click uninstaller
#
# Usage:
#   sudo bash uninstall.sh [--keep-config]
#
# Removes the tsubasa-tun systemd service, binary, downloaded release files,
# generated import link, firewall rule for the installed UDP port, and (unless
# --keep-config is given) /etc/tsubasa containing the password/link.
# tsubasa-tun's own -gateway mode reverts its NAT/ip_forward changes on SIGTERM,
# so the service is stopped gracefully before its unit is removed.
set -euo pipefail

SERVICE=tsubasa-tun.service
UNIT=/etc/systemd/system/tsubasa-tun.service
BIN=/usr/local/bin/tsubasa-tun
CONF_DIR=/etc/tsubasa
ENV_FILE="$CONF_DIR/tun.env"
LINK_FILE="$CONF_DIR/client-link.txt"
ARCHIVE_DIR=/opt/tsubasa
KEEP_CONFIG=0

say() { printf '\033[1;36m[tsubasa]\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33m[tsubasa]\033[0m %s\n' "$*" >&2; }
die() { printf '\033[1;31m[tsubasa]\033[0m %s\n' "$*" >&2; exit 1; }

usage() {
    sed -n '2,15p' "$0"
}

parse_args() {
    while [ $# -gt 0 ]; do
        case "$1" in
            --keep-config) KEEP_CONFIG=1; shift ;;
            -h|--help) usage; exit 0 ;;
            *) die "未知参数：$1（--help 查看用法）" ;;
        esac
    done
}

need_root() {
    [ "$(id -u)" -eq 0 ] || die "请用 root 或 sudo 运行：sudo bash $0"
}

detect_port() {
    local port="15300" flags="" listen=""
    if [ -f "$ENV_FILE" ]; then
        flags=$(sed -n 's/^TSUBASA_FLAGS=//p' "$ENV_FILE" | head -1)
        # Covers "-listen :15300", "-listen 0.0.0.0:15300" and "-listen=[::]:443".
        listen=$(printf '%s\n' "$flags" | sed -n 's/.*-listen[ =]\([^ ]*\).*/\1/p' | head -1)
        if [ -n "$listen" ]; then
            port=${listen##*:}
        fi
    fi
    case "$port" in
        ''|*[!0-9]*) port=15300 ;;
    esac
    printf '%s\n' "$port"
}

remove_firewall() {
    local port="$1"
    if command -v ufw >/dev/null 2>&1 && ufw status 2>/dev/null | grep -q "Status: active"; then
        ufw --force delete allow "${port}/udp" >/dev/null 2>&1 && say "已移除 ufw 规则 UDP ${port}" || true
    fi
    if command -v firewall-cmd >/dev/null 2>&1 && firewall-cmd --state >/dev/null 2>&1; then
        firewall-cmd --permanent --remove-port="${port}/udp" >/dev/null 2>&1 || true
        firewall-cmd --reload >/dev/null 2>&1 || true
        say "已处理 firewalld 规则 UDP ${port}"
    fi
}

main() {
    parse_args "$@"
    need_root

    local port
    port=$(detect_port)
    say "检测到服务端口：UDP ${port}"

    if command -v systemctl >/dev/null 2>&1; then
        if systemctl is-active --quiet "$SERVICE" 2>/dev/null; then
            say "停止 tsubasa-tun 服务（由程序自行回收 NAT/ip_forward）"
            systemctl stop "$SERVICE" || warn "停止服务返回非零，继续清理"
        fi
        systemctl disable "$SERVICE" >/dev/null 2>&1 || true
    fi

    remove_firewall "$port"

    rm -f "$UNIT"
    rm -f "$BIN"
    rm -f /usr/local/bin/tsubasa-vps
    rm -f /usr/local/share/tsubasa-LICENSE \
          /usr/local/share/tsubasa-NOTICE \
          /usr/local/share/tsubasa-THIRD-PARTY-LICENSES.txt
    rm -rf "$ARCHIVE_DIR"

    if [ "$KEEP_CONFIG" -eq 1 ]; then
        say "保留配置目录 ${CONF_DIR}（包含密码和节点链接）"
        warn "如果不再需要，请自行删除 ${CONF_DIR}"
    else
        rm -rf "$CONF_DIR"
        say "已删除配置与节点链接：${CONF_DIR}"
    fi

    if command -v systemctl >/dev/null 2>&1; then
        systemctl daemon-reload >/dev/null 2>&1 || true
    fi

    command -v tsubasa-tun >/dev/null 2>&1 && warn "PATH 中仍有 tsubasa-tun，请检查是否另有安装"
    say "卸载完成"
}

if [ "${TSUBASA_UNINSTALL_LIB_ONLY:-0}" != "1" ]; then
    main "$@"
fi
