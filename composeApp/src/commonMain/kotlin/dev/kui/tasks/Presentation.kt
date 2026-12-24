package dev.kui.tasks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.icon.KuiIcon
import dev.kui.ui.components.surface.KuiSurface
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.theme.*

/** Shared rhythm for settings, detail fields and quiet informational surfaces. */
@Composable
internal fun FormSection(title: String, description: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalKuiSpacing.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            KuiText(title, variant = KuiTextVariant.Title)
            if (description != null) Hint(description)
        }
        KuiSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.lg), content = content)
        }
    }
}

@Composable
internal fun EmptyState(title: String, description: String, icon: ImageVector, modifier: Modifier = Modifier) {
    val spacing = LocalKuiSpacing.current
    val colors = LocalKuiColors.current
    Column(modifier.fillMaxWidth().padding(horizontal = spacing.xl, vertical = spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        KuiSurface(color = colors.muted, border = null, shape = RoundedCornerShape(LocalKuiRadius.current.lg)) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                KuiIcon(icon, null, size = 26.dp, color = colors.mutedForeground)
            }
        }
        KuiText(title, variant = KuiTextVariant.Title, textAlign = TextAlign.Center)
        KuiText(description, Modifier.widthIn(max = 280.dp), KuiTextVariant.Body,
            colors.mutedForeground, textAlign = TextAlign.Center)
    }
}
