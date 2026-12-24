# Kui Tasks 界面

`App(store)` 订阅同一份 `TaskStore`。界面位于 `composeApp/src/commonMain/kotlin/dev/kui/tasks/`，通过 `kui.json` 配置的 Kui CLI 安装组件。使用 `./gradlew :composeApp:run` 预览桌面端。

- `App.kt` 和 `Navigation.kt` 管理页面、清单和弹窗。宽度达到 720 dp 时显示侧栏，窄屏从底栏进入清单、搜索等页面。「已完成」在清单页下方，设置也可以从今天页进入。
- `TaskPage.kt` 展示今天、最近 7 天、单个清单、搜索和已完成。点复选框切换状态，点标题编辑，行尾菜单可以删除。今天的零点任务按全天处理，指定时分的任务到时后归入已逾期。`Calendar.kt` 负责本地时间转换、中文选择器和周一开头的月历。
- `Controls.kt` 提供快速添加等通用控件。例如输入 `明天 9:00 交房租 !高 #家 @生活`。没有指定日期时，今天和最近 7 天默认今天，日历默认选中日，清单则不设到期日。找不到指定清单时保留当前清单，其他页面使用收集箱。
- `TaskDetails.kt` 在宽屏使用 Dialog，窄屏使用全屏 Sheet。有效修改即时保存。提醒默认选到期日的 09:00，无到期日时用今天。重复选项只写入 `repeat`，不自动创建下次任务。
- `Settings.kt` 管理主题和同步。应用在已绑定时启动同步，任务或清单变更后等待 2.5 秒再同步。请求串行执行，失败时保留本地数据，在设置页手动重试。同步码可以选中复制，请勿将已绑定的设置页截图公开。

运行 `./gradlew :composeApp:assembleDebug :composeApp:desktopTest` 检查构建和回归测试。`TaskPageTest` 覆盖快速添加、搜索和逾期规则，`SyncControllerTest` 使用模拟客户端覆盖并发编辑、延迟上传与离线错误。
