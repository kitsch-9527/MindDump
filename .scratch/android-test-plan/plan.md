# Android Instrumented Test (androidTest) 计划

## 1. 测试范围

| 层级 | 测试场景 | 工具 | 优先级 |
|------|---------|------|--------|
| L1 | 冷启动 → WebView 加载 → Home 页面渲染完成 | Espresso | P0 |
| L1 | 路由切换（Home → Settings → Editor） | Espresso + WebView | P0 |
| L1 | 胶囊 CRUD（创建/查看/删除） | Espresso + WebView | P1 |
| L1 | 同步按钮触发 → 拉取数据 → UI 更新 | Espresso + Mock FNS Server | P1 |
| L1 | QuickCaptureSheet 快速输入 | Espresso + WebView | P1 |
| L1 | 音量键触发快速输入 | Espresso + UI Automator | P1 |

**不做（手动验证）：**
- 悬浮窗 / Overlay 自动化（权限兼容成本高）
- 锁屏快速输入自动化（系统安全策略限制）
- 截图对比测试
- 性能 benchmark

## 2. 架构

```
+----------------------------------------------------+
| androidTest                                        |
|                                                    |
|  Espresso Test Case                                |
|    |                                               |
|    +-- onWebView() + findElement() -- interacts    |
|    |   with Svelte SPA via JS bridge              |
|    |                                               |
|    +-- UI Automator (volume key only)             |
|                                                    |
|  Hilt TestApp (replaces sync DI)                   |
|    +-- TestSyncModule                              |
|          +-- MockFnsServer (MockWebServer + WS)    |
|          +-- FnsTestData (predefined scenarios)    |
|                                                    |
|  Real (not mocked):                                |
|    - MindDumpWebBridge                             |
|    - Room DB (in-memory)                           |
|    - UseCase layer                                 |
|    - WebView (real rendering)                      |
+----------------------------------------------------+
| Production App                                     |
|  WebView(Svelte) ←→ Bridge ←→ UseCase ←→ Room DB  |
+----------------------------------------------------+
```

### 分层 mock 策略

| 层 | 策略 | 原因 |
|----|------|------|
| WebView / Svelte | **真实** — 渲染真实的 Vue/Svelte 组件 | 要测的就是 JS 与原生交互 |
| `__mdBridge` | **真实** — JS 调用 Bridge 方法 | Bridge 逻辑比较简单，不需要 mock |
| UseCase | **真实**（只 mock 同步网络层） | 本地 CRUD 用真实逻辑，才能暴露集成问题 |
| Sync WebSocket | **MockFnsServer** — 用 MockWebServer 模拟 | 不同步到真实服务器，但协议交互要真实 |
| Sync HTTP | **MockFnsServer** — 模拟文件上传下载 | 同上 |
| Room DB | **真实** — in-memory Room 数据库 | 验证数据持久化正确性 |
| FnsWsUrlBuilder | **Mock** — 注入 Mock 服务器 URL | 让同步引擎连到测试服务器 |
| FnsWebSocketTransport | **Mock** — 替换为与 Mock 服务器通信的实现 | |

## 3. Mock 服务器设计

### MockFnsServer 架构

```
MockFnsServer
├── WebSocket endpoint: ws://localhost:{port}/ws/sync
│   ├── 握手协议（发送 welcome 消息）
│   ├── 处理 push 请求（接收客户端数据）
│   ├── 处理 pull 请求（返回预设数据）
│   ├── 心跳
│   └── Server push（按场景推送数据给客户端）
│
├── HTTP endpoints:
│   ├── POST /api/v1/attachments/upload  → 返回 OK
│   └── GET  /api/v1/attachments/download/{id} → 返回预设文件
│
└── ScenarioManager
    ├── setScenario(scenario: Scenario) — 切换测试场景
    ├── seeds — 预置数据（模拟服务器上已有的胶囊）
    └── received — 记录客户端推送上来的数据
```

### 测试场景（Scenario）

```kotlin
enum class SyncScenario {
    /** 服务器没有新数据，客户端也没有待推数据 → 空同步 */
    EMPTY,

    /** 服务器有 3 条待拉取胶囊 */
    PULL_THREE_CAPSULES,

    /** 服务器有包含附件的新胶囊 */
    PULL_WITH_ATTACHMENT,

    /** 客户端推送 1 条新胶囊到服务器 */
    PUSH_ONE_CAPSULE,

    /** 双向同步：拉 2 条 + 推 1 条 */
    BIDIRECTIONAL,

    /** 服务端推送：已有连接上，服务器主动推送新数据 */
    SERVER_PUSH,

    /** 错误场景：服务器返回 500 */
    SERVER_ERROR,

    /** 错误场景：WebSocket 连接中断后重连 */
    RECONNECT,
}
```

### 场景数据格式

以 PULL_THREE_CAPSULES 为例，MockFnsServer 的 pull 响应包含：

```
capsules/
├── capsule-1.jot
│   type: memo
│   created: 2026-05-20T10:00:00Z
│   content: "测试胶囊 1 - 纯文本"
├── capsule-2.jot  
│   type: todo
│   created: 2026-05-20T11:00:00Z
│   content: "测试胶囊 2 - 带待办"
│   todos:
│     - [ ] 待办项 A
│     - [x] 待办项 B
└── capsule-3.jot
    type: journal
    created: 2026-05-20T12:00:00Z
    content: "测试胶囊 3 - 带图片附件"
    images:
      - test-image.png (预设文件)
```

## 4. 测试基础设施

### 目录结构

```
app/src/androidTest/java/com/minddump/app/
├── TestApp.kt                    # @HiltAndroidTest Application
├── TestSyncModule.kt             # @Module 替换 FNS 网络模块
├── testserver/
│   ├── MockFnsServer.kt          # Mock WebSocket + HTTP 服务器
│   ├── FnsScenario.kt            # 场景定义
│   └── FnsScenarioData.kt        # 各场景的预设数据（.jot 内容等）
├── rule/
│   ├── MockFnsServerRule.kt      # TestRule：启动/停止 Mock 服务器
│   └── WebViewIdlingRule.kt      # IdlingResource：等待 WebView 加载完成
├── util/
│   ├── WebViewInteractions.kt    # WebView 操作辅助方法
│   ├── TestWaiter.kt             # 自定义等待 + 超时逻辑
│   └── TestDataCleanup.kt        # 清理残留在数据库中的数据
└── ui/
    ├── HomeSmokeTest.kt          # 冷启动 + Home 渲染
    ├── NavigationTest.kt         # 路由切换
    ├── QuickCaptureTest.kt       # QuickCaptureSheet 输入
    ├── VolumeKeyCaptureTest.kt   # 音量键触发
    └── SyncFlowTest.kt           # 完整同步流程
```

### Hilt 组件替换

```kotlin
// TestSyncModule.kt
@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [SyncModule::class]
)
object TestSyncModule {

    @Provides @Singleton
    fun provideMockFnsServer(): MockFnsServer = MockFnsServer()

    @Provides @Singleton
    fun provideFnsWsUrlBuilder(server: MockFnsServer): FnsWsUrlBuilder {
        return FnsWsUrlBuilder(server.localUrl)
    }

    @Provides @Singleton
    fun provideFnsWebSocketTransport(
        server: MockFnsServer
    ): FnsWebSocketTransport {
        return server.createTransport()
    }
}
```

### WebView 等待策略

WebView 加载是异步的，直接 Espresso 操作会失败。需要 **IdlingResource** 方案：

```kotlin
// WebViewIdlingRule.kt
class WebViewIdlingRule(private val webView: WebView) : IdlingResource {
    private var isIdle = false

    override fun isIdleNow(): Boolean = isIdle
    override fun registerIdleTransitionCallback(callback: IdlingResource.ResourceCallback) {
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                isIdle = true
                callback.onTransitionToIdle()
            }
        }
    }
}
```

也可以简化用 `onWebView().withElement(findElement(Locator.ID, "app")).check(webMatches(...))`。WebView 加载完毕后，页面节点才会出现，Espresso `Web` 交互会轮询直到元素可用。

同步完成后的事件等待用自定义循环：

```kotlin
// TestWaiter.kt
fun waitForCondition(
    condition: () -> Boolean,
    timeoutMs: Long = 5000,
    pollMs: Long = 100
) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        if (condition()) return
        Thread.sleep(pollMs)
    }
    throw AssertionError("Timed out waiting for condition")
}
```

### 音量键测试需要

```kotlin
// 在 VolumeKeyCaptureTest.setUp() 中
@Before
fun setUp() {
    device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    // 不需要特殊权限，音量键在任何 App 前台时都可注入
}
```

## 5. 各测试场景的详细步骤

### 5.1 HomeSmokeTest — 冷启动 + Home 渲染

**目标：** 验证 App 启动后 WebView 成功加载并渲染 Home 页面。
**涉及组件：** MainActivity → MindDumpWebView → bundle.js → Home.svelte

```kotlin
@Test
fun appLaunches_and_webViewRendersHome() {
    // 1. 启动 Activity
    val scenario = ActivityScenario.launch(MainActivity::class.java)

    // 2. 等待 WebView 加载完成（用 Espresso Web 的 ID 匹配轮询）
    onWebView()
        .withElement(findElement(Locator.ID, "app"))  // #app div exists
        .check(webMatches(getText(), containsString("")))

    // 3. 验证 Home 页面关键元素出现

    // 3a. 检查页面标题或标识 Home 的文字
    //     假设 Home 页面有一个包含 "Home" 或 "胶囊" 的元素
    //     或用 data-testid 属性定位
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
        .check(webMatches(getText(), containsString("")))

    // 3b. 验证空态文案（首次启动没有胶囊）
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR, "[data-testid=\"empty-state\"]"))
        .check(webMatches(getText(), containsString("暂无")))

    // 3c. 验证快速输入按钮存在
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-btn\"]"))
        .check(webMatches(getText(), containsString("")))
}
```

**关键前提：** Svelte 组件暴露 `data-testid` 属性。当前项目中没有这个，需要在 Home.svelte、QuickCaptureSheet.svelte 等组件中先加上。

**失败场景：**
- WebView 加载超时（5s 内未完成 → 可能是 `bundle.js` 未构建）
- JavaScript 未启用 → 页面空白
- `heightFix.ts` 异常 → 页面高度为 0 或不可见
- `__mdBridge` 未注入 → JS 调 `Native.call()` 抛异常

### 5.2 NavigationTest — 路由切换

**目标：** 验证 SPA hash 路由切换正常，各页面正确渲染。
**涉及组件：** main.ts → App.svelte → 各 Route 组件

```kotlin
@Test
fun navigate_fromHome_toSettings_andBack() {
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR, "[data-testid=\"nav-settings\"]"))
        .perform(webClick())

    // 验证 Settings 页面加载
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR, "[data-testid=\"settings-page\"]"))
        .check(webMatches(getText(), containsString("")))

    // 返回
    pressBack()

    // 验证回到 Home
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
        .check(webMatches(getText(), containsString("")))
}

@Test
fun navigate_fromHome_toEditor_newCapsule() {
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-btn\"]"))
        .perform(webClick())

    // Capture 页面或 Editor 页面应出现
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR, "[data-testid=\"editor-page\"]"))
        .check(webMatches(getText(), containsString("")))
}
```

**注意：** Espresso Web `webClick()` 模拟的是在 WebView 上点击坐标，不是 JS inject。对于 hash 路由的点击，需要确保目标元素在视图中可见。

### 5.3 QuickCaptureTest — QuickCaptureSheet 快速输入

**目标：** 验证通过 Home 页面上快速输入面板创建胶囊的完整流程。
**涉及组件：** Home.svelte → QuickCaptureSheet.svelte → Bridge → CapsuleRepository

```kotlin
@Test
fun createCapsule_viaQuickCapture_success() {
    // 1. 点击快速输入按钮
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"quick-capture-btn\"]"))
        .perform(webClick())

    // 2. 等待输入面板弹出
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"quick-capture-sheet\"]"))
        .check(webMatches(getText(), containsString("")))

    // 3. 输入文本
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"quick-capture-input\"]"))
        .perform(webClick())
    // 通过 JS 注入设置文本（Espresso Web 不支持 sendKeys）
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"quick-capture-input\"]"))
        .perform(clearElement())
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"quick-capture-input\"]"))
        .perform(webKeys("测试快速输入胶囊"))

    // 4. 提交
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"quick-capture-submit\"]"))
        .perform(webClick())

    // 5. 验证胶囊出现在列表中
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"capsule-list\"]"))
        .check(webMatches(getText(), containsString("测试快速输入胶囊")))
}

@Test
fun createCapsule_viaQuickCapture_emptyInput() {
    // 点击快速输入按钮
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"quick-capture-btn\"]"))
        .perform(webClick())

    // 不输入内容，直接提交
    onWebView()
        .withElement(findElement(Locator.CSS_SELECTOR,
            "[data-testid=\"quick-capture-submit\"]"))
        .perform(webClick())

    // 验证：没有新胶囊被创建，可能显示验证提示或输入框保持打开
    // 具体行为取决于产品逻辑，这里仅是示例
}
```

**注意：** `webKeys()` 在 Android WebView 上的效果不稳定（不同 OS 版本行为不同，部分设备不支持）。替代方案是用 `executeScript()` 直接注入：

```kotlin
// 替代 webKeys 的方案
onWebView().perform(
    forceJavascriptEvaluation(
        "document.querySelector('[data-testid=\"quick-capture-input\"]').value = '测试快速输入胶囊';"
    )
)
```

### 5.4 VolumeKeyCaptureTest — 音量键触发

**目标：** 验证按音量键打开快速输入面板。
**涉及组件：** MainActivity → VolumeKeyCaptureActivity → Capture.svelte

```kotlin
@RunWith(AndroidJUnit4::class)
class VolumeKeyCaptureTest {

    private lateinit var device: UiDevice

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Before
    fun setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    @Test
    fun volumeDown_opensCaptureSheet() {
        // 1. 确保 App 在前台
        // 2. 模拟音量键按下
        device.pressKeyCode(KeyEvent.KEYCODE_VOLUME_DOWN)

        // 3. 验证 Capture 页面被打开
        //    VolumeKeyCapture 会启动新的 Activity 或发送事件给 WebView
        //    这里需要根据实现方式选择验证策略

        // 方案 A: 如果打开新的 Activity
        val captureActivity = getCurrentActivity()
        assertThat(captureActivity, instanceOf(CaptureActivity::class.java))

        // 方案 B: 如果在 WebView 内导航到 /capture 路由
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"capture-page\"]"))
            .check(webMatches(getText(), containsString("")))
    }

    @Test
    fun volumeUp_alsoOpensCapture() {
        device.pressKeyCode(KeyEvent.KEYCODE_VOLUME_UP)
        // 验证同上
    }

    @Test
    fun volumeDown_whenCaptureOpen_doesNotDuplicate() {
        // 第一次按下 → 打开
        device.pressKeyCode(KeyEvent.KEYCODE_VOLUME_DOWN)
        // 第二次按下 → 不重复打开，当前页面不变
        device.pressKeyCode(KeyEvent.KEYCODE_VOLUME_DOWN)
        // 验证没有重复启动 Activity 或路由
    }
}
```

**重要：** 音量键测试会吃系统的音量 key 事件——模拟器上的系统音量会静音。测试不应依赖真实音量变化。

### 5.5 SyncFlowTest — 完整同步流程

**目标：** 端到端验证 FNS 同步流程：在制造预设数据的 Mock 服务器上，通过 UI 触发同步，验证数据拉取到本地并渲染。
**涉及组件：** 同步引擎全链路 + Home.svelte 列表渲染

```kotlin
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SyncFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val mockServerRule = MockFnsServerRule()

    @get:Rule(order = 2)
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Inject lateinit var mockServer: MockFnsServer

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    // ── Pull 相关 ──

    @Test
    fun pull_newCapsules_appearsInHomeList() {
        // 1. 预设场景：服务器有 3 条待拉取胶囊
        mockServer.setScenario(SyncScenario.PULL_THREE_CAPSULES)

        // 2. 触发同步：通过 UI 点击下拉刷新或同步按钮
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"sync-button\"]"))
            .perform(webClick())

        // 3. 等待同步完成（监听 UI 上的同步状态变化）
        //    假设同步完成后，按钮文案或状态变化
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"sync-button\"]"))
            .check(webMatches(getText(), containsString("同步完成")))

        // 4. 验证拉取的数据出现在胶囊列表中
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"capsule-list\"]"))
            .check(webMatches(getText(), containsString("测试胶囊 1")))
    }

    @Test
    fun pull_withAttachment_thumbnailsRender() {
        mockServer.setScenario(SyncScenario.PULL_WITH_ATTACHMENT)
        // 触发同步
        // 验证图片缩略图渲染
    }

    // ── Push 相关 ──

    @Test
    fun push_newCapsule_sentToServer() {
        // 1. 本地创建一条新胶囊（通过 UI）
        //    （可复用 QuickCaptureTest 的步骤）
        createCapsuleViaUI("待推送的胶囊")

        // 2. 触发同步
        triggerSync()

        // 3. 验证 MockServer 收到了推送
        val received = mockServer.receivedPushes()
        assertThat(received, hasSize(1))
        assertThat(received[0].content, containsString("待推送的胶囊"))
    }

    // ── 双向同步 ──

    @Test
    fun bidirectionSync_serverAndLocalDataMerge() {
        mockServer.setScenario(SyncScenario.BIDIRECTIONAL)
        createCapsuleViaUI("本地创建的胶囊")
        triggerSync()

        // 验证：本地存在服务器数据和本地数据
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"capsule-list\"]"))
            .check(webMatches(getText(), containsString("本地创建的胶囊")))
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"capsule-list\"]"))
            .check(webMatches(getText(), containsString("服务器胶囊")))
    }

    // ── 错误处理 ──

    @Test
    fun sync_serverError_showsErrorMessage() {
        mockServer.setScenario(SyncScenario.SERVER_ERROR)
        triggerSync()

        // 验证 UI 显示错误提示
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"sync-error-toast\"]"))
            .check(webMatches(getText(), containsString("同步失败")))
    }

    @Test
    fun sync_reconnectAfterDisconnect_recover() {
        mockServer.setScenario(SyncScenario.RECONNECT)
        triggerSync()

        // 模拟连接断开后自动重连
        // 验证同步最终完成
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"sync-status\"]"))
            .check(webMatches(getText(), containsString("已连接")))
    }

    // ── 辅助方法 ──

    private fun triggerSync() {
        // 通过 UI 触发同步（下拉刷新或按钮）
        onWebView()
            .withElement(findElement(Locator.CSS_SELECTOR,
                "[data-testid=\"sync-button\"]"))
            .perform(webClick())
    }

    private fun createCapsuleViaUI(text: String) {
        // 同 QuickCaptureTest 的步骤
    }
}
```

### 异步等待策略

同步测试最大的挑战是**同步操作是异步的**。需要建立等待机制：

**方式 1：UI state-based（推荐）**
同步完成后 UI 上的某个元素会发生变化（如按钮文案从"同步中"变为"已同步"）。
Espresso Web 的 `.check(...)` 会自动轮询，只用在 UI 上加状态反馈。

**方式 2：IdlingResource + 监听 Bridge 事件**
```kotlin
class SyncIdlingResource(private val bridge: MindDumpWebBridge) : IdlingResource {
    private var isIdle = true

    init {
        bridge.onSyncComplete = { isIdle = true }
    }

    override fun isIdleNow(): Boolean = isIdle
    // ...
}
```

**方式 3：大循环等待（备选）**
```kotlin
fun waitForSync(timeoutMs: Long = 10000) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        try {
            onWebView()
                .withElement(findElement(...sync complete indicator...))
                .check(...)
            return
        } catch (e: Exception) {
            Thread.sleep(200)
        }
    }
    throw AssertionError("Sync not completed within timeout")
}
```

**推荐方案：** 先用 **方式 1（UI state-based）**。如果同步完成时 UI 没有明确的状态变化，则用 **方式 2（IdlingResource）**。

## 6. Svelte 侧改造

为了让 Espresso WebView 测试可以定位元素，需要给关键组件添加 `data-testid` 属性：

| 文件 | 新增 testid | 用途 |
|------|------------|------|
| `Home.svelte` | `data-testid="home-header"` `data-testid="capsule-list"` | Home 页面标识、列表容器 |
| `QuickCaptureSheet.svelte` | `data-testid="quick-capture-sheet"` `data-testid="quick-capture-input"` `data-testid="quick-capture-submit"` | 快速输入面板 |
| `Settings.svelte` | `data-testid="settings-page"` `data-testid="sync-button"` | 设置页、同步按钮 |
| `CapsuleCard.svelte` | `data-testid="capsule-card-{id}"` | 单条胶囊卡片 |
| `Capture.svelte` | `data-testid="capture-page"` | 快速录入页面 |
| (已有) `PullToRefresh.svelte` | `data-testid="pull-to-refresh"` | 下拉刷新容器 |

`data-testid` 在 Svelte 中的写法：
```svelte
<div data-testid="home-header">
  <!-- ... -->
</div>
```

或者用 Svelte 的 `export let testid` 属性传递。**推荐直接在 template 上硬编码**（简单、编译后保留）。

## 7. Build 配置

### app/build.gradle 新增依赖

```kotlin
android {
    // 已有 testOptions ...
    testOptions {
        animationsDisabled = true
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }
}

dependencies {
    // 已有 testImplementation ...

    // androidTest
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.test.espresso:espresso-web:3.5.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("com.google.dagger:hilt-android-testing:2.50")
    androidTestImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    kaptAndroidTest("com.google.dagger:hilt-compiler:2.50")

    // Android Test Orchestrator
    androidTestUtil("androidx.test:orchestrator:1.4.2")
}
```

### 运行命令

```bash
# 运行所有 androidTest
./gradlew app:connectedDebugAndroidTest

# 运行特定测试类
./gradlew app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.minddump.app.ui.HomeSmokeTest

# 运行特定测试方法
./gradlew app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.minddump.app.ui.SyncFlowTest#syncTest

# 带 Test Orchestrator（每个测试独立进程，隔离性好）
./gradlew app:connectedDebugAndroidTest -Pandroid.test Orchestrator=true
```

### 跑测试/开发周期

```
修改 Svelte Web 代码
    → cd app/src/web && npm run build
    → 重新构建 APK
    → ./gradlew app:connectedDebugAndroidTest

或者
    → Android Studio 右键测试类 → Run
```

开发时为了加速，可以先把 `bundle.js` 的构建放到一个独立的 gradle task 中，让 androidTest 依赖它：

```kotlin
// app/build.gradle
tasks.register("buildWebApp", Exec::class.java) {
    workingDir = file("src/web")
    commandLine("npm", "run", "build")
}

tasks.named("preBuild") {
    dependsOn("buildWebApp")
}
```

## 8. 实施顺序

| 阶段 | 工作 | 依赖 | 工作量估计 |
|------|------|------|----------|
| Phase 0 | Svelte 组件加 `data-testid` 属性 | 无 | 0.5h（~10 个组件） |
| Phase 1 | 搭建测试模块：目录结构、Hilt 模块、依赖配置 | Phase 0 | 1h |
| Phase 2 | 实现 MockFnsServer（WebSocket + HTTP） | Phase 1 | 2h |
| Phase 3 | 实现 HomeSmokeTest + NavigationTest | Phase 1 | 1h |
| Phase 4 | 实现 QuickCaptureTest | Phase 1 | 1h |
| Phase 5 | 实现 SyncFlowTest（pull + push + 双向） | Phase 2 | 2h |
| Phase 6 | 实现 VolumeKeyCaptureTest | Phase 1 | 1h |
| Phase 7 | CI 集成：在现有 CI job 中加 androidTest 步骤 | Phase 1-6 完成 | 0.5h |

**总工作量估计：~8h（排除 CI 搭建）**

## 9. 风险和缓解

| 风险 | 影响 | 缓解 |
|------|------|------|
| Espresso `webKeys()` 在部分设备上不稳定 | QuickCaptureTest flaky | 用 `executeScript()` 替代，在辅助类中统一做环境检测 + 降级 |
| MockWebServer 不支持 WebSocket | SyncFlowTest 卡住 | 方案 A: 用 OkHttp 的原生 WebSocket server。方案 B: 用 ktor-server-websockets。推荐 OkHttp（无额外依赖）。 |
| WebView 渲染内容与 Espresso Web 匹配失败 | 所有使用 `webMatches()` 的测试失败 | 断言尽量宽松（`containsString` 而非 `exactMatch`），用 `data-testid` 减少文本匹配依赖 |
| 同步异步性导致 flaky | SyncFlowTest 偶发失败 | 使用 IdlingResource 而非固定 sleep，增加超时回退策略 |
| Android 版本 WebView 版本差异 | 部分测试在不同 API level 行为不一致 | 测试只在 API 26+（WebView 稳定版）上运行，低版本跳过 |
