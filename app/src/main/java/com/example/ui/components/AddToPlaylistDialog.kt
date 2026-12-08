package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Playlist

/**
 * 统一的「添加到播放列表」弹窗：所有保存入口共用。
 * 不再按视频/图片/音频分类，所有列表混排并一次性滚动展示；
 * 也不限定固定落点，用户可自由选择或新建列表。
 *
 * @param hint 顶部说明文案
 * @param allowCreate 是否允许新建列表
 */
@Composable
fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    title: String,
    confirmLabel: String = "确认",
    hint: String? = null,
    allowCreate: Boolean = true,
    onConfirm: (name: String, playlistId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedId by remember(playlists) {
        mutableStateOf(playlists.firstOrNull()?.id)
    }
    var newName by remember { mutableStateOf("") }
    var useNew by remember { mutableStateOf(false) }

    val selected = playlists.find { it.id == selectedId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (hint != null) {
                    Text(
                        text = hint,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (playlists.isEmpty()) {
                    Text(
                        text = "暂无播放列表，可在下方新建",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "全部列表（共 ${playlists.size} 个，可上下滚动查看）",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    // 固定在弹窗内滚动，列表再多也能全部查看
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(playlists, key = { it.id }) { pl ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        selectedId = pl.id
                                        useNew = false
                                    }
                                    .padding(6.dp)
                            ) {
                                RadioButton(
                                    selected = !useNew && selectedId == pl.id,
                                    onClick = {
                                        selectedId = pl.id
                                        useNew = false
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${pl.name}（${pl.items.size} 项）",
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    // 明确的滚动视觉提示
                    if (playlists.size > 4) {
                        Text(
                            text = "↑↓ 列表可滚动，下面还有更多",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                if (allowCreate) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = {
                            newName = it
                            useNew = it.isNotBlank()
                        },
                        label = { Text("或新建列表") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetId = if (useNew) null else selected?.id
                    val targetName = if (useNew) newName.trim() else selected?.name.orEmpty()
                    if (targetName.isBlank()) {
                        return@Button
                    }
                    onConfirm(targetName, targetId)
                },
                enabled = useNew || selected != null
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
