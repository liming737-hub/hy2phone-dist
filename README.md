# Hy2Phone — 手机 hysteria2 代理出口

把安卓手机变成 hysteria2 代理服务端：外部流量经由「frps 中转 → frp 隧道 → 手机」，
以**手机的网络出口 IP** 访问互联网。APK 控制代理服务的启停，并显示/复制代理链接。

## 架构

```
客户端 → VPS 上的 frps (UDP 24443) ──frp 隧道──> 手机 frpc → 127.0.0.1:34443 (hysteria2) → 手机出口
```

## 前置条件（一次性部署，与 APK 无关）

1. **手机侧 frpc**：需有指向 frps 的 UDP 转发条目，例如 `frpc-cn.toml`：

   ```toml
   [[proxies]]
   name = "phj110-hy2"
   type = "udp"
   localIP = "127.0.0.1"
   localPort = 34443      # 与 APK 中「本机监听端口」一致
   remotePort = 24443     # 与 APK 中「服务器端口」一致
   ```

2. **frps 所在 VPS**：安全组/防火墙放行 UDP 24443。

## APK 使用

1. 从 [Releases](../../releases) 下载安装 APK
2. 打开 App，点「启动代理服务」
3. 点「复制链接」，得到形如：

   ```
   hysteria2://<密码>@<服务器地址>:<端口>/?insecure=1&sni=www.bing.com#Phone-HY2
   ```

4. 导入任意 hysteria2 客户端（v2rayN / NekoBox / sing-box / Streisand 等）即可使用

## 配置项说明

| 项 | 默认 | 说明 |
|---|---|---|
| 服务器地址 | `47.108.148.243` | frps 的公网入口（客户端实际连接的地址） |
| 服务器端口 | `24443` | frps 上 UDP 转发端口（frpc remotePort） |
| 本机监听端口 | `34443` | 手机上 hysteria2 的监听口（frpc localPort） |
| SNI 伪装域名 | `www.bing.com` | TLS 伪装（证书是自签的，链接里 insecure=1） |
| 认证密码 | 首次启动随机生成 | hysteria2 password 认证 |
| 链接备注名 | `Phone-HY2` | 分享链接 `#` 后的名字 |

## 技术要点

- hysteria2 官方 arm64 静态二进制以 `libhy2.so` 形式打包进 `jniLibs/arm64-v8a/`，
  安装时随原生库解压到 `nativeLibraryDir`（可执行，绕过 Android 10+ 对应用私有目录的 exec 限制）
- 构建时在 CI 下载二进制，源码仓库不含二进制（见 `.github/workflows/build.yml`）
- 服务在前台 Service 中运行，持 PARTIAL_WAKE_LOCK 防休眠
- 无 AndroidX 依赖，纯框架 API，minSdk 26 / targetSdk 34

## 本地构建

```bash
mkdir -p app/src/main/jniLibs/arm64-v8a
curl -sL -o app/src/main/jniLibs/arm64-v8a/libhy2.so \
  https://github.com/apernet/hysteria/releases/download/app/v2.14.1/hysteria-linux-arm64
gradle assembleRelease   # 输出 app/build/outputs/apk/release/app-release.apk（debug 签名）
```

## 注意

- 手机端的 frpc 不在本 APK 管理范围内（通常手机已有 frpc 常驻，如 Termux 环境）
- 长时间运行消耗流量与电量，注意运营商流量套餐
- 代理出口为手机当前网络的 IP（WiFi 则为宽带 IP，移动数据则为蜂窝 IP）
