# tsubasa Android TCP streams 提速方案（Windows 客户端参考）

状态：已在 Android 版 `1.0.6` 实现并通过实机速度验证。本文说明问题、架构、接入点、实现细节、坑和 Windows 端迁移建议。**核心不是调参，而是把 TCP 从 packet 隧道切换到 tsubasa streams。**

## 1. 结果

- 同一 VPS、Android 手机、4G/5G 网络下：
  - 改前：packet 模式，下载上限约 **70 Mbps**，起速慢。
  - 改后：streams 模式，实测下载 **226.26 Mbps**，延迟约 239 ms，抖动 18 ms（China Mobile 5G → San Jose）。
- 连接日志出现 `TCP streams mode enabled` 后，App 稳定不再闪退。
- 参考实现版本：Android `1.0.6`，tsubasa vendored `v310.29`（wire protocol 2）。

## 2. 根因：packet 模式的 TCP-over-UDP

旧实现是 `relay.NewTunClient(dev, ...)` 的 packet 模式：

- TUN 里的整个 IP 包（包括 TCP 包）直接作为隧道负载。
- tsubasa 外层是 UDP，提供 FEC 但不提供 TCP 式可靠重传。
- 用户态看到的 TCP 是“隧道内的 TCP”：一旦外层 UDP 丢包/乱序/高延迟，内层 TCP 会触发重传和拥塞窗口下降，造成起速慢、吞吐上不去。
- 服务端即使开了 `-streams`，只有客户端协商并使用 streams 才会生效。`tsubasa-tun` 客户端本身是 packet 模式；改 MTU、paths、FEC、obfs、hop 都无法改变这一根因。

官方文档也写明：streams 由具备自身 TCP/IP 栈的客户端（介绍里点名 yamabiko）使用；服务端 `-streams` 只负责接收。

## 3. 目标架构

```
本地 App 的 IP 包
   │
   ├─ IPv4 TCP（完整、未分片）
   │      ↓
   │  用户态 TCP 栈（gVisor）
   │  每个 TCP 连接 ←→ client.OpenStream(dest:port)
   │      实际上升为 tsubasa streams，服务端代理建立真正的 TCP
   │
   └─ UDP / QUIC / ICMP / 其他（IPv4，含分片 TCP）
          ↓
      原 packet 模式隧道（relay.NewTunClient）
```

要点：

1. 仅当服务端协商出 `crypto.CapStream` 时才启用 streams；否则全部走原 packet 模式，无回归。
2. TCP 连接在客户端由 gVisor 终止；通过 `relay.Client.OpenStream(target)` 打开一条到服务端的流，由服务端连接真正目标。
3. 其余协议继续 packet 模式，避免重写 UDP/ICMP。
4. 服务端已经需要 `-streams`。Android 的 `server/install.sh` 已带该参数，无需改 VPS 配置。

## 4. 服务端

使用 tsubasa v310.29 的 `tsubasa-tun`：

```bash
tsubasa-tun -mode server -listen :15300 -tun-addr 10.9.0.1/24 -gateway -fec -streams
```

- `-streams`：服务端声明 `CapStream`，接收 stream 连接并从出口发起 TCP。
- 老客户端仍可走 packet 模式，互不影响。
- 客户端默认协商 `crypto.Capabilities` 包含 `CapStream`；无需额外客户端侧开关，只要判断 `client.StreamsAvailable()`。

## 5. Android 参考实现

### 5.1 文件

- `engine/tcpstreams.go`：TCP 分流路由器 + gVisor 用户态 TCP 栈 + `OpenStream` 代理
- `engine/engine.go`：接入 router、传入 `tunMtu`、启动顺序、日志
- `app/src/main/java/com/tsubasa/android/vpn/TsubasaVpnService.kt`：配置 JSON 增加 `tunMtu`
- `server/install.sh`：服务端带 `-streams`
- 上游已有接口参考：
  - `third_party/tsubasa/relay/tun.go`（`PacketRouter` 分流）
  - `third_party/tsubasa/relay/streams.go`（`OpenStream`）
  - `third_party/tsubasa/internal/sitestack/sitestack.go`（gVisor 栈写法的老师）
  - `third_party/tsubasa/tun/tun_windows.go`（Windows/Wintun 适配，见第 8 节）

完整源码：<https://github.com/zihaocx/tsubasa-android>，Release v1.0.6，相关提交 `70d9c381127b884b9106d1137964a3f77c36e624`。

### 5.2 分流入口

tsubasa 的 `relay.Config.Router` 类型为 `relay.PacketRouter`：

```go
type PacketRouter interface {
    RouteOutbound(pkt []byte) (forward bool)
    RouteInbound(pkt []byte) (deliver bool)
}
```

`relay.NewTunClient` 内部使用 `TunPacketIO(dev, cfg)`；当 `cfg.Router != nil` 时，`routedApp` 会先询问 Router：

- `RouteOutbound(pkt)`：返回 `true` 才交给 packet 隧道；返回 `false` 表示 Router 已经消费掉（TCP 分流走这里）。
- `RouteInbound(pkt)`：返回 `false` 拦截服务端回包；Android 实现始终返回 `true`，因为 stream 数据不经过 packet 回包路径。

Android 判断：

```go
if r.client == nil || !r.client.StreamsAvailable() { return true } // 未协商 streams：原样走 packet
if len(pkt) < 20 || pkt[0]>>4 != 4 || pkt[9] != 6 { return true }   // 非 IPv4 TCP：原样走 packet
if pkt[6]&0x3f != 0 || pkt[7] != 0 { return true }                   // IPv4 分片：不拆流，避免半条流走 packet
r.inject(pkt)                                                       // 注入 gVisor
return false
```

细节：

- **buffer 复用**：TUN 读 buffer 会被复用，注入 gVisor 前必须复制一份 `append([]byte(nil), pkt...)`。
- 分片 TCP 留在 packet 模式，不能一条流一部分走 gVisor、一部分走 packet。
- 检查 `StreamsAvailable()` 而不是硬编码模式；未启用 `-streams` 服务端可无感回退。

### 5.3 gVisor 用户态 TCP 栈

初始化参数（Android `newTCPStreamRouter`）：

```go
st := stack.New(stack.Options{
    NetworkProtocols:   []stack.NetworkProtocolFactory{ipv4.NewProtocol},
    TransportProtocols: []stack.TransportProtocolFactory{tcp.NewProtocol},
})
ep := channel.New(512, uint32(mtu), "") // mtu 用真实 TUN MTU：Android 是 1380
st.CreateNIC(1, ep)
st.SetPromiscuousMode(1, true)
st.SetSpoofing(1, true)
st.SetRouteTable([]tcpip.Route{{Destination: header.IPv4EmptySubnet, NIC: 1}})

sack := tcpip.TCPSACKEnabled(true)
cc := tcpip.CongestionControlOption("cubic")
moderate := tcpip.TCPModerateReceiveBufferOption(true)
rcv := tcpip.TCPReceiveBufferSizeRangeOption{Min: 4096, Default: 6 << 20, Max: 6 << 20}
```

- 设置 SACK、CUBIC、自动接收缓冲、6 MiB TCP 接收窗口。
- 最多 512 条并发 stream flow（通过带缓冲 channel 计数，满了回 RST）。
- gVisor 输出包在 `pump` goroutine 里用 `r.dev.Write(pkt)` 写回 TUN；和 packet 模式的 `WritePacket` 并发写同一 TUN，单次写入是按包原子的（Android 已验证）。

### 5.4 每个新 TCP 连接：OpenStream

gVisor `tcp.NewForwarder(st, 0, 512, onFlow)` 收到 SYN 后：

1. 申请 flow token。
2. **先读取并保存 `req.ID()`。**
3. `req.CreateEndpoint(&wq)` 完成握手。
4. 调用 `req.Complete(false)` 释放请求对象。
5. 从保存的 ID 得到目标：**`LocalAddress` + `LocalPort`**，格式化为 `IPv4:port`。
6. 调 `r.client.OpenStream(target)` 得到 `net.Conn`。
7. 用 `gonet.NewTCPConn(&wq, ep)` 作为本地 TCP 连接，与 stream 双向 `io.Copy`。

方向说明：gVisor 收到的是 App 发来的 SYN。对 gVisor 来说这是入站连接，所以 **`LocalAddress/LocalPort` 是 App 原本要访问的目标**；`RemoteAddress/RemotePort` 是手机/客户端源地址。打开 stream 要用前者。

代理要传播半关闭（对端写完后沿另一方向继续读），并在 router context 取消时关闭两端，避免 `Close()` 卡在空闲连接上。

> 关键坑（1.0.4 连接后闪退根因）：**不要先 `req.Complete(false)` 再调 `req.ID()`**。  
> gVisor 的 `Complete()` 会清空 `r.segment`，此后 `ID()` 取消引用会空指针 panic。Go 协程 panic 会直接终止整个客户端进程，Java 层崩溃捕获不到。正确顺序是 `id := req.ID()` → `CreateEndpoint` → `Complete(false)`。

简化骨架：

```go
func (r *tcpStreamRouter) onFlow(req *tcp.ForwarderRequest) {
    // token、CreateEndpoint 等...
    id := req.ID() // 必须在 Complete 之前
    target := net.JoinHostPort(id.LocalAddress.String(), strconv.Itoa(int(id.LocalPort)))
    ep, err := req.CreateEndpoint(&wq)
    if err != nil { req.Complete(true); return }
    req.Complete(false)

    go func() {
        local := gonet.NewTCPConn(&wq, ep)
        defer local.Close()
        stream, err := r.client.OpenStream(target)
        if err != nil { return }
        defer stream.Close()
        proxy(local, stream) // 双向 io.Copy + CloseWrite + ctx cancel
    }()
}
```

### 5.5 启动顺序与 MTU

- 先构造 router（gVisor 栈初始化，未启动流量）。
- 把 router 放入 `relay.Config{Router: router}`。
- `client := relay.NewTunClient(dev, servers, relayCfg, keepalive)`。
- 设置 `router.SetClient(client)`；**必须在 `client.Start` 之前设置**，这样读协程启动时 client 指针已就绪。
- 引擎把 profile 的 `tunMtu` 传入 Go 配置（JSON `tunMtu`，默认 1380）；gVisor 的 MTU 用 TUN MTU（1380），而不是示例代码里固定的 1500。线缆 MTU 仍由 tsubasa 的 `wireMtu` 管理。
- 连接成功后打印/记录模式：`client.StreamsAvailable()` 为真记 `TCP streams mode enabled`，否则记 `server -streams off: TCP stays in packet mode`，便于实机验证。

## 6. 验收与现象

- App 连接日志出现 `TCP streams mode enabled`。
- 下载速度测试（TCP）显著提升；Android 实测从 ~70 Mbps 到 **226.26 Mbps**。
- UDP/QUIC/ICMP 仍走 packet 模式。某些测速 App 用 UDP/QUIC 时不会体现 streams 加速；要用 TCP 测速或浏览器 HTTP(S) 下载对照。
- 长时间稳定性还需继续观察；Android 1.0.6 修复后连接/测速稳定。

## 7. Windows 客户端迁移

上游 tsubasa 已带 Windows Wintun 实现：`third_party/tsubasa/tun/tun_windows.go`。Windows 端可以复用本方案的 Go 核心，不需要 gomobile，也不依赖 Android 的 TUN fd。

推荐步骤：

1. 使用同一份 tsubasa v310.29（wire protocol 2），通过 `tun.Open(name)` 创建 Wintun 适配器（需要管理员权限，`wintun.dll` 放在 exe 同目录）。
2. 用 `relay.NewTunClient(dev, servers, cfg, keepalive)` 建立原 packet 隧道；复用现有 Windows 路由/DNS 配置。
3. 把 `engine/tcpstreams.go` 的 router 移植到 Windows Go 程序：
   - `relay.Config.Router = router`。
   - MTU 用 Windows TUN 适配器实际 MTU。
   - `router.SetClient(client)` 在 `client.Start` 前调用。
4. `tun.Device` 的 `Write` 可直接写 Wintun；gVisor 输出写同一个 Device。
5. 服务端 `tsubasa-tun` 保持 `-streams`。
6. 若 Windows 客户端的 vendored tsubasa 版本没有 `relay.Config.Router`/`PacketRouter`，回移该接口或采用等价分流层；优先复用上游 `tun_windows.go` 和 `relay.NewTunClient`，不要另写 UDP 隧道。
7. 先验证日志确认已协商 streams，再测 TCP 下载；可用 `client.StreamsAvailable()` 做设备端状态显示。

### Windows 端特别注意

- **不要把绕过 Wintun 的普通 SOCKS 代理当成完整方案**：它只能代理显式走代理的 App，不是全流量 VPN。若目标是全流量 VPN，必须让用户态 TCP 栈接管 TUN 中的 TCP。
- 仅用 `-paths`、FEC、混淆、hop、MTU 调整，无法解决 packet 模式的 TCP-over-UDP 根因。
- 若 Windows 端先上 Wintun packet 模式，也应保留 `StreamsAvailable()` 检测和回退，避免服务端没开 `-streams` 时 TCP 全断。
- Go panic 会直接结束进程；发布前把 `onFlow`、gVisor 读写等加入回归测试，Go 运行日志要能落盘。

## 8. 许可证

vendored tsubasa 及其衍生实现标记为 `PolyForm-Noncommercial-1.0.0`。Windows 客户端集成时遵守对应许可证。
