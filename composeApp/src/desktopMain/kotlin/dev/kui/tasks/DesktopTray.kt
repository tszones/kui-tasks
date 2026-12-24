package dev.kui.tasks

import java.awt.GraphicsEnvironment
import java.awt.Image
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

internal class DesktopTray private constructor(
    private val systemTray: SystemTray,
    private val trayIcon: TrayIcon,
    private val onReminderClick: (String) -> Unit,
) : AutoCloseable {
    private var pendingReminderTaskId: String? = null

    fun displayReminder(task: Task): Boolean = try {
        pendingReminderTaskId = task.id
        trayIcon.displayMessage(
            "Kui Tasks 提醒",
            task.title.ifBlank { "任务提醒" },
            TrayIcon.MessageType.INFO,
        )
        true
    } catch (_: Exception) {
        false
    }

    override fun close() {
        runCatching { systemTray.remove(trayIcon) }
    }

    private fun handlePrimaryClick() {
        val reminder = pendingReminderTaskId
        pendingReminderTaskId = null
        if (reminder != null) onReminderClick(reminder) else onToggleClick()
    }

    private var onToggleClick: () -> Unit = {}

    init {
        trayIcon.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(event: MouseEvent) {
                if (event.button == MouseEvent.BUTTON1) handlePrimaryClick()
            }
        })
    }

    companion object {
        fun create(
            onToggle: () -> Unit,
            onQuickAdd: () -> Unit,
            onQuit: () -> Unit,
            onReminderClick: (String) -> Unit,
        ): DesktopTray? {
            return try {
                if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) return null
                val tray = SystemTray.getSystemTray()
                val iconSize = tray.trayIconSize?.width ?: 16
                val image = loadDesktopIcon(if (iconSize <= 16) 16 else if (iconSize <= 32) 32 else 64)
                    ?: fallbackImage()
                val icon = TrayIcon(image, "Kui Tasks")
                icon.isImageAutoSize = true
                val popup = PopupMenu()
                val toggleItem = MenuItem("显示/隐藏窗口")
                toggleItem.addActionListener { onToggle() }
                val quickItem = MenuItem("快速添加")
                quickItem.addActionListener { onQuickAdd() }
                val quitItem = MenuItem("退出")
                quitItem.addActionListener { onQuit() }
                popup.add(toggleItem)
                popup.add(quickItem)
                popup.addSeparator()
                popup.add(quitItem)
                icon.popupMenu = popup
                tray.add(icon)
                DesktopTray(tray, icon, onReminderClick).also { it.onToggleClick = onToggle }
            } catch (_: Throwable) {
                null
            }
        }
    }
}

internal fun loadDesktopIcon(size: Int): Image? = try {
    DesktopTray::class.java.getResourceAsStream("/icons/tray-$size.png")?.use { ImageIO.read(it) }
} catch (_: Exception) {
    null
}

private fun fallbackImage(): Image {
    val image = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
    val g = image.createGraphics()
    try {
        g.color = java.awt.Color(24, 24, 27)
        g.fillRoundRect(0, 0, 16, 16, 5, 5)
        g.color = java.awt.Color.WHITE
        g.drawLine(4, 8, 7, 11)
        g.drawLine(7, 11, 12, 5)
    } finally {
        g.dispose()
    }
    return image
}
