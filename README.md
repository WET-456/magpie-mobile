<div align="center">

<img src="site/public/img/icon-256.png" width="108" alt="Magpie Mobile">

# Magpie Mobile

### 把 Magpie 装进口袋 —— 原生 Android AI 网关与手机端 Agent 调度中枢

**统一管理你的订阅、中转站与 API Key，在本机暴露标准 OpenAI / Anthropic / Gemini `/v1` 网关。**<br>
**专为手机重构的 Material 3 Expressive 原生体验 · 手机端 Agent 一键自动接入 · 社区插件排行榜 · 实时动态路由舞台。**

[![Release](https://img.shields.io/github/v/release/zhsngchaojing-svg/magpie-mobile?label=Release&color=111111)](https://github.com/zhsngchaojing-svg/magpie-mobile/releases/latest)
[![Stars](https://img.shields.io/github/stars/zhsngchaojing-svg/magpie-mobile?style=flat&color=111111)](https://github.com/zhsngchaojing-svg/magpie-mobile/stargazers)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?logo=android&logoColor=white)](https://github.com/zhsngchaojing-svg/magpie-mobile/releases/latest)
[![Kotlin](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-7F52FF?logo=kotlin&logoColor=white)](#技术架构)
[![Upstream](https://img.shields.io/badge/Upstream-yetone%2Fmagpie-0A66C2)](https://github.com/yetone/magpie)
[![License](https://img.shields.io/badge/License-MIT-111111)](LICENSE)

> **如果 Magpie Mobile 对你有帮助，请点击右上角点亮一颗 ⭐ Star！**<br>
> 你的每一颗 Star 都是持续跟进上游 Magpie 更新、适配更多手机 Agent 与插件的最大动力 🙏

[立即下载正式版 APK](https://github.com/zhsngchaojing-svg/magpie-mobile/releases/latest) · [核心特性](#核心特性) · [Full 与 Lite 版本对比](#full-与-lite-版本对比) · [支持的手机端 Agent](#支持的手机端-agent) · [本地构建](#本地构建) · [致谢上游](#致谢与说明)

</div>

---

## 为什么做 Magpie Mobile？

桌面端 [Magpie](https://github.com/yetone/magpie) 非常强大，但直接把桌面 Web 控制台塞进手机屏幕并不好用：字体拥挤、桌面 CLI Agent（如 Claude Code / Codex）在手机上无法直接运行、后台保活容易被杀、操作也缺少移动端的手感。

**Magpie Mobile** 直接内嵌上游完整的 **Go 核心网关**（`libmagpie.so`）与可选 **Bun `1.5.0` 运行时**（`libmagpie_bun.so`），同时使用 **Jetpack Compose + Material 3 Expressive** 从零打造面向触屏的原生 Android 客户端：

- **全站干脆触控 + 首帧预加载**：启动动画播放期间并行预加载全部页面与图标，切换任意标签页零卡顿、零多余按压变暗反馈。
- **首次进入 5 页激活引导**：欢迎页 → 项目简介 → 开发者与交流群 → 通知/电池白名单/厂商自启一站式授权 → 就绪开始使用。
- **前台服务保活加固**：专用持久通知通道、`START_STICKY` 自恢复、唤醒锁、电池优化白名单与主流国产 ROM 自启引导。

---

## 核心特性

### 1. 手机端 Agent 一键自动接入（面向 Android 17+ 演进）
- 打开任意手机 Agent 开关时自动生成专属调用密钥并尝试自动写入/拉起接入，仅在无法静默写入时清晰弹窗并引导一键复制/导入。
- 优先采用 **Deep-Link / `RUN_COMMAND` IPC / `ai-provider:v1` 标准导入协议 / SAF 授权通道**，规避 Android 17+ 拦截跨应用裸写文件的限制。

### 2. 账号额度、每日签到与模型细粒度配置
- **供应商列表直接可见额度**：单行平铺展示账号余额、剩余额度进度条与「签到 / 已签到」胶囊，无需反复跳转「限制」页。
- **完整移植 Magpie 签到体系**：支持顶部「一键全部签到」、账号级手动签到、自动每日签到开关与近 7 天签到记录点。
- **独立模型设置页**：支持对中转站、官方 API 与插件订阅模型自定义开关、别名、定价及多账号容灾策略。

### 3. 插件市场排行榜、精细分类与完整生态
- **仿照桌面端 Magpie 插件榜单**：支持 **今日精选**（每日轮换）、**最多使用**、**最受欢迎**、**飙升趋势** 与 **本周下载榜**，支持已安装插件点赞（`♥`）。
- **6 大精细分类 + 多维筛选**：`全部` / `订阅` / `中间件` / `隐私` / `工具` / `页面` / `Agent`，支持按来源（社区 / 第三方 / GitHub）、排序（热门 / 获赞 / 名称）及「仅未装」快速过滤。
- **完整反代与扩展能力**：支持网页 OAuth（桌面 UA 自动抓取登录态）、插件参数 JSON 编辑、内置 15 项纯 Go 模块开关、以及 MCP 工具桥接（`/mcp/magpie/tools`）。

### 4. 实时动态路由舞台
- 仿照桌面端 Magpie 打造 **三列动画调度舞台**（手机 Agent → Magpie 喜鹊中枢 → 上游供应商）：平滑三次贝塞尔连线、持续流动虚线、请求/响应飞行光点、失败改道琥珀弧线与一键「重放 / 演示」。
- 支持多账号/多供应商**容灾路由组**，支持智能、顺序、轮询、用量等调度策略，故障自动无缝切换。

### 5. 全链路可观测性与隐私脱敏
- 实时统计 Token 用量、费用趋势、逐笔请求明细、会话聚合与订阅配速条。
- 内置请求前自动脱敏（API Key / 邮箱 / 手机号等替换为占位符，返回时无感还原）。
- 支持局域网共享（LAN）与 WebDAV 配置同步。

---

## Full 与 Lite 版本对比

前往 [Releases 页面](https://github.com/zhsngchaojing-svg/magpie-mobile/releases/latest) 按需下载正式签名安装包：

| 对比项 | **Full 完整版** (`com.magpie.mobile`) | **Lite 轻量版** (`com.magpie.mobile.lite`) |
| --- | --- | --- |
| 内嵌 Go 核心网关 (`libmagpie.so`) | ✅ 完整支持 (`arm64-v8a` + `x86_64`) | ✅ 完整支持 (`arm64-v8a` + `x86_64`) |
| 内嵌 Bun `1.5.0` 插件运行时 | ✅ 内置（懒加载，不装插件不占内存） | ❌ 关闭（`MAGPIE_BUN=none`） |
| API Key / 中转站 / 容灾路由组 / 脱敏 | ✅ 完整支持 | ✅ 完整支持 |
| 社区反代订阅插件（Trae / Kiro / Qoder 等） | ✅ 完整支持 | ⚠️ 需使用 Full 版 |
| 适用场景 | **绝大多数用户推荐** | 仅使用官方 API Key / 中转站，追求更小体积 |

> 支持 **Full 与 Lite 共存安装**（不同包名），正式版 APK 均经过独立 Release 签名并支持后续平滑覆盖升级。

---

## 支持的手机端 Agent

| 手机端 Agent | 自动接入方式 | 协议支持 |
| --- | --- | --- |
| **dsh-go** | 自动分配专属密钥 + 写入 / 复制 `cordis.patch.yml` | OpenAI / Anthropic / Gemini |
| **RikkaHub** | 一键生成 `ai-provider:v1` 标准配置载荷导入 | OpenAI / Anthropic / Gemini |
| **Cherry Studio** | 一键生成 `ai-provider:v1` 配置载荷导入 | OpenAI / Anthropic / Gemini |
| **Kelivo** | 一键生成 `ai-provider:v1` 配置载荷导入 | OpenAI / Anthropic / Gemini |
| **Chatbox** | 网关地址 + 专属 Key 快速接入 | OpenAI / Anthropic |
| **BotDrop / OpenClaw** | 优先 `RUN_COMMAND` IPC 无文件写入，回退 SAF 授权 | OpenAI / Anthropic |
| **Termux CLI** | 优先 Termux `RUN_COMMAND` IPC，支持 7 款 CLI 与 `skills/pull.sh` | Claude / Codex / Gemini / OpenCode 等 |
| **自定义 Agent** | 专属调用方密钥 + 局域网 / 本机 `/v1` 端点 | 标准 OpenAI / Anthropic / Gemini |

---

## 技术架构

```text
┌─────────────────────────────────────────────────────────────┐
│  Android App (Kotlin · Jetpack Compose · M3 Expressive)     │
│  ├─ 五大原生视图：Agent · 供应商 · 路由舞台 · 观测 · 更多/插件  │
│  ├─ AppPreloader：启动动画并行全量预加载 + 图标预热            │
│  ├─ MagpieDaemonService：前台常驻保活 + 通知栏实时状态         │
│  └─ AndroidCaExporter：导出系统受信任 CA 证书供 Go 校验 TLS    │
├─────────────────────────────────────────────────────────────┤
│  Embedded Magpie Go Core (libmagpie.so, arm64-v8a / x86_64) │
│  ├─ 本机网关 http://127.0.0.1:3425 (/v1/* + /api/* + /mcp/*)│
│  ├─ 4 处最小化 Android 适配补丁（完全保留上游桌面端兼容性）      │
│  └─ 懒加载 Bun 1.5.0 插件宿主 (libmagpie_bun.so, 仅 Full 版)  │
└─────────────────────────────────────────────────────────────┘
```

---

## 本地构建

### 前置条件
- Go `1.24+`（仓库当前验证环境：Go `1.27.5`）
- JDK `17` + Android SDK（API 35）+ Android NDK（用于编译 `x86_64` `CGO=1` 核心）

### 1. 编译双架构 Go 核心
```powershell
# Windows PowerShell
.\android\scripts\build-core.ps1
```
```bash
# macOS / Linux
./android/scripts/build-core.sh
```

### 2. 下载 Bun Android 运行时（仅 Full 版需要）
```powershell
.\android\scripts\fetch-bun.ps1
```

### 3. 构建正式签名 Release APK
通过环境变量或未纳入 Git 的 `android/keystore.properties` 提供签名信息：
```powershell
cd android
.\gradlew.bat testFullDebugUnitTest testLiteDebugUnitTest assembleFullRelease assembleLiteRelease
```
产物输出于：
- `android/app/build/outputs/apk/full/release/app-full-release.apk`
- `android/app/build/outputs/apk/lite/release/app-lite-release.apk`

---

## 分支说明

- **`mobile`（默认分支）**：Magpie Mobile Android 客户端源码、最小化 Go Android 适配补丁与构建脚本，定期同步合并上游更新。
- **`main`**：保持与上游 [`yetone/magpie`](https://github.com/yetone/magpie) `main` 同步，方便跟踪差异与后续 Rebase / Merge。

---

## 致谢与说明

- 本项目基于优秀的开源项目 **[yetone/magpie](https://github.com/yetone/magpie)** 移植与二次开发，核心网关、插件协议与路由引擎均归功于上游作者与社区贡献者；原桌面端说明保留于 [README.zh-CN.md](README.zh-CN.md)。
- 插件生态来自 **[magpie-community/plugins](https://github.com/magpie-community/plugins)** 与开源社区。
- 本项目遵循与上游一致的 [MIT License](LICENSE)。

<div align="center">

**觉得好用？顺手点一个 ⭐ Star 支持一下吧！**

[![Star this repo](https://img.shields.io/badge/⭐%20给项目点颗%20Star-magpie--mobile-111111?style=for-the-badge)](https://github.com/zhsngchaojing-svg/magpie-mobile)

</div>
