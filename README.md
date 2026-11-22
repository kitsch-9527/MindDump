# MindDump

> 任意场景，一秒记下一念；离线可用，数据留在本机。

MindDump 是一款 **local-first 的闪念捕捉 Android 应用**。它把「记一条」的路径压缩到一次音量键长按或一次侧边栏轻点，再用五色胶囊、任务行与本地 Room 数据库承载后续整理。

- **任意入口秒级录入**：音量键长按、快捷磁贴、通知、应用快捷方式、系统分享、智能侧边栏，最终都收敛到同一套 SPA 录入面（`#/capture`）。
- **离线语音转写**：Sherpa-ONNX + SenseVoice 模型随 APK 内置，本地解压运行，不依赖网络。
- **本地优先**：Room 是唯一数据真相；同步模块已于 2026-11-12 整体下线，当前为纯本地形态。
- **双载体一致体验**：应用内与透明悬浮宿主共用同一份 Svelte SPA；智能侧边栏为原生 Compose 悬浮层，与 SPA 共用同一数据层。

> 设计与执行基线见 [`docs/设计/00-README-文档集导航.md`](docs/设计/00-README-文档集导航.md)。本文只做仓库级导览，功能细节以编号文档为准。
> 文档更新：2026-11-28（对齐智能侧边栏 v4、悬浮录入宿主、设置分类导航与待办链路现状）。

---

## 1. 当前能力

| 能力 | 入口 | 实现要点 | 状态 |
|------|------|----------|------|
| 悬浮快速录入 | 音量键长按（锁屏可用）/ 磁贴 / 通知 / 应用快捷方式 | `CaptureHostActivity` 透明悬浮宿主承载 SPA `#/capture`；hold-to-talk 录音落 WAV 并挂到胶囊 | 已落地，真机回归随 M-M4 |
| 智能侧边栏 v4 | 屏幕右缘把手轻点 / 右滑 | 原生无障碍悬浮层：功能条 5 钮（写一条 / 剪贴板 / 收起 / 保存 / 按住说话）+ 品牌行 4 动作 + 待办 ○ 与最近胶囊 feed + 原位展开卡 | 已落地，真机验收待办（24 号 §12） |
| 首页列表 | `#/home` | 按日分组、搜索高亮、置顶 / 收藏、五色筛选、权限健康横幅；Home 保活常驻 | 可用 |
| 编辑器 | `#/editor/{id}` | Vditor 3.10.4 所见即所得、任务行、图片附件、自动保存与保存状态 | 可用 |
| 待办链路 | 编辑器 / 首页 / 侧边栏 | 正文任务行是唯一真相（仅 ORANGE）；`capsule_todo_items` 是确定性投影；正文变换为单一写入口 | 代码落地中，全场景真机验收待办（25 号） |
| 设置 | `#/settings` | 分类导航首页 + 7 个子页（快捷触发 / 侧边栏 / 语音 / 外观 / 权限 / 通用 / 调试）+ 8 项权限卡 | 已落地，冒烟待回归（管理 09） |
| 回收站 | `#/trash` | 软删、恢复、彻底删除 | 可用 |
| 提醒 | 编辑器 | 精确闹钟、通知、开机恢复；RED 胶囊可走高优先级通道 | 可用 |
| 分享入库 | 系统分享 | `ShareIngressActivity` 文本 / 图片入库即关 | 可用 |
| 离线语音 | 录入面 / 设置 | Sherpa-ONNX SenseVoice 本地识别、模型安装与引擎测试 | 可用 |
| 折叠屏适配 | 全局 | `PostureBus` 姿态感知；录入卡按姿态与铰链避让，侧边栏按窗口坐标自适应 | 可用 |
| 主题与视觉 | 全局 | 五色语义 token、深浅色、玻璃面板参数 | 可用 |

---

## 2. 技术栈

| 层 | 选型 |
|----|------|
| 构建 | Gradle 9.3.1（Wrapper）· AGP 8.8.2 · JDK 17 |
| Android | Kotlin 2.1.10 · minSdk 26 · compileSdk / targetSdk 36 · Jetpack Compose（BOM 2025.02.00） |
| 应用 | 应用 ID `com.minddump.app` · versionName 1.0 |
| DI | Hilt 2.53.1 |
| 存储 | Room 2.6.1（schema v24，8 张表，含 FTS4 全文索引）· DataStore Preferences 1.1.3 |
| Web SPA | Svelte 4.2 · Vite 5.1 · TypeScript 5.3 · Vditor 3.10.4 · Vitest 4 |
| 语音 | Sherpa-ONNX 1.12.36（SenseVoice int8） |
| 测试 | JUnit 4 · MockK · AndroidX Test / Espresso / UiAutomator · Vitest |

仓库为三模块 Android 工程：`:core`（数据与领域）、`:service`（系统能力与悬浮层）、`:app`（应用壳与 WebView 桥）。

---

## 3. 仓库结构

```
MindDump/
├── app/                            应用壳
│   ├── src/main/java/com/minddump/app/
│   │   ├── MainActivity.kt          主入口：WebView SPA 宿主、trigger / openRoute intent
│   │   ├── web/                     Bridge v2、WebView 宿主、CaptureHostActivity、录入卡几何
│   │   ├── share/                   系统分享入库
│   │   ├── ui/                      主题 token、玻璃组件、折叠姿态、触觉
│   │   └── di/                      Hilt 应用级绑定
│   ├── src/main/assets/web/         SPA 构建产物（构建生成，勿手改）
│   └── src/web/                     Svelte SPA 源码（Vite 构建到 assets/web）
├── core/                            数据与领域层（无 UI）
│   ├── data/                        Room、Repository、待办投影、媒体、侧边栏 feed
│   ├── settings/                    TriggerSettings + DataStore
│   ├── voice/                       离线 ASR、PCM/WAV、会话状态机
│   ├── trigger/                     音量手势检测与 VolumeSessionBus
│   └── ui/haptics/                  触觉事件
├── service/                         系统能力层
│   ├── VolumeKeyAccessibilityService.kt
│   ├── overlay/sidebar/             智能侧边栏 v4（把手 / 面板 / 状态机 / 视觉 token）
│   ├── overlay/FlashNoteOverlayActivity.kt  旧原生浮层（已注销，源码保留）
│   ├── flashnote/                   会话与语音（迁移期保留）
│   ├── settings/                    权限探针与跳转器
│   └── *Receiver / *Service          提醒、开机恢复、磁贴、前台录音
├── docs/                            设计 / 管理 / 测试 / 产品文档集
├── scripts/regression_keepalive.sh  保活与权限回归门禁
├── CONTEXT.md                       领域术语表（含智能侧边栏 v4 词汇）
└── CLAUDE.md                        仓库协作规则（版本管理使用 jj）
```

---

## 4. 架构概览

### 4.1 入口与分层

```
系统入口（Activity / 无障碍服务 / 磁贴 / Receiver）
        │
        ├── WebView 世界：Svelte SPA ── Bridge v2 ──┐
        │      #/home  #/capture  #/editor  #/settings  #/trash
        │                                          │
        └── 原生世界：Compose 智能侧边栏 / 前台录音 ──┤
                                                   ▼
                                      :core（Room v24 / DataStore / 文件 / 语音）
```

- **`:core`** 不依赖 UI：胶囊、待办投影、媒体附件、提醒、设置、语音引擎、音量手势 FSM 都在这里，Hilt 提供绑定。
- **`:service`** 承载需要系统身份的能力：无障碍服务（音量键 + 全局把手）、原生悬浮侧边栏、提醒 / 开机 Receiver、麦克风前台服务、权限探针。
- **`:app`** 是应用壳：`MainActivity` 常驻 WebView；`CaptureHostActivity` 以 translucent + 独立任务承载同一份 `#/capture`；分享入口、主题、折叠姿态与 Bridge 也在这里。

### 4.2 Bridge v2

- JS → Native：`window.__mdBridge.rpc(method, params)` 返回 Promise；结果经 `window.__mdBridgeResult(id, json)` 回填。
- Native → JS：`window.__mdEvent(event, payloadJson)`，事件包括 `trigger` / `dataChanged` / `voice*` / `mediaPicked` 等。
- `webReady` 握手后重放 Native 缓存的早期事件（修冷启动丢 trigger）。
- 每个 WebView 注册独立 `WebChannel`：`MainActivity` 与 `CaptureHostActivity` 可并存，rpc 响应和事件按通道隔离。
- RPC 覆盖胶囊 / 待办 / 媒体 / 设置 / 权限 / 语音 / 宿主关闭等能力；旧版 39 个平铺 `@JavascriptInterface` 已退役。

### 4.3 SPA 路由

- `#/home` 常驻挂载，切页只改可见性，返回不重拉、滚动位置保留。
- `#/editor` / `#/capture` / `#/settings` / `#/trash` 首次进入懒挂载，之后保活。
- `#/settings` 与 `#/settings/*` 共用同一个设置保活容器；返回键由原生优先交给 `window.__mdHandleBack`，先关浮层再逐级回退。

### 4.4 待办数据链路

- **唯一真相**：ORANGE 胶囊正文里的任务行（`- [ ]` / `- [x]`，支持嵌套缩进）。
- **投影**：`capsule_todo_items` 由 `TodoProjection` 在与正文同一事务内确定性同步，不单独写入。
- **双端同源**：Kotlin `TaskLines.kt` 与 TS `taskLines.ts` 实现同一套解析 / 改写规则，共用黄金用例 `core/src/test/resources/todo/task-lines.golden.json`；改规则必须双端同一提交。

---

## 5. 核心概念

| 术语 | 含义 |
|------|------|
| 胶囊 / Capsule | 一条闪念记录（`flash_capsules`），包含正文、类型、媒体、待办投影、提醒 |
| 五色类型 | RED 重要 · ORANGE 待办 · YELLOW 灵感 · GREEN 会议 · BLUE 笔记 |
| 录入面 / Capture Surface | 触发后呈现的录入 UI；当前统一为 SPA `#/capture`，由透明宿主悬浮承载 |
| 智能侧边栏 | 右缘把手 + 原生浮空面板；v4 为无卡背景三区块形态 |
| 功能条 | 侧边栏顶部深色玻璃工具胶囊：写一条 / 剪贴板 / 收起 / 保存 / 按住说话 |
| 待办药丸 / 最近药丸 | 侧边栏中待办行与最近胶囊的胶囊形态条目；前者带 ○ 勾选框，后者仅速览 |
| 勾掉闭环 | 勾选 → 落库即真 → 划线 → 5s 撤销 → 离场 |
| 快速输入泡 | 免启动 App 的透明打字录入宿主（`CaptureHostActivity`） |

更多侧边栏术语见 [`CONTEXT.md`](CONTEXT.md) 的「智能侧边栏（v4 定案词汇）」。

---

## 6. 构建与运行

### 6.1 环境要求

- JDK 17
- Android SDK Platform 36 + 对应 Build Tools
- Node.js 18+ / npm（Vite 5 构建 SPA）
- `local.properties` 中配置 `sdk.dir`

> `app/build.gradle.kts` 的 `buildWebFrontend` 任务目前写死 `/opt/homebrew/bin/npm`。非 macOS / Homebrew 环境需改为本机 npm 路径（或直接改为 `npm`）。

### 6.2 构建与安装

```bash
# 全量 Debug：会先执行 npm run build，把 SPA 产物写入 app/src/main/assets/web
./gradlew :app:assembleDebug

# 安装
adb install -r app/build/outputs/apk/debug/app-debug.apk

# 低存储模拟器瘦身包：剥离语音模型与非 arm64 ABI
./gradlew :app:emulatorTestApk
# 产物：app/build/outputs/apk/emulator/app-emulator-debug.apk
```

瘦身包不含语音模型，语音 / 模型安装相关用例不可用；完整语音能力需完整 APK 或真机。

### 6.3 Web 前端

```bash
cd app/src/web
npm install
npm test          # Vitest
npm run build     # 产物：app/src/main/assets/web/{index.html,bundle.js,bundle.css,vditor/}
npm run dev       # 浏览器预览（无桥，数据与语音功能不可用）
```

> 不要手改 `app/src/main/assets/web/`；改 `app/src/web/` 后重新构建。

---

## 7. 测试与门禁

| 范围 | 命令 | 说明 |
|------|------|------|
| Kotlin JVM 单测 | `./gradlew :core:testDebugUnitTest :service:testDebugUnitTest :app:testDebugUnitTest` | 纯函数、仓库、桥 JSON、侧边栏状态机、权限探针等 |
| Web 单测 | `cd app/src/web && npm test` | 任务行、保存状态、设置摘要、Vditor 命令、类型标签等 |
| 仪器测试 | `./gradlew :app:connectedDebugAndroidTest` | Home 冒烟、导航、音量键录入（需模拟器 / 真机） |
| 保活 / 权限门禁 | `bash scripts/regression_keepalive.sh [设备序列号]` | Manifest 静态检查 + 磁贴 / 分享 / 通知 / 无障碍等运行时检查 |

`core` 与 `web` 的待办解析共用黄金用例，两侧测试必须同时通过。

---

## 8. 文档索引

| 文档 | 用途 |
|------|------|
| [`docs/设计/00-README-文档集导航.md`](docs/设计/00-README-文档集导航.md) | **权威文档地图**：00–25 号设计文档、状态与维护规则 |
| [`docs/设计/01-产品概述与功能地图.md`](docs/设计/01-产品概述与功能地图.md) | 产品定位、用户旅程、功能地图 |
| [`docs/设计/02-应用架构设计.md`](docs/设计/02-应用架构设计.md) | 组件、分层、DI、线程模型、SPA 架构 |
| [`docs/设计/03-数据结构设计.md`](docs/设计/03-数据结构设计.md) | Room 表结构、值域、设置项、桥接契约 |
| [`docs/设计/17-功能模块总表与交互逻辑设计.md`](docs/设计/17-功能模块总表与交互逻辑设计.md) | M01–M17 模块契约与全局规则 |
| [`docs/设计/18-两阶段实施计划（多团队）.md`](docs/设计/18-两阶段实施计划（多团队）.md) | 执行基线、里程碑与团队分工 |
| [`docs/设计/21-功能设计-智能侧边栏.md`](docs/设计/21-功能设计-智能侧边栏.md) · [`23`](docs/设计/23-实现计划与数据流-智能侧边栏闪念胶囊化.md) · [`24`](docs/设计/24-实现计划与数据流-智能侧边栏v4面板浮空重设计.md) | 侧边栏 v2 → v3 → v4 设计与实施记录 |
| [`docs/设计/25-实现计划与数据流-待办数据链路全场景重设计.md`](docs/设计/25-实现计划与数据流-待办数据链路全场景重设计.md) | 待办唯一真相、投影与单一写入口 |
| [`docs/管理/00-迁移进度追踪.md`](docs/管理/00-迁移进度追踪.md) | 迁移里程碑与团队任务矩阵 |
| [`docs/管理/03-验收清单.md`](docs/管理/03-验收清单.md) | 交付前验收清单 |
| [`docs/管理/09-设置分类导航改造计划.md`](docs/管理/09-设置分类导航改造计划.md) | 设置分类导航实施记录 |
| [`docs/测试/交付前全量测试清单-2026-11-16.md`](docs/测试/交付前全量测试清单-2026-11-16.md) | 全量 UI / 功能测试用例与缺陷台账 |
| [`docs/产品/README.md`](docs/产品/README.md) | 产品总册与高保真原型入口 |
| [`CONTEXT.md`](CONTEXT.md) | 领域词汇表 |
| [`CLAUDE.md`](CLAUDE.md) | 仓库协作规则（版本管理使用 jj） |

历史资料在 `docs/archive-june/`，与现状冲突处以 `docs/设计/` 编号文档为准。

---

## 9. 当前状态与边界

- **迁移里程碑**：M-M1 编译绿、M-M2 单测绿、M-M3 模拟器基本流绿；M-M4 真机回归与 M-M5 合并待执行（见管理 00）。
- **侧边栏 v4**：代码与单测已落地，真机全场景验收待办（24 号 §12）。
- **待办链路 25 号**：正文任务行、投影与单一写入口已接入，全场景真机验收与 P3 收尾待办。
- **设置分类导航**：代码与 web 测试通过，模拟器 / 真机冒烟待回归（管理 09）。
- **数据库**：v24 使用 `fallbackToDestructiveMigration()`，仅面向开发期；正式发布前若需保留真实数据，必须补 Migration（见 19 号与管理 00 决策记录）。
- **同步**：FNS 同步模块已于 2026-11-12 整体删除，当前无云端同步；09 号文档为历史记录。
- **旧原生浮层**：`FlashNoteOverlayActivity` 源码保留作迁移参考，Manifest 已不再注册；音量键统一落 SPA Capture。
- **录入宿主冷启动**：每次触发重建 WebView，SPA 首帧约 1–2s，由 Compose 卡片骨架先行渲染缓解；长期解为原生输入泡（M02 后续）。
- **模拟器瘦身包**不含语音模型，语音相关验收需完整包 / 真机。

---

## 10. 开发约定

1. **版本管理**：仓库使用 Jujutsu（`jj`）协作，常用命令与冲突处理见 [`CLAUDE.md`](CLAUDE.md)。
2. **文档同步**：修改 Room schema、新增 Activity / Service / Receiver、改变触发链路或 SPA 路由时，必须同步更新 `docs/设计/02`、`03` 与对应功能域文档；修复「已知问题」后保留条目并标注「已修复」。
3. **视觉单源**：五色与中性色 token 以 `app/src/web/src/styles/capsule-types.css` 与 `app/src/main/java/com/minddump/app/ui/theme/MindDumpTokens.kt` 为准，禁止散落 hex / 英文色名。
4. **Schema 冻结**：Phase 2 期间 Room schema 冻结，新需求优先走 `extensions` JSON 列。
5. **桥接演进**：新增前后端能力走 Bridge v2 的 `rpc` 方法表，不再新增平铺 `@JavascriptInterface` 方法。
