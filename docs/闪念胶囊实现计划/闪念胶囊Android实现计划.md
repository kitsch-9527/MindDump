# 闪念胶囊 Android 原生应用实现计划

> 文档版本：v1.0
> 创建日期：2026/04/09
> 最后更新：2026/04/09
> 状态：待审计

---

## 1. 项目概述

### 1.1 项目背景

闪念胶囊是 Minddump 应用的快速灵感捕捉模块，定位于"瞬间捕捉，随时整理"。目标是让用户能够在3秒内完成一次闪念记录，并将其同步到便签系统。

### 1.2 目标平台

| 平台 | 最低版本 | 推荐版本 |
|------|----------|----------|
| Android | API 26 (Android 8.0) | API 33 (Android 13) |
| iOS | iOS 15.0 | iOS 17.0 |

### 1.3 性能指标

| 指标 | 目标值 | 说明 |
|------|--------|------|
| 冷启动时间 | < 500ms | 95分位数 |
| 语音识别延迟 | < 1000ms | 95分位数 |
| 列表加载时间 | < 300ms | 1000条数据 |
| 胶囊保存耗时 | < 100ms | 本地存储 |
| 搜索响应时间 | < 200ms | 关键词搜索 |
| 列表滚动帧率 | 60fps | 流畅度 |

---

## 2. 技术架构

### 2.1 整体架构

采用 **Clean Architecture** 分层架构结合 **MVVM** 模式：

```
┌─────────────────────────────────────────────────────────────┐
│                      Presentation Layer                      │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────────────┐  │
│  │   Views     │  │ ViewModels  │  │    UI State         │  │
│  │ (Activities) │  │  (UMListeners│  │   (Sealed Classes)  │  │
│  │ Fragments   │  │   for VMs)   │  │                     │  │
│  └─────────────┘  └─────────────┘  └─────────────────────┘  │
├─────────────────────────────────────────────────────────────┤
│                       Domain Layer                           │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────────────┐  │
│  │  Use Cases  │  │  Entities   │  │   Repository       │  │
│  │             │  │             │  │   Interfaces       │  │
│  └─────────────┘  └─────────────┘  └─────────────────────┘  │
├─────────────────────────────────────────────────────────────┤
│                        Data Layer                            │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────────────┐  │
│  │ Repository  │  │ Local Data  │  │   Remote Data       │  │
│  │  Impl      │  │  Sources    │  │   Sources           │  │
│  └─────────────┘  └─────────────┘  └─────────────────────┘  │
├─────────────────────────────────────────────────────────────┤
│                     Infrastructure Layer                     │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────────────┐  │
│  │  Network    │  │  Database   │  │   Dependency        │  │
│  │  (Retrofit) │  │   (Room)    │  │   Injection (Hilt)  │  │
│  └─────────────┘  └─────────────┘  └─────────────────────┘  │
└─────────────────────────────────────────────────────────────┘
```

### 2.2 项目目录结构

```
FlashCapsule/
├── app/
│   └── src/main/
│       ├── java/com/flashcapsule/
│       │   ├── FlashCapsuleApplication.kt
│       │   │
│       │   ├── core/
│       │   │   ├── error/Failure.kt
│       │   │   ├── usecase/UseCase.kt
│       │   │   └── constants/AppConstants.kt
│       │   │
│       │   ├── di/                          # Hilt DI
│       │   │   ├── AppModule.kt
│       │   │   ├── DatabaseModule.kt
│       │   │   ├── NetworkModule.kt
│       │   │   └── RepositoryModule.kt
│       │   │
│       │   ├── modules/
│       │   │   ├── quickinput/              # 快速输入模块
│       │   │   ├── capsule/                  # 胶囊管理模块
│       │   │   ├── sync/                     # 同步模块
│       │   │   └── notification/             # 提醒模块
│       │   │
│       │   └── shared/
│       │       ├── ui/base/
│       │       ├── data/mapper/
│       │       └── util/
│       │
│       └── res/
│
├── build.gradle.kts
└── settings.gradle.kts
```

### 2.3 技术栈

| 类别 | 技术选型 | 版本 |
|------|----------|------|
| 框架 | Jetpack Compose | 1.5.x |
| 架构 | MVVM + Clean Architecture | - |
| 依赖注入 | Hilt | 2.48 |
| 数据库 | Room | 2.6.x |
| 网络 | Retrofit + OkHttp | 2.9.x / 4.12.x |
| 异步 | Kotlin Coroutines + Flow | 1.7.x |
| 后台任务 | WorkManager | 2.9.x |
| 语音识别 | Android SpeechRecognizer | System |
| 导航 | Navigation Compose | 2.7.x |

---

## 3. 模块实施计划

### 3.1 模块总览

| 模块 | 工期估计 | 依赖 | 优先级 |
|------|----------|------|--------|
| 快速输入模块 | 3-4天 | Phase 1 | P0 |
| 胶囊管理模块 | 3-4天 | Phase 1 | P0 |
| 数据同步模块 | 3-4天 | Phase 2 | P1 |
| 通知提醒模块 | 2-3天 | Phase 2 | P2 |

### 3.2 详细模块计划

各模块详细实施计划请参考：

| 模块 | 文档路径 |
|------|----------|
| 快速输入模块 | `快速输入模块实现计划.md` |
| 胶囊管理模块 | `胶囊管理模块实现计划.md` |
| 数据同步模块 | `数据同步模块实现计划.md` |
| 通知提醒模块 | `通知提醒模块实现计划.md` |

---

## 4. 迭代计划

### 4.1 Phase 1: MVP 核心功能 (Week 1-2)

**目标**：完成快速输入和胶囊管理核心功能

| 任务 | 工期 | 负责 | 完成标准 |
|------|------|------|----------|
| 项目工程创建 | 0.5天 | Android | Gradle配置通过 |
| 数据库设计 | 1天 | Android | Room表结构评审 |
| 快速输入-语音 | 2天 | Android | 语音识别可用 |
| 快速输入-颜色 | 0.5天 | Android | 6色选择正常 |
| 胶囊列表 | 1天 | Android | 列表展示正常 |
| 胶囊CRUD | 1天 | Android | 增删改查可用 |
| 本地存储 | 1天 | Android | 数据持久化 |

### 4.2 Phase 2: 完善功能 (Week 3-4)

**目标**：完成搜索、同步、提醒功能

| 任务 | 工期 | 负责 | 完成标准 |
|------|------|------|----------|
| 全文搜索 | 1天 | Android | FTS搜索可用 |
| 胶囊编辑 | 1天 | Android | 编辑保存成功 |
| 回收站 | 1天 | Android | 删除恢复可用 |
| 同步基础 | 2天 | Android | 本地数据同步 |
| 提醒功能 | 2天 | Android | 定时提醒可用 |

### 4.3 Phase 3: 优化与测试 (Week 5-6)

**目标**：性能优化和全面测试

| 任务 | 工期 | 负责 | 完成标准 |
|------|------|------|----------|
| 性能优化 | 1天 | Android | 性能指标达标 |
| 小组件 | 1天 | Android | Widget可用 |
| 集成测试 | 2天 | 测试 | 测试用例通过 |
| Bug修复 | 2天 | Android | 严重Bug清零 |

---

## 5. 依赖关系图

```
┌──────────────────┐
│   quickinput     │──────────┐
│   (Input Module) │          │
└────────┬─────────┘          │
         │                    ▼
         │          ┌──────────────────┐
         │          │     capsule      │
         │          │ (Core Business)  │
         │          └────────┬─────────┘
         │                   │
         ▼                   ▼
┌──────────────────┐  ┌──────────────────┐
│   notification   │  │       sync       │
│  (Reminder Module) │ │  (Data Sync)    │
└──────────────────┘  └──────────────────┘
```

---

## 6. 数据库设计

### 6.1 核心表结构

| 表名 | 描述 | 索引 |
|------|------|------|
| flash_capsules | 胶囊主表 | type, status, created_at, deleted_at |
| capsule_attachments | 附件表 | capsule_id |
| tags | 标签表 | name |
| capsule_sync_queue | 同步队列 | status |

### 6.2 关键字段

```sql
CREATE TABLE flash_capsules (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    type TEXT NOT NULL DEFAULT 'BLUE',
    tags TEXT,
    content TEXT NOT NULL,
    voice_path TEXT,
    voice_duration INTEGER DEFAULT 0,
    reminder_time INTEGER,
    input_method TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'SAVED',
    voice_status TEXT NOT NULL DEFAULT 'COMPLETED',
    note_id TEXT,
    version INTEGER NOT NULL DEFAULT 1,
    sync_status TEXT NOT NULL DEFAULT 'PENDING',
    deleted_at INTEGER,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE INDEX idx_capsules_type ON flash_capsules(type);
CREATE INDEX idx_capsules_created ON flash_capsules(created_at);
CREATE INDEX idx_capsules_deleted ON flash_capsules(deleted_at);
```

---

## 7. API 接口设计

### 7.1 核心接口

| 方法 | 路径 | 描述 |
|------|------|------|
| GET | /api/v1/capsules | 获取胶囊列表 |
| GET | /api/v1/capsules/{id} | 获取单个胶囊 |
| POST | /api/v1/capsules | 创建胶囊 |
| PUT | /api/v1/capsules/{id} | 更新胶囊 |
| DELETE | /api/v1/capsules/{id} | 删除胶囊 |
| POST | /api/v1/capsules/sync | 同步数据 |

### 7.2 请求/响应格式

```kotlin
// 创建胶囊请求
data class CreateCapsuleRequest(
    val type: String,
    val content: String,
    val inputMethod: String,
    val tags: List<String>?,
    val voicePath: String?,
    val reminderTime: Long?
)

// 创建胶囊响应
data class CapsuleResponse(
    val id: String,
    val type: String,
    val content: String,
    val syncStatus: String,
    val createdAt: Long
)
```

---

## 8. 测试策略

### 8.1 测试分层

| 层级 | 覆盖率目标 | 工具 |
|------|------------|------|
| 单元测试 | > 80% | JUnit, MockK |
| 集成测试 | > 70% | Espresso, Fake |
| E2E测试 | 核心路径 100% | Espresso |

### 8.2 关键测试用例

| 模块 | 用例数 | 重点场景 |
|------|--------|----------|
| 快速输入 | 15 | 语音输入、颜色选择、保存 |
| 胶囊管理 | 20 | 列表、筛选、搜索、删除 |
| 数据同步 | 10 | 离线、同步、冲突 |
| 提醒 | 10 | 定时、取消、免打扰 |

---

## 9. 审计检查清单

### 9.1 功能完整性

- [ ] 语音输入功能实现
- [ ] 手动输入功能实现
- [ ] 多色类型分类实现（无 GRAY）
- [ ] 胶囊列表展示实现
- [ ] 颜色筛选实现
- [ ] 关键词搜索实现
- [ ] 胶囊详情查看实现
- [ ] 胶囊编辑实现
- [ ] 胶囊删除/恢复实现
- [ ] 本地存储实现
- [ ] 同步功能实现
- [ ] 定时提醒实现

### 9.2 性能达标

- [ ] 冷启动 < 500ms
- [ ] 语音识别 < 1000ms
- [ ] 列表加载 < 300ms
- [ ] 搜索响应 < 200ms
- [ ] 滚动帧率 60fps

### 9.3 代码质量

- [ ] Clean Architecture 分层清晰
- [ ] MVVM 模式正确使用
- [ ] 依赖注入配置完整
- [ ] 异常处理完善
- [ ] 单元测试覆盖率 > 80%

---

## 10. 交付物

### 10.1 代码交付

- 完整 Android 项目源码
- Gradle 构建配置
- CI/CD 流水线配置

### 10.2 文档交付

- 架构设计文档
- API 接口文档
- 数据库设计文档
- 模块实现计划
- 测试用例文档

### 10.3 测试交付

- 单元测试代码
- 集成测试代码
- 测试报告

---

## 11. 附录

### 11.1 术语表

| 术语 | 定义 |
|------|------|
| MVP | Minimum Viable Product，最小可行产品 |
| MVVM | Model-View-ViewModel，视图模型架构 |
| Clean Architecture | 清晰架构，分层设计 |
| FTS | Full-Text Search，全文搜索 |
| Room | Android 本地数据库框架 |

### 11.2 参考文档

| 文档 | 路径 |
|------|------|
| PRD 原文 | `../闪念胶囊功能prd/` |
| 快速输入模块计划 | `快速输入模块实现计划.md` |
| 胶囊管理模块计划 | `胶囊管理模块实现计划.md` |
| 数据同步模块计划 | `数据同步模块实现计划.md` |
| 通知提醒模块计划 | `通知提醒模块实现计划.md` |

---

*文档版本：v1.0 | 创建日期：2026/04/09 | 状态：待审计*
