<div align="center">

<img src="site/public/img/icon-256.png" width="108" alt="Magpie Mobile">

# Magpie Mobile

### 把 Magpie 装进口袋 —— 原生 Android AI 网关与手机端 Agent 调度中枢

**统一管理你的订阅、社区插件、中转站与 API Key，在本机暴露标准 OpenAI / Anthropic / Gemini `/v1` 网关。**<br>
**专为手机重构的 Material 3 Expressive 原生体验 · `dsh-go` 零依赖桥接插件一键同步 · 实时路由舞台与上下文透视 · 社区插件排行榜。**

[![Release](https://img.shields.io/github/v/release/WET-456/magpie-mobile?label=Release&color=111111)](https://github.com/WET-456/magpie-mobile/releases/latest)
[![Stars](https://img.shields.io/github/stars/WET-456/magpie-mobile?style=flat&color=111111)](https://github.com/WET-456/magpie-mobile/stargazers)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?logo=android&logoColor=white)](https://github.com/WET-456/magpie-mobile/releases/latest)
[![Kotlin](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-7F52FF?logo=kotlin&logoColor=white)](#技术架构)
[![Upstream](https://img.shields.io/badge/Upstream-yetone%2Fmagpie-0A66C2)](https://github.com/yetone/magpie)
[![License](https://img.shields.io/badge/License-MIT-111111)](LICENSE)

> **如果 Magpie Mobile 对你有帮助，欢迎点击右上角点亮一颗 ⭐ Star！**<br>
> 你的每一颗 Star 都是持续跟进上游 Magpie 更新、适配更多手机 Agent 与插件生态的最大动力 🙏

[立即下载正式版 APK](https://github.com/WET-456/magpie-mobile/releases/latest) · [界面预览](#实测界面预览) · [核心特性](#核心特性) · [支持的手机端 Agent](#支持的手机端-agent) · [版本说明](#版本说明) · [本地构建](#本地构建) · [致谢上游](#致谢与说明)

</div>

---

## 实测界面预览

> 以下全部截图均来自 Android 15（API 35）实测构建，支持系统浅色 / 深色主题无缝切换。

<div align="center">

| 手机端 Agent 接入中枢 | `dsh-go` 桥接插件一键导出 | 插件市场与排行榜 | 自适应插件独立页面 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01-agents-home.png" width="210" alt="Agent 主页"> | <img src="docs/screenshots/02-dshgo-bridge.png" width="210" alt="dsh-go 插件接入"> | <img src="docs/screenshots/03-plugins-market.png" width="210" alt="社区插件市场"> | <img src="docs/screenshots/04-plugin-page.png" width="210" alt="插件页面"> |

| 实时动态路由舞台 | 上下文窗口 Treemap 透视 | 请求明细与容灾路由组（浅色） | 请求明细与容灾路由组（深色） |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/05-routing-live.png" width="210" alt="实时动态路由舞台"> | <img src="docs/screenshots/06-routing-context.png" width="210" alt="上下文窗口 Treemap"> | <img src="docs/screenshots/07-routing-groups-light.png" width="210" alt="路由请求与路由组浅色"> | <img src="docs/screenshots/08-routing-groups-dark.png" width="210" alt="路由请求与路由组深色"> |

</div>

---

## 为什么做 Magpie Mobile？

桌面端 [Magpie](https://github.com/yetone/magpie) 非常强大，但把桌面 Web 控制台直接塞进手机屏幕既拥挤也不顺手：桌面 CLI Agent 在手机上无法直接运行、后台容易被系统冻结、触屏操作缺少移动端手感。

**Magpie Mobile** 直接内嵌上游完整的 **Go 核心网关**（`libmagpie.so`）与 **Bun `1.5.0` 插件运行时**（`libmagpie_bun.so`，懒加载、不装插件零常驻内存），并用 **Jetpack Compose + Material 3 Expressive** 从零打造原生 Android 客户端：

- **全站干脆触控 + 启动并行预加载**：极简小鸟启动动画期间并行预加载全部页面、图标与插件离线索引，切换任意标签页与进入插件中心零卡顿、零多余按压变暗反馈。
- **首次进入 5 页激活引导**：欢迎页 → 项目简介 → 开发者与社区入口 → 通知 / 电池白名单 / 厂商锁后台一站式授权 → 就绪开始使用。
- **前台服务保活加固**：专用持久通知通道、`START_STICKY` 自恢复、唤醒锁、电池优化白名单与主流国产 ROM 锁后台直达，避免切到 `dsh-go` 等客户端后本机网关超时断连。

---

## 核心特性

### 1. 手机端 Agent 一键接入（面向 Android 17+ 演进）
- **`dsh-go` 专属轻量桥接插件（`dsh-magpie-bridge` `0.3.0`）**：代码精简 33%（仅 ~12 KB gzip 零依赖纯 ESM），采用 HTTP/HTTPS 长连接复用 + 空闲断连零退避重放 + 零定时器抖动 SSE 流解析 + 模型元数据预缓存与并发多模态图片解析；在 Magpie 内一键导出预配置 `.tgz` 插件包，在 dsh-go「插件 → 从文件安装」导入即可免填参数自动同步全部模型，完整携带思考强度（`reasoning_levels`）、上下文长度、视觉多模态与默认模型跟随，兼容 Android 17+ 存储限制。
- **多款主流开源手机 Agent 原生适配**：支持 `dsh-go`、`RikkaHub`、`Cherry Studio`、`Kelivo`、`Chatbox`、`BotDrop / OpenClaw`、`Termux CLI` 与自定义 Agent；已完成接入的 Agent 自动切换为「配置」入口，展开即可直接复制干净参数。

### 2. 桌面同款实时路由舞台、上下文透视与发线分组卡
- **真实调用动态路由舞台**：空闲时仅呈简洁的 `56dp` 圆角方形 Magpie 图标中枢；真实调用触发时，展示 `Agent → Magpie 中枢 → 供应商 / 账号` 双区虚线轨道与振翅喜鹊飞行动画，支持点击「全部重放」回看调用轨迹。
- **上下文窗口（Context Window）实时透视**：完整移植桌面端 **Treemap 树图 / 20×10 格子视图**，分色展示系统提示词、工具定义、会话内容、上游附加与剩余空间，支持点击钻取「内容」明细、多轮「本会话」时间轴拖拽与活跃会话切换。
- **统一连体发线分组视觉**：请求记录（支持「实时 / 今天 / 更早日期」、「按请求 / 按会话」、自定义指标与单笔详情）、账号与密钥状态、容灾路由组均采用连体圆角卡片 + 左右内缩 `0.6dp` 细发线分隔，浅色 / 深色模式通透利落。

### 3. 账号管理内直显额度、每日签到与模型细粒度设置
- **账号管理页直接查看额度与签到**：无需再跳转到「用量 → 限制」，在具体供应商的「账号」管理页中即可直接看到紧凑排布的各额度窗口进度条、重置倒计时与「今日已签到」状态，并支持单账号并发、用量上限 %、备注名、暂停/切换首选与手动刷新。
- **完整移植 Magpie 签到体系**：支持顶部「一键全部签到」、单账号手动签到、自动每日签到开关与历史签到记录点。
- **独立模型设置页**：紧凑分组布局，无论官方 API、中转站还是订阅插件，均可自由开关暴露模型、自定义别名 / ID 映射、上下文与输出上限、思考档位、自定义定价与高级覆写。

### 4. 社区插件排行榜、本地导入与自动更新
- **离线后台索引秒开**：插件目录与搜索排序在后台线程预建索引并缓存，进入插件市场与切换分类零掉帧。
- **完整榜单与精准过滤**：内置 **今日精选**、**排行榜**（最多使用 / 最受欢迎 / 飙升趋势 / 本周下载），细分为 `全部 / 订阅 / 中间件 / 隐私 / 工具 / 页面 / Agent` 分类；内置精准桌面插件筛选引擎（自动识别本机 IDE/CLI/浏览器/Docker 依赖插件并标注原因，不误伤云端/双模式插件），右上角可随时一键显隐桌面插件。
- **从本地导入插件（兼容 Android 17+ SAF）**：点击插件页右上角 `+` 可直接输入 npm / GitHub 插件或「从本地安装」，支持 `.tgz` / `.tar.gz` / `.zip` 压缩包及单文件 `.js` / `.mjs` / `.cjs` / `.ts` 插件本地导入。
- **应用 & 插件自动检查与静默更新**：支持按周期（`6 / 12 / 24 小时`）静默检查 GitHub Releases 新版本并在应用内完成下载、SHA-256 校验与拉起安装；支持插件定时自动静默升级与单插件独立开关控制。
- **自适应插件页宿主**：支持打开各类 Magpie 插件独立页面（如「每日用量卡」），自动匹配系统状态栏、导航栏与浅色 / 深色主题，不再出现黑边遮挡。
- **桌面 UA 自动抓取登录态**：内置网页认证容器自动模拟桌面浏览器 UA 并在登录完成后自动回传凭证，同时自动过滤移动端不可用的本机客户端/浏览器读取选项。

### 5. 个性化外观、移动端低首字延迟优化与多端互通
- **桌面同款强调色引擎 & 自定义背景图片**：完整移植桌面端 Magpie 色彩与对比度引擎（亮/暗 WCAG AA 自适应、OKLab 纯黑 OLED 画布、8 款预设色板 + 13×4 HSL 与灰阶自定义取色器），并支持相册选取自定义背景图片、显示强度调节与快捷显隐。
- **全链路低首字延迟（TTFT）优化**：启动后台预热 Go CA 根证书池与 Bun 插件宿主、启用 TLS 1.3/1.2 会话复用与 100ms IPv4 快速回退、Android `netd` DNS 内存短缓存、按机身内存动态调配 `GOMEMLIMIT` / Bun 内存阈值、Bun 空闲断连零退避重放，并在路由详情页展示每笔请求的 `网关 / DNS / TCP / TLS / 发送 / 厂商等待` 耗时拆分。
- **手机 ↔ 电脑 / 手机 ↔ 手机双向互通**：原生兼容 `Remote Magpie` 协议与双向防环、一键互通口令 / 二维码配对、可选局域网远程看板 `:3430` 与 WebDAV 配置同步。
- **隐私脱敏与可观测性**：实时统计费用趋势、Token 分布、缓存命中率、首字延迟与逐笔明细，支持请求前自动隐私脱敏与返回无感还原。

---

## 支持的手机端 Agent

| 手机端 Agent | 接入方式 | 协议支持 |
| --- | --- | --- |
| **dsh-go** | 一键导出预配置 **`dsh-magpie-bridge`（`.tgz`）** 零依赖插件包，完整导入思考强度/上下文/多模态并自动同步默认模型 | OpenAI / Anthropic / Responses |
| **RikkaHub** | 一键生成 `ai-provider:v1` 标准配置载荷导入 | OpenAI / Anthropic / Gemini |
| **Cherry Studio** | 一键生成 `ai-provider:v1` 配置载荷导入 | OpenAI / Anthropic / Gemini |
| **Kelivo** | 一键生成 `ai-provider:v1` 配置载荷导入 | OpenAI / Anthropic / Gemini |
| **Chatbox** | 专属密钥 + 网关地址参数一键复制接入 | OpenAI / Anthropic |
| **BotDrop / OpenClaw** | 优先 `RUN_COMMAND` IPC 无文件写入，回退参数配置 | OpenAI / Anthropic |
| **Termux CLI** | 优先 Termux `RUN_COMMAND` IPC，支持 7 款 CLI 与 `skills/pull.sh` | Claude / Codex / Gemini / OpenCode 等 |
| **自定义 Agent** | 专属调用方密钥 + 本机 / 局域网 `/v1` 端点 | 标准 OpenAI / Anthropic / Gemini |

---

## 版本说明

自 `v0.3.0` 起仅维护**单一完整版**（包名 `com.magpie.mobile`），前往 [Releases 页面](https://github.com/WET-456/magpie-mobile/releases/latest) 直接下载正式签名安装包：

- **单一完整版（`com.magpie.mobile`）**：内嵌 `arm64-v8a` / `x86_64` Go 核心网关 + 懒加载 Bun `1.5.0` 插件运行时（未安装插件时不启动、不占内存），完整支持 API Key / 中转站、社区订阅与扩展插件、桌面同款实时路由舞台与上下文透视、账号管理额度直显、隐私脱敏与 `dsh-magpie-bridge` 插件导出。
- **旧版 Lite 用户迁移提示**：如曾安装 `v0.2.0` 的 Lite 包（`com.magpie.mobile.lite`），请先在「设置 → 导出加密备份」保存配置，安装完整版并导入后卸载 Lite 即可。

---

## 技术架构

```text
┌────────────────────────────────────────────────────────────────┐
│  Android App (Kotlin · Jetpack Compose · M3 Expressive)        │
│  ├─ 四大底栏 + 二级深度页：Agent · 供应商 · 用量 · 设置 · 路由/插件 │
│  ├─ AppPreloader + PluginCatalogStore：并行预热页面与离线索引    │
│  ├─ DshBridgePackager：内置 dsh-magpie-bridge (0.3.0) .tgz 打包 │
│  ├─ MagpieDaemonService：前台常驻保活 + 通知栏状态 + 唤醒锁      │
│  └─ AndroidCaExporter：导出系统受信任 CA 证书供 Go 校验 TLS       │
├────────────────────────────────────────────────────────────────┤
│  Embedded Magpie Go Core (libmagpie.so, arm64-v8a / x86_64)    │
│  ├─ 本机网关 http://127.0.0.1:3425 (/v1/* + /api/* + /mcp/*)   │
│  ├─ 最小化 Android 适配与低首字延迟补丁（完全保留上游桌面端兼容）  │
│  └─ 懒加载 Bun 1.5.0 插件宿主 (libmagpie_bun.so)                │
└────────────────────────────────────────────────────────────────┘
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

### 2. 下载 Bun Android 运行时
```powershell
.\android\scripts\fetch-bun.ps1
```

### 3. 运行单元测试并构建正式签名 Release APK
通过环境变量或未纳入 Git 的 `android/keystore.properties` 提供签名信息：
```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleRelease
```
产物输出于：
- `android/app/build/outputs/apk/release/app-release.apk`

---

## 分支说明

- **`mobile`（默认分支）**：Magpie Mobile Android 客户端源码、`dsh-magpie-bridge` 插件源码、最小化 Go Android 适配补丁与构建脚本，定期同步合并上游更新。
- **`main`**：保持与上游 [`yetone/magpie`](https://github.com/yetone/magpie) `main` 同步，方便跟踪差异与后续合并。

---

## 致谢与说明

- 本项目基于优秀的开源项目 **[yetone/magpie](https://github.com/yetone/magpie)** 移植与二次开发，核心网关、路由引擎与插件协议均归功于上游作者与社区贡献者；原桌面端说明保留于 [README.zh-CN.md](README.zh-CN.md)。
- 插件生态来自 **[magpie-community/plugins](https://github.com/magpie-community/plugins)** 与开源社区。
- 本项目遵循与上游一致的 [MIT License](LICENSE)。

<div align="center">

**觉得好用？顺手点一颗 ⭐ Star 支持一下吧！**

[![Star this repo](https://img.shields.io/badge/⭐%20给项目点颗%20Star-magpie--mobile-111111?style=for-the-badge)](https://github.com/WET-456/magpie-mobile)

</div>
