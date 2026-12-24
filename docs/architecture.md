# Kui Tasks 客户端与同步协议 v1

## 模块与运行环境

单模块 `composeApp` 使用 JDK 17、Gradle 8.13、AGP 8.13.0、Kotlin 2.3.10 和 Compose Multiplatform 1.10.1。这个组合同时支持单模块 `androidTarget()`、compileSdk 35 和 Kui Dialog。Android 的 applicationId 是 `dev.kui.tasks`，minSdk 26，targetSdk 35。桌面入口是 `dev.kui.tasks.MainKt`。

- `commonMain/kotlin/dev/kui/tasks/` 下的应用 API 都在 `dev.kui.tasks` 包。`App(store, desktopHost, sharedToaster)` 使用平台默认存储，测试或宿主可注入 `App(store)`；Android 不传 `desktopHost`，桌面能力保持关闭。
- `androidMain` 提供 `MainActivity` 和 `AndroidLocalStore(context)`。Android 用 `AtomicFile` 保存 `filesDir/state.json`。
- `desktopMain` 提供 `Main.kt` 和 `DesktopLocalStore()`。桌面端在 `~/.kui-tasks/` 内写临时文件，原子替换 `state.json`；窗口几何保存在 `window.json`，已触发的桌面提醒键保存在 `reminders.json`。桌面还提供 `DesktopTray`（AWT `SystemTray`，不可用时返回 null）、`DesktopTransfer`（FileDialog、JSON/Markdown 导出、导入合并、拖放处理）、`DesktopReminders`（轮询调度与通知投递）和 `DesktopHost`（共享 UI 与桌面能力之间的桥）。
- `commonMain/kotlin/ui/` 是 Kui CLI 0.9.0 按 `kui.json` 写入的源码，包名是 `dev.kui.ui.*`。保留 `.kui/` 版本记录。新增组件在根目录运行 `npx kui-kt@latest add <name>`，例如 `npx kui-kt@latest add icon/search`。Kui 采用 [MIT 许可](licenses/kui.txt)，图标使用 [Lucide 和 Feather 许可](licenses/lucide.txt)。

## 数据与 UI 调用

`Models.kt` 的 `AppState` 保存 `lists: List<TaskList>`、`tasks: List<Task>`、`syncKey: String? = null`、`lastSyncAt: Long = 0`、`themeMode: String = "system"`、`themeAccent: String = "neutral"`、`closeToTray: Boolean = true`。初始清单是 `id = "inbox"`、`name = "收集箱"`、`icon = "inbox"`、`updatedAt = 1` 的保留项。其他实体的 ID 是客户端生成的 UUID 字符串。所有时间戳都是 Unix 毫秒，日期计算使用设备本地时区，可在测试中传入 `TimeZone`。

`TaskStore(local: LocalStore, clock: () -> Long = ::nowMillis)` 读取一次本地 JSON。`LocalStore` 提供 `load(): String?` 和 `save(json: String)`。在 Compose 中用 `val state by store.state.collectAsState()` 订阅 `StateFlow<AppState>`。同一份文件使用一个写入实例，在 UI 线程串行调用。每次变更同步保存整个快照，保存成功才发布新状态。文件中含明文同步码，不要记录或上传整个快照。

| 入口 | 语义 |
| --- | --- |
| `state.visibleLists()` / `visibleTasks()` | 去除 `deleted`，按 `order` 升序，任务包含子任务与已完成项 |
| `listTasks(listId)` / `subtasks(parentId)` | 按清单或直接父任务筛选可见任务 |
| `todayTasks(now)` | 未完成且有截止时间，包含所有逾期项和本地今天，到明天零点前 |
| `upcoming(now, days = 7)` | 从今天零点到第 `days` 天零点，左闭右开，只含未完成项，按截止时间排序 |
| `completed()` | 已完成且未删除，按完成时间倒序 |
| `store.addList(name, color, icon)` / `renameList(id, name)` / `updateList(list)` | 新建返回 `TaskList`，修改可传 `list.copy(...)`。保留收集箱不可修改或删除 |
| `deleteList(id)` | 标记清单已删除，将其所有未删除任务移到 `INBOX_ID`，一并更新时间戳 |
| `addTask(title, listId = INBOX_ID, notes, dueAt, remindAt, priority, tags, parentId, repeat)` | 仅标题必填，返回 `Task`。创建子任务时传入父任务的 `listId` 和 `parentId` |
| `updateTask(task)` / `toggleComplete(id)` / `deleteTask(id)` | 以 `task.copy(...)` 编辑，完成时记录 `completedAt`，撤销时清空。删除会递归标记所有后代 |
| `setTheme(mode, accent)` | 保存 `system`、`light`、`dark` 与强调色。当前壳只应用明暗模式 |
| `setSyncKey(key)` | 空白键会清除绑定。更换或清除键时重置游标并保留本地数据，下次同步将合并全部本地实体 |
| `setCloseToTray(enabled)` | 保存桌面关闭按钮是否隐藏到托盘，默认 `true`；无托盘环境下不生效 |
| `importBackup(incoming)` | 用 `TaskTransfer.mergeImport` 按清单/任务 ID 和 `updatedAt` 合并，本地较新或同时间戳保留本地；导入实体的 `updatedAt` 至少提升到当前时间戳（高于 `lastSyncAt`），保留本地 `syncKey`、`lastSyncAt`、主题与 `closeToTray`。返回新增/更新计数 |
| `applyUndo(before, after)` | 只恢复从 `before` 到 `after` 发生变化且当前仍等于 `after` 的实体，避免覆盖撤销后的新编辑；恢复的实体获得更高 `updatedAt` 以便同步上传 |

`TaskTransfer` 定义备份格式 `BackupDocument(app = "Kui Tasks", schemaVersion = 1, exportedAt, state: AppState)`；`decodeBackup` 同时接受这种包装和原始 `AppState` JSON，拒绝损坏、非对象、错误 app 或不支持的版本。`exportMarkdown` 按可见清单顺序输出 `- [ ]` / `- [x]` 行。`parseDropText` 按行 trim、跳过空行，用 `QuickAddParser` 解析，最多取 `MAX_DROP_TASKS = 50` 行并统计跳过/截断数量；`TaskStore.importQuickText`（扩展函数）按 `@清单名` 命中清单，否则放入指定默认清单（拖放时为收集箱）。

桌面提醒由 `ReminderPlanner` 计算：筛选未完成、未删除且 `remindAt <= now` 的任务，以 `(taskId, remindAt)` 为键记录已触发，持久化到 `reminders.json`；启动时清点一次逾期项，之后每 500 ms 检查并触发新到期项，已完成/已删除任务不提醒，修改 `remindAt` 后新键会再次触发。投递优先级为 `TrayIcon.displayMessage`、Linux `notify-send`（仅当存在 `DBUS_SESSION_BUS_ADDRESS`）、应用内 Toast 并置前窗口；后两种不回写任务数据。桌面快捷键由 `Shortcuts.kt` 的 `shortcutAction` 计算，`Window` 预览键事件调用 `DesktopHost.shortcutHandler`；输入框通过 `trackTextFocus()` 上报焦点，`Ctrl+Z` 在文本焦点下交回文本字段，`Ctrl+N`/`Ctrl+F` 在输入框内仍可用。`UndoController` 为桌面完成/删除操作显示带「撤销」的 Toast。

`QuickAddParser.parse(text, now, zone)` 返回 `Parsed(title, dueAt, priority, tags, listNameHint)`。示例 `明天 9:00 交房租 !高 #家 @生活` 生成标题 `交房租`、明天九点、优先级 `3`、标签 `["家"]` 和清单提示 `生活`。优先级、标签与 `@清单名` 按空白分词，标签去重。只解析第一个日期和时间。仅写时间默认今天，仅写日期按本地零点保存。星期几取含今天的下一次，月日取最近的有效日期。`formatDueAt(dueAt, now, zone)` 省略零点，UI 自行决定逾期提示。Android 在 Activity 暂停/恢复时刷新提醒调度和小组件；桌面端按 `remindAt` 在进程存活（包括隐藏到托盘）时调度并投递提醒，行为只影响 `desktopMain` 的调度器，Android 的 `ReminderScheduler`/`ReminderReceiver` 未改动。重复规则只保存字段，不自动生成下次任务。

## HTTP 契约

默认根地址为 `https://tasks.tszones.com`，可用 `KtorSyncClient(baseUrl = ...)` 覆盖。响应为 JSON。调用方负责保管同步码和关闭客户端。首次创建使用 `store.setSyncKey(client.createAccount().syncKey)`，已有同步码直接调用 `setSyncKey`。客户端不会自动注册。`store.sync(client)` 执行一次增量同步。`Settings.kt` 的 `SyncController` 在绑定后启动时同步，并在任务/清单编辑后延迟 2.5 秒上传；设置页也可手动同步。已打开的其它设备通过「立即同步」拉取远端变更，当前没有周期拉取或推送通知。

### `POST /api/v1/account`

空请求体，无同步码。成功返回非空字符串字段 `syncKey`。

```json
{"syncKey":"<opaque-key>"}
```

### `POST /api/v1/sync`

请求头为 `Content-Type: application/json`、`X-Sync-Key: <opaque-key>`。同步码只放在请求头。服务端按账号和实体类型隔离 ID。请求体固定为 `{since: Long, lists: TaskList[], tasks: Task[]}`。以下为完整字段示例。

```json
{
  "since": 0,
  "lists": [
    {"id":"inbox","name":"收集箱","color":"#64748B","icon":"inbox","order":0,"updatedAt":1,"deleted":false}
  ],
  "tasks": [
    {
      "id":"79817bd8-68a9-4ca1-b359-d554c759e680","listId":"inbox","title":"交房租",
      "notes":"","dueAt":1798765200000,"remindAt":null,"priority":3,"tags":["家"],
      "completed":false,"completedAt":null,"parentId":null,"order":0.0,"repeat":null,
      "createdAt":1798680000000,"updatedAt":1798680000000,"deleted":false
    }
  ]
}
```

- `TaskList` 的 `id`、`name`、`color`（`#RRGGBB`）、`icon` 为字符串，`order` 为 Int，`updatedAt` 为 Long，`deleted` 为布尔值。
- `Task` 的 `id`、`listId`、`title`、`notes` 为字符串，`parentId`、`repeat` 为可空字符串。`order` 为有限 Double，`priority` 为 0 无、1 低、2 中、3 高。`tags` 为字符串数组。`completed`、`deleted` 为布尔值。`createdAt`、`updatedAt` 为 Long，`dueAt`、`remindAt`、`completedAt` 为可空 Long。
- 请求和响应都传完整实体，含默认值、空数组和 `null`。删除用 `deleted: true` 的完整实体表示，保留墓碑。客户端忽略未知字段。主题和同步设置仅在本机保存。

成功响应固定为 `{now: Long, lists: TaskList[], tasks: Task[]}`。例如没有变化时返回以下内容。

```json
{"now":1798680000100,"lists":[],"tasks":[]}
```

1. `SyncClient.sync(state)` 将 `lastSyncAt` 作为 `since`，上传 `updatedAt > since` 的清单和任务，包括墓碑。首次 `since = 0`。也可直接调用 `sync(syncKey, since, changedLists, changedTasks)`。
2. 服务端按 ID 比较 `updatedAt`，新记录插入，严格更新的版本覆盖旧版本。时间相同保留服务端现值。服务端另存单调递增的账号时钟和 `changed_at`，按服务端变更时钟（或实体时间戳）返回 `since` 之后的实体，包括墓碑和迟到的离线写入。`now` 是本轮事务返回的不透明游标，不能用客户端时钟替代。详见 [server/README.md](../server/README.md)。
3. `SyncMerge.merge(local, result, sent = local)` 按 ID 合并，较新的版本胜出，同时间戳采用服务端返回值。未返回的记录继续保留。`TaskStore.sync` 传入请求发出时的 `sent`，同步期间仍胜出的本地编辑会保留在新游标之后。若同步码或游标已变更，忽略旧响应。每次只发起一次同步，等待完成再发下一次。
4. 成功落盘才推进 `lastSyncAt = now`。网络、HTTP 和解码失败抛给调用方，原状态保留。服务端的独立变更时钟防止迟到写入被游标漏掉；实体冲突仍按客户端 `updatedAt` 选胜者，因此设备时钟偏差仍可能影响冲突结果。
