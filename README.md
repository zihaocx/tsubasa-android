# Tsubasa Android

<p align="center"><img src="branding/logo.png" width="200" alt="Tsubasa logo"></p>

一个独立的 Android VPN 客户端，使用 [tsubasa](https://github.com/AFK-in-RL/tsubasa) 的 UDP FEC 隧道作为传输层；配套 VPS 一键脚本会安装服务端并生成 `tsubasa://` 链接，App 里粘贴或直接打开链接即可导入。

当前为 **MVP**：非 root、Android 客户端 UDP transport、FEC、混淆、全流量 VPN；VPS 服务端默认开启 `-transport auto`（UDP + fake-TCP），PC 端可用 `faketcp-auto` 链接。服务端启用 `-streams` 时，Android 端用 gVisor 用户态 TCP 栈把 TCP 连接转成 tsubasa streams，UDP/ICMP 仍走 packet 模式；协议实现来自 vendored 的 tsubasa `v314.75`（wire protocol 2）。

## 品牌资源

- `branding/logo.png`：1024×1024 PNG 版本
- `branding/logo-original.jpg`：上传的设计原稿
- `branding/logo-mark.png`：App 头部和空状态使用的裁切版本

## 下载 APK

- **当前版本：1.0.22（versionCode 31051）**
- 仓库内直接下载：[Tsubasa-1.0.22-arm64-release.apk](Tsubasa-1.0.22-arm64-release.apk)
- GitHub Release：[v1.0.22](https://github.com/zihaocx/tsubasa-android/releases/tag/v1.0.22)
- 平台：Android 8.0+，arm64-v8a
- 签名：Release 构建，沿用既有安装证书（SHA-256 `d1473787e7377671928da503f7fa7464dda74e3fb0c3147098f41afd78873004`）；APK SHA-256：`a85a5ad43189dfff18f484ee83bf2a30fb9083ea29e055de27c64b65da500d4b`


## 目录

- `app/` Android 客户端（Kotlin + Jetpack Compose）
- `engine/` Go 桥接层，通过 gomobile 绑定成 AAR
- `third_party/tsubasa/` 内置的 tsubasa 源码（含 Android TUN 补丁）
- `server/install.sh` VPS 安装 + 链接生成脚本
- `ci/build.yml` GitHub Actions 工作流模板（复制到 `.github/workflows/build.yml` 即可启用）

## VPS 一键安装

要求：Linux x86_64/arm64、root、systemd、TUN 设备。脚本默认安装 Debian/Ubuntu 依赖，也支持 dnf/yum 的依赖安装。

```bash
curl -fsSL https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/server/install.sh | sudo bash
```

脚本启动后会交互询问并行路径数、节点 UDP 端口和是否启用端口跳跃：并行路径默认 4，节点端口默认 15300，端口跳跃默认不启用；启用跳跃时再询问连续端口数（1–64，默认 8）。非交互模式可用 `--paths N`、`--port PORT`、`--port-hop N` 或 `--no-port-hop` 显式指定。

不传 `--host` 时脚本会访问公网 IP 查询服务自动识别本机公网地址；多出口、NAT 或需要域名时再显式指定：

```bash
curl -fsSL https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/server/install.sh | sudo bash -s -- --host vpn.example.com
```

也可以先 `git clone` 仓库再运行 `sudo bash server/install.sh`。脚本结束时会直接打印一条 `tsubasa://import/v1/...` 节点链接。

常用参数：

```text
--host NAME_OR_IP     客户端连接地址（缺省时自动探测公网 IPv4）
--port PORT           节点 UDP 起始端口（默认 15300；不传时交互询问）
--port-hop N          启用端口跳跃，连续 N 个服务端端口（1..64，默认 8）
--no-port-hop         不启用端口跳跃（默认）
--name NAME           线路名称
--password PW         自定义密码；缺省生成 48 位十六进制密码
--new-password        重新生成密码（会作废之前的链接）
--paths N             客户端并行路径数（1..16）；不传时交互询问，回车默认 4
--fec / --no-fec      服务端 FEC 开关（默认开）
--faketcp / --no-faketcp 服务端 fake-TCP 开关（默认开，使用 -transport auto）
--obfs / --no-obfs    服务端混淆开关（默认开）
--no-fec、--no-obfs 只影响客户端链接和 server flags，需要和客户端配置一致
--wire-mtu 1452       线上 UDP 最大负载
--tun-mtu 1380        VPN TUN MTU
--show-link           只打印已生成的链接
--uninstall           停止并移除服务和二进制
```

端口跳跃说明：服务端会用 `-listen :起始端口-结束端口` 同时监听连续 UDP 端口；节点链接仍写起始端口，首次连接成功后客户端会自动发现端口范围，并在多个端口上保留额外路径、按丢包表现切换。无需更换节点链接。启用跳跃后请放行整个 UDP 端口范围；脚本会逐端口放行 ufw、按范围放行 firewalld，云安全组仍需手动放行。

脚本会：

1. 下载固定版本 `tsubasa-314.75-linux-<arch>.tar.gz` 并用官方 `SHA256SUMS-314.75` 校验；
2. 安装 `/usr/local/bin/tsubasa-tun`、`/usr/local/bin/tsubasa-vps`，并写入 `/etc/tsubasa/tun.env`（600）和 `/etc/tsubasa/install-state.json`（600）；
3. 写入 `/etc/systemd/system/tsubasa-tun.service`，使用 `-gateway`（自动配置 IP 转发/NAT）；
4. 放行常见防火墙（ufw/firewalld）的 UDP 端口或端口跳跃范围；开启 fake-TCP 时同时放行 TCP，云安全组也需放行 UDP+TCP；
5. 生成并打印 Android App 的 `tsubasa://import/v1/<base64url>`，保存到 `/etc/tsubasa/client-link.txt`（600）；同时生成 PC/yamabiko 的 `faketcp-auto` 链接，保存到 `/etc/tsubasa/client-link-pc.txt`（600）。

链接里包含登录密码，请按敏感凭据保管。脚本不会把链接或密码打印到 systemd 日志。

## PC 端 fake-TCP

服务端脚本默认写入 `-transport auto`，同时监听 UDP 和 TCP/fake-TCP。Android App 仍然使用 `client-link.txt` 中的 UDP 链接；PC/yamabiko 使用 `client-link-pc.txt` 中的 `transport=faketcp-auto` 链接。两者连接同一个服务端、同一个密码和端口。

服务端开启 fake-TCP 后需要同时放行 **UDP 和 TCP** 的对应端口；脚本会处理 ufw/firewalld，云安全组仍需手动放行。若同一 TCP 端口已被其他程序占用，tsubasa 会退回只监听 UDP，并在日志中提示。

## VPS 原地升级

安装脚本会把自身复制到 `/usr/local/bin/tsubasa-vps`，并写入 `/etc/tsubasa/install-state.json`（600），保存端口、路径数、端口跳跃、fake-TCP/auto、look、FEC、MTU、multi 和节点名称等不会因核心升级而改变的配置。密码仍只保存在 `/etc/tsubasa/tun.env`。

之后在原 VPS 上直接执行：

```bash
sudo tsubasa-vps upgrade
```

默认查询官方最新稳定核心并原地升级；也可以固定版本或强制重装：

```bash
sudo tsubasa-vps upgrade --version 314.75
sudo tsubasa-vps upgrade --latest
sudo tsubasa-vps upgrade --force
```

升级会：

1. 读取 `install-state.json` 和 `tun.env`，不重新询问端口、路径数、端口跳跃、look 和密码；
2. 下载并校验目标核心；
3. 备份旧二进制、systemd unit、密码和链接；
4. 替换核心并重启服务；
5. 失败自动回滚旧核心和旧配置；
6. 成功后用新版本刷新 `client-link.txt` 和 `serverCore`，端口和密码保持不变。

旧版本安装没有 `install-state.json` 时，新版脚本会从 `tun.env` 和 `client-link.txt` 自动还原配置；但第一次需要先下载一次新版 `install.sh` 并执行：

```bash
sudo bash install.sh upgrade
```

升级不会改动防火墙规则；已放行的 UDP 端口继续使用。App 版本不随服务端核心变化，本次 App 仍为 1.0.18。

## 一键卸载

```bash
curl -fsSL https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/server/uninstall.sh | sudo bash
```

脚本会先优雅停止 `tsubasa-tun`（由程序自行回收 `-gateway` 设置的 NAT/转发），然后移除 systemd 服务、二进制、`/opt/tsubasa`、UDP 防火墙规则、配置 `/etc/tsubasa` 和节点链接。想保留密码/链接时用 `--keep-config`：

```bash
curl -fsSL https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/server/uninstall.sh | sudo bash -s -- --keep-config
```

## App 使用

1. 安装 `dist/Tsubasa-<version>-arm64-release.apk`（或发给你的构建产物）；
2. 打开 App，进入「节点」页，点右上角「导入」→ 粘贴链接 → 导入；
3. 选中线路，点圆形电源按钮；首次会弹出 Android VPN 授权；
4. 点线路右侧的铅笔图标可以修改节点名称，保存后列表和主卡片立即更新；
5. 主卡片下方的“分应用代理”条带可设置“全部 / 仅所选 / 排除所选”，勾选需要路由或绕过的应用；修改后断开重连生效；
6. 弹出通知权限（Android 13+）用于显示连接中的前台服务通知。

注册了 `tsubasa://import` deep link：终端/浏览器里点链接也能打开 App 并预填导入框。链接本身是明文 Base64 的 JSON，不是加密数据；App 只保存在应用私有 SharedPreferences，`allowBackup=false`，不会写日志。

## 黑白极简主题

界面改为纸白/墨黑配色：去掉蓝紫渐变、彩色大圆和悬浮阴影，用字号、字重、留白与 1px 分隔线组织信息。运行页以大号延迟数字为视觉中心，下面压缩为健康分、丢包/FEC/传输指标带、细线速率图、累计流量和多路径轨道；节点页使用黑底反色的连接面板和单选线路行；设置页按“连接 / 通用 / 关于”分组为扁平列表。深色模式整体反转，节点面板在深色下变为白底黑字。

三页底部导航为“运行 / 节点 / 设置”，外观支持浅色、深色、跟随系统，默认浅色；设置子页（日志、参数、版本、关于）保持原有功能并沿用黑白配色。

## 线路切换

已连接或正在连接时，点击另一条线路会自动停止旧引擎并连接新线路，选中状态和节点同步切换。

## 设置与客户端更新

设置页会显示 App 版本和当前内置的 tsubasa 核心版本，并可检查官方最新核心。客户端更新清单为仓库根目录的 `update.json`：发现新版客户端时，页面会下载对应 APK、校验 SHA-256 并调起 Android 系统安装器。核心和桥接代码仍需随 APK 构建后发布，更新是完整 App 更新。

## 网络切换与自动重连

服务监听 Wi-Fi/蜂窝物理网络变化，网络切换后去抖 1.5 秒并自动重连当前线路；引擎异常退出时最多自动重试 2 次。用户主动断开、切换线路或系统撤销 VPN 权限时不会触发自动重连。

## 连接诊断

连接日志带时间戳并持久化到应用私有目录，重启后仍可查看；日志页支持复制和系统分享。Go 引擎在启动、TCP 流请求和 gVisor 泵线程加入 panic 恢复，避免单个异常直接带崩进程。Java 崩溃仍由 CrashLog 记录并在主页提示。

## 服务端核心

VPS 安装脚本固定下载 tsubasa `314.75`，生成的 `tsubasa://` 链接会携带 `serverCore` 字段。设置 → 版本信息会显示服务端核心；旧链接没有该字段时显示“未知（旧链接）”，服务端与客户端核心不一致时会给出提示。

## IPv6 与线路参数

长按线路卡片进入“编辑参数”，可单独调整线路名称、路径数、FEC、HARQ、混淆、Wire/TUN MTU、DNS、keepalive、端口跳跃、PMTU、路径校准、乱序恢复和 IPv6。关闭“屏蔽 IPv6”后启用双栈；连接参数页会显示当前 IPv6 状态。修改已连接线路的参数后，重连生效。

## 快捷操作

- 系统快捷设置中可添加 Tsubasa 磁贴，一键连接/断开当前线路。
- 设置 → 快捷操作可开启“开机自动连接”；需要已授予 VPN 权限。
- 连接通知显示当前线路、延迟和实时下行速率。
- 分应用代理支持搜索、全选、反选，以及按名称/最近更新排序。

## 外观

设置 → 外观支持“浅色”“深色”“跟随系统”，选择后立即生效并持久化；状态栏/导航栏图标会随主题切换。

## 简约运行遥测页

App 默认进入“运行”页，使用大面积留白和细分隔线展示：当前/最低延迟、链路评分、应用层丢包、公网丢包、FEC 补回、传输通道/PMTU、实时上下行速率、累计流量和多路径轨道。底部导航为“运行 / 节点 / 设置”，原连接按钮移入“节点”页的反色连接面板。

为了支持这些指标，Go 引擎统计新增 `sent`、`maxWire`、`jitterMs`，并保留 `recovered`、`paths` 等字段。应用从 peer sent 与 delivered 计算应用层丢包，从 recovered 与丢包前后计数计算 FEC 补回率；无法获得的数据显示 `—`，不伪造数值。

## 核心 314.75 升级

App 内置核心与 VPS 脚本已同步到 tsubasa **314.75**。314.75 保持 310/312/313/314 协议兼容，包含 314.03 的安全修复、多端口和困难网络改进、fake-TCP 上传性能提升，以及 314.67–314.75 的会话恢复、多客户端公平和 CPU 优化。Android 仍使用 UDP + QUIC look，服务端默认 `-transport auto`（UDP + fake-TCP），并保留可选 `--multi`。

## P2：QUIC 伪装、链路质量与省电

- **QUIC look**：VPS 脚本支持 `--look quic --look-site HOST:PORT`，交互安装也会询问；服务端以 `-look quic -look-site` 启动，节点链接携带 `look` 和 `lookName`。App 线路编辑里可开启 QUIC 伪装并填写 look 域名；旧链接缺少 lookName 时客户端会使用 `www.cloudflare.com` 作为默认值，服务端脚本也会自动补全。QUIC 伪装与混淆互斥。
- **非 root 限制**：Android 客户端只支持 UDP transport 上的 QUIC look。服务端可以默认开启 fake-TCP 给 PC/yamabiko 使用；Android 非 root 端仍不会发起 fake-TCP。fake-TCP/TLS look 需要 raw socket/streams。
- **链路质量**：服务统一每 2 秒采样一次引擎统计，主页、通知和设置 → 连接参数共享结果。连接参数页显示当前/最小 RTT、丢包率、活跃路径、实时下行、带宽估算、累计流量、安全握手和逐路径明细。
- **端口跳跃**：链接新增 `serverPorts`，连接参数显示服务端连续端口范围。
- **自适应重连**：网络切换后去抖重连，引擎异常重试采用 1.5 秒 / 3 秒退避。
- **省电**：设置 → 快捷操作新增省电模式，锁屏后将统计频率降到 10 秒；提供系统电池优化入口。Doze/省电模式/长时间锁屏仍需真机专项验证。

## 构建

每次发布前先递增版本号（同时更新 `versionCode` 和语义化 `versionName`），并确保 GitHub Release tag 与 `versionName` 一致。自动构建脚本会递增版本、构建签名 release APK、校验签名并生成 `dist/update.json`：

```bash
./scripts/build-release.sh --bump
```

如果只需要构建当前版本：

```bash
./scripts/build-release.sh
```

本地没有配置 `TSUBASA_KEYSTORE*` 时，release 构建会沿用当前安装证书，保证已有用户可覆盖升级。CI 或正式发布可通过环境变量注入固定 keystore：

```bash
export TSUBASA_KEYSTORE=/path/to/release.keystore
export TSUBASA_KEYSTORE_PASSWORD=...
export TSUBASA_KEY_ALIAS=...
export TSUBASA_KEY_PASSWORD=...
```

要求：Go 1.27.5、Android SDK（platform 37.1 / build-tools 37.0.0）、JDK 17、Gradle（wrapper 会下载）、NDK 30.x（仅重新生成 AAR 时需要）。

仓库已带有构建好的 `app/libs/tsubasa-engine.aar`（仅 arm64-v8a）。直接构建调试 APK：

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
```

重新生成 Go AAR（x86_64 Linux/CI 环境）：

```bash
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_NDK_HOME=/path/to/android-sdk/ndk/30.0.16248370
go install golang.org/x/mobile/cmd/gomobile@latest
go install golang.org/x/mobile/cmd/gobind@latest
cd engine
go mod tidy
gomobile bind -target=android/arm64 -androidapi=26 \
  -javapkg=com.tsubasa.android -o ../app/libs/tsubasa-engine.aar .
```

也可以把 `ci/build.yml` 复制为 `.github/workflows/build.yml` 后使用 GitHub Actions 构建；需要在仓库 Secrets 配置 `TSUBASA_KEYSTORE_BASE64`、`TSUBASA_KEYSTORE_PASSWORD`、`TSUBASA_KEY_ALIAS`、`TSUBASA_KEY_PASSWORD`。

## 安全与行为说明

- 所有 tsubasa 出站 socket 都会在 connect 前通过 JNI 回调到 `VpnService.protect(fd)`，避免 VPN 回环。
- 服务器域名在 VPN 启动前解析成 IP，引擎只接收 IP:port；后续不需要客户端侧 DNS（域名流量的 DNS 走隧道到 VPS）。
- TUN 同时创建 IPv4/IPv6 route；`BlockIPv6` 在客户端本地拒绝 IPv6，引导应用回退 IPv4，避免 IPv6 绕过隧道。
- 客户端仍只支持 UDP transport；QUIC look 已支持，fake-TCP/TLS look 需要 raw socket/streams，非 root Android 暂不启用；二维码扫描、多客户端订阅会在后续版本完善。
- 服务端启用 `-streams` 后，Android 客户端的 TCP 连接会经 gVisor 用户态栈转为 tsubasa streams，绕过 packet 模式下 TCP-over-TCP 的拥塞与重传问题；服务端未启用 `-streams` 时自动回退到 packet 模式。DNS/QUIC/UDP 与 ICMP 始终走 packet 模式。
- 当前 release 构建沿用既有安装证书以支持覆盖升级；更换签名证书后需要卸载重装。

## 许可证

tsubasa 与 yamabiko 使用 **PolyForm Noncommercial 1.0.0**（源码可用、非开源许可证）。本项目整体按其非商业条款发布；商业使用需要向原作者取得单独的授权。分发时请保留 `LICENSE`、`NOTICE` 以及 `third_party/tsubasa` 中的许可证和声明文件。
