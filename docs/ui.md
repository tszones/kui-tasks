# Kui Tasks 界面

`App(store, desktopHost, sharedToaster)` 订阅同一份 `TaskStore`；Android 默认调用 `App()` 且 `desktopHost = null`，桌面端注入 `DesktopHost` 提供托盘的可用状态、拖放提示和导入导出入口。界面位于 `composeApp/src/commonMain/kotlin/dev/kui/tasks/`，通过 `kui.json` 配置的 Kui CLI 安装组件。使用 `./gradlew :composeApp:run` 预览桌面端。

- `App.kt` 和 `Navigation.kt` 管理页面、清单、弹窗、快捷键和撤销。宽度达到 720 dp 时显示侧栏，窄屏从底栏进入清单、搜索等页面。「已完成」在清单页下方，设置也可以从今天页进入。桌面端在窗口预览键事件中拦截 `Ctrl+N`、`Ctrl+F`、`Ctrl+1`–`Ctrl+5`、`Ctrl+Enter`、`Ctrl+Z`、`Esc`、`F1`；输入框通过 `trackTextFocus()` 报告焦点，`Ctrl+Z` 不会抢文本撤销，字母输入不被拦截。完成或删除后显示带「撤销」的 Toast，撤销按操作前后快照只恢复仍未被再次编辑的实体。`F1` 或设置里的「查看快捷键」打开快捷键列表；拖放经过时显示全屏简洁提示层。
- `TaskPage.kt` 展示今天、最近 7 天、单个清单、搜索和已完成。点复选框切换状态，点标题编辑，行尾菜单可以完成、编辑、复制标题或删除。今天的零点任务按全天处理，指定时分的任务到时后归入已逾期。搜索框支持 `Ctrl+F` 聚焦和 `Esc` 清空；快速添加使用多行 KuiTextarea：`Enter` 添加，`Shift+Enter` 插入换行，解析时空白折叠为空格。`Calendar.kt` 负责本地时间转换、中文选择器和周一开头的月历。
- `Controls.kt` 提供快速添加等通用控件。例如输入 `明天 9:00 交房租 !高 #家 @生活`。没有指定日期时，今天和最近 7 天默认今天，日历默认选中日，清单则不设到期日。找不到指定清单时保留当前清单，其他页面使用收集箱。
- `TaskDetails.kt` 在宽屏使用 Dialog，窄屏使用全屏 Sheet。有效修改即时保存；`Ctrl+Enter` 在详情内完成或取消完成并关闭详情。提醒默认选到期日的 09:00，无到期日时用今天。重复选项只写入 `repeat`，不自动创建下次任务。
- `Settings.kt` 管理主题、桌面能力和同步。桌面段显示系统托盘可用性、关闭到托盘开关、`桌面提醒已启用`、JSON/Markdown 导出、JSON 导入和快捷键入口；不支持的托盘环境会禁用开关并说明关闭窗口会直接退出。导入按实体 ID 与 `updatedAt` 合并，保留本地较新的数据以及本地主题、同步码和未同步游标；JSON 备份带 `app`、`schemaVersion`、`exportedAt` 和完整 `AppState`。Markdown 按清单输出 `- [ ]`/`- [x]` 清单。应用在已绑定时启动同步，任务或清单变更后等待 2.5 秒再同步。请求串行执行，失败时保留本地数据，在设置页手动重试。同步码可以选中复制，请勿将已绑定的设置页截图公开。
- 桌面端 `Main.kt` 管理窗口壳、托盘、拖放、提醒调度和文件对话框：托盘不可用时优雅跳过；关闭按钮在托盘可用且 `closeToTray` 开启时隐藏窗口，`Ctrl+Q`/托盘退出总是退出。提醒每 500 ms 检查 `remindAt`，按任务 ID 与提醒时间记录已触发键到 `~/.kui-tasks/reminders.json`；启动时补发一次逾期提醒，完成或删除的任务不提醒。投递顺序为托盘气泡、Linux `notify-send`（需 D-Bus 会话）、应用内 Toast 加置前窗口，Toast 的「查看」可定位任务。

运行 `./gradlew :composeApp:assembleDebug :composeApp:desktopTest` 检查构建和回归测试。`TaskPageTest` 覆盖快速添加、搜索和逾期规则，`SyncControllerTest` 使用模拟客户端覆盖并发编辑、延迟上传与离线错误；桌面端 `DesktopFeaturesTest` 覆盖快捷键映射、提醒去重/过期、备份与导入合并、Markdown 导出、撤销，`DesktopDropTest` 直接调用拖放处理逻辑覆盖文本、文件和无效输入。
