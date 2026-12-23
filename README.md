# Tsubasa Android

<p align="center"><img src="branding/logo.png" width="200" alt="Tsubasa logo"></p>

一个独立的 Android VPN 客户端，使用 [tsubasa](https://github.com/AFK-in-RL/tsubasa) 的 UDP FEC 隧道作为传输层；配套 VPS 一键脚本会安装服务端并生成 `tsubasa://` 链接，App 里粘贴或直接打开链接即可导入。

当前为 **MVP**：非 root、UDP transport、FEC、混淆、全流量 VPN。服务端启用 `-streams` 时，Android 端用 gVisor 用户态 TCP 栈把 TCP 连接转成 tsubasa streams，UDP/ICMP 仍走 packet 模式；协议实现来自 vendored 的 tsubasa `v310.29`（wire protocol 2）。

## 品牌资源

- `branding/logo.png`：1024×1024 PNG 版本
- `branding/logo-original.jpg`：上传的设计原稿
- `branding/logo-mark.png`：App 头部和空状态使用的裁切版本

## 下载 APK

- **当前版本：1.0.4（versionCode 31033）**
- 仓库内直接下载：[Tsubasa-1.0.4-arm64-debug.apk](Tsubasa-1.0.4-arm64-debug.apk)
- GitHub Release：[v1.0.4](https://github.com/zihaocx/tsubasa-android/releases/tag/v1.0.4)
- 平台：Android 8.0+，arm64-v8a
- 签名：Debug；SHA-256：`ee06ad5360f020feb75e6abe7c7abc7779bbe36138e76a05823a76c844041bd5`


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

脚本启动后会交互询问并行路径数（1–16，直接回车默认 4）。同样支持非交互模式，传 `--paths N` 即可跳过询问。

不传 `--host` 时脚本会访问公网 IP 查询服务自动识别本机公网地址；多出口、NAT 或需要域名时再显式指定：

```bash
curl -fsSL https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/server/install.sh | sudo bash -s -- --host vpn.example.com
```

也可以先 `git clone` 仓库再运行 `sudo bash server/install.sh`。脚本结束时会直接打印一条 `tsubasa://import/v1/...` 节点链接。

常用参数：

```text
--host NAME_OR_IP     客户端连接地址（缺省时自动探测公网 IPv4）
--port 15300          UDP 端口
--name NAME           线路名称
--password PW         自定义密码；缺省生成 48 位十六进制密码
--new-password        重新生成密码（会作废之前的链接）
--paths N             客户端并行路径数（1..16）；不传时交互询问，回车默认 4
--fec / --no-fec      服务端 FEC 开关（默认开）
--obfs / --no-obfs    服务端混淆开关（默认开）
--no-fec、--no-obfs 只影响客户端链接和 server flags，需要和客户端配置一致
--wire-mtu 1452       线上 UDP 最大负载
--tun-mtu 1380        VPN TUN MTU
--show-link           只打印已生成的链接
--uninstall           停止并移除服务和二进制
```

脚本会：

1. 下载固定版本 `tsubasa-310.29-linux-<arch>.tar.gz` 并用官方 `SHA256SUMS-310.29` 校验；
2. 安装 `/usr/local/bin/tsubasa-tun` 和 `/etc/tsubasa/tun.env`（600）；
3. 写入 `/etc/systemd/system/tsubasa-tun.service`，使用 `-gateway`（自动配置 IP 转发/NAT）；
4. 放行常见防火墙（ufw/firewalld）的 UDP 端口，云安全组仍需手动放行；
5. 生成并打印 `tsubasa://import/v1/<base64url>`，同时保存到 `/etc/tsubasa/client-link.txt`（600）。

链接里包含登录密码，请按敏感凭据保管。脚本不会把链接或密码打印到 systemd 日志。

## 一键卸载

```bash
curl -fsSL https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/server/uninstall.sh | sudo bash
```

脚本会先优雅停止 `tsubasa-tun`（由程序自行回收 `-gateway` 设置的 NAT/转发），然后移除 systemd 服务、二进制、`/opt/tsubasa`、UDP 防火墙规则、配置 `/etc/tsubasa` 和节点链接。想保留密码/链接时用 `--keep-config`：

```bash
curl -fsSL https://raw.githubusercontent.com/zihaocx/tsubasa-android/main/server/uninstall.sh | sudo bash -s -- --keep-config
```

## App 使用

1. 安装 `app/build/outputs/apk/debug/app-debug.apk`（或发给你的构建产物）；
2. 打开 App，点右上角 `+` → 粘贴链接 → 导入；
3. 选中线路，点圆形电源按钮；首次会弹出 Android VPN 授权；
4. 点线路右侧的铅笔图标可以修改节点名称，保存后列表和主卡片立即更新；
5. 主卡片下方的“分应用代理”条带可设置“全部 / 仅所选 / 排除所选”，勾选需要路由或绕过的应用；修改后断开重连生效；
6. 弹出通知权限（Android 13+）用于显示连接中的前台服务通知。

注册了 `tsubasa://import` deep link：终端/浏览器里点链接也能打开 App 并预填导入框。链接本身是明文 Base64 的 JSON，不是加密数据；App 只保存在应用私有 SharedPreferences，`allowBackup=false`，不会写日志。

## 构建

每次发布前先运行下面的脚本递增版本号（同时更新 `versionCode` 和语义化 `versionName`），并确保 GitHub Release tag 与 `versionName` 一致：

```bash
python3 scripts/bump-version.py
```

要求：Go 1.27.3、Android SDK（platform 37.1 / build-tools 37.0.0）、JDK 17、Gradle（wrapper 会下载）、NDK 30.x（仅重新生成 AAR 时需要）。

仓库已带有构建好的 `app/libs/tsubasa-engine.aar`（仅 arm64-v8a）。直接构建 APK：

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

也可以把 `ci/build.yml` 复制为 `.github/workflows/build.yml` 后使用 GitHub Actions 构建。

## 安全与行为说明

- 所有 tsubasa 出站 socket 都会在 connect 前通过 JNI 回调到 `VpnService.protect(fd)`，避免 VPN 回环。
- 服务器域名在 VPN 启动前解析成 IP，引擎只接收 IP:port；后续不需要客户端侧 DNS（域名流量的 DNS 走隧道到 VPS）。
- TUN 同时创建 IPv4/IPv6 route；`BlockIPv6` 在客户端本地拒绝 IPv6，引导应用回退 IPv4，避免 IPv6 绕过隧道。
- 第一版只支持 UDP transport。fake-TCP、QUIC look、二维码扫描、多客户端订阅会在后续版本完善。
- 服务端启用 `-streams` 后，Android 客户端的 TCP 连接会经 gVisor 用户态栈转为 tsubasa streams，绕过 packet 模式下 TCP-over-TCP 的拥塞与重传问题；服务端未启用 `-streams` 时自动回退到 packet 模式。DNS/QUIC/UDP 与 ICMP 始终走 packet 模式。
- 自签 Debug APK 和正式发行版签名不同；与其它包名/签名版本不能覆盖安装。

## 许可证

tsubasa 与 yamabiko 使用 **PolyForm Noncommercial 1.0.0**（源码可用、非开源许可证）。本项目整体按其非商业条款发布；商业使用需要向原作者取得单独的授权。分发时请保留 `LICENSE`、`NOTICE` 以及 `third_party/tsubasa` 中的许可证和声明文件。
