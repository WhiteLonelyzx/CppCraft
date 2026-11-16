package com.cppcraft.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.cppcraft.studio.IdeViewModel

/** Adds a hover tint (mouse / trackpad only) while keeping the modifier chain intact. */
@Composable
fun Modifier.hoverBackground(shape: Shape = RoundedCornerShape(6.dp), color: Color? = null): Modifier {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val tint = color ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    return this
        .hoverable(source)
        .background(if (hovered) tint else Color.Transparent, shape)
}

/** Desktop-only project file list shown beside the editor. */
@Composable
fun FileSidePanel(vm: IdeViewModel, modifier: Modifier = Modifier, onNewFile: () -> Unit) {
    val project = vm.project ?: return
    val sources = remember(project.dir.absolutePath, project.createdAt) { project.sources() }
    Column(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("文件", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onNewFile,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            ) { Text("＋", style = MaterialTheme.typography.labelLarge) }
        }
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(sources, key = { it.absolutePath }) { file ->
                val active = vm.activeFile?.file?.absolutePath == file.absolutePath
                Row(
                    Modifier
                        .fillMaxWidth()
                        .hoverBackground(RectangleShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                        )
                        .clickable { vm.openFile(file) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        project.relativePath(file),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        Text(
            project.name + " · " + project.options.targetName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(10.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Opens a context menu on a real right mouse button press (secondary button). */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.onSecondaryClick(onSecondary: () -> Unit): Modifier = this.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                onSecondary()
                event.changes.forEach { it.consume() }
            }
        }
    }
}
