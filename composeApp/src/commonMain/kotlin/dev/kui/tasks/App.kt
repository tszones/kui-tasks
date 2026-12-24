package dev.kui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.button.KuiButton
import dev.kui.ui.components.button.KuiButtonText
import dev.kui.ui.components.button.KuiButtonVariant
import dev.kui.ui.components.checkbox.KuiCheckbox
import dev.kui.ui.components.input.KuiInput
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.theme.KuiAppearance
import dev.kui.ui.theme.KuiTheme
import dev.kui.ui.theme.LocalKuiColors
import kotlinx.coroutines.delay

@Composable
fun App(store: TaskStore = rememberTaskStore()) {
    val state by store.state.collectAsState()
    val appearance = when (state.themeMode) {
        "dark" -> KuiAppearance.Dark
        "light" -> KuiAppearance.Light
        else -> KuiAppearance.System
    }
    KuiTheme(appearance = appearance) {
        Box(
            Modifier.fillMaxSize().background(LocalKuiColors.current.background).safeDrawingPadding().imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            TaskScreen(state, store)
        }
    }
}

@Composable
private fun TaskScreen(state: AppState, store: TaskStore) {
    var todayOnly by rememberSaveable { mutableStateOf(false) }
    var now by rememberSaveable { mutableStateOf(nowMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = nowMillis()
            delay(60_000 - now % 60_000)
        }
    }
    val tasks = if (todayOnly) state.todayTasks(now) else state.visibleTasks().sortedBy { it.completed }
    Column(
        Modifier.widthIn(max = 720.dp).fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        KuiText("Kui Tasks", variant = KuiTextVariant.Heading)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (today in listOf(true, false)) {
                KuiButton(
                    onClick = { todayOnly = today },
                    variant = if (today == todayOnly) KuiButtonVariant.Secondary else KuiButtonVariant.Ghost,
                ) { KuiButtonText(if (today) "今天" else "所有任务") }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (tasks.isEmpty()) {
                KuiText(if (todayOnly) "今天没有待办" else "在下方添加第一个任务", color = LocalKuiColors.current.mutedForeground)
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(tasks, key = { it.id }) { task ->
                        TaskRow(task, now) { store.toggleComplete(task.id) }
                    }
                }
            }
        }
        QuickAdd { parsed ->
            val list = state.visibleLists().firstOrNull { it.name == parsed.listNameHint }
            val added = store.addTask(
                title = parsed.title, listId = list?.id ?: INBOX_ID, dueAt = parsed.dueAt,
                priority = parsed.priority ?: 0, tags = parsed.tags,
            )
            if (todayOnly && added !in store.state.value.todayTasks()) {
                todayOnly = false
            }
        }
    }
}

@Composable
private fun TaskRow(task: Task, now: Long, toggle: () -> Unit) {
    val colors = LocalKuiColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(task.completed, role = Role.Checkbox) { toggle() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KuiCheckbox(checked = task.completed, onCheckedChange = null)
        Column(Modifier.weight(1f)) {
            KuiText(task.title, color = if (task.completed) colors.mutedForeground else colors.foreground)
            task.dueAt?.let {
                KuiText(formatDueAt(it, now), variant = KuiTextVariant.Caption, color = colors.mutedForeground)
            }
        }
    }
}

@Composable
private fun QuickAdd(add: (Parsed) -> Unit) {
    var draft by rememberSaveable { mutableStateOf("") }
    fun submit() {
        val parsed = QuickAddParser.parse(draft)
        if (parsed.title.isBlank()) return
        add(parsed)
        draft = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KuiInput(
            value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f),
            placeholder = "明天 9:00 交房租 !高 #家",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
        KuiButton(onClick = ::submit, enabled = draft.isNotBlank()) { KuiButtonText("添加") }
    }
}
