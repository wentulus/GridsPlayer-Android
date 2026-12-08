package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * 关于页面：介绍应用特色功能、使用技巧，并展示微信、支付宝赞赏码。
 * 由溢出菜单「关于」或初次安装首次启动时显示。
 */
@Composable
fun AboutScreen(onClose: () -> Unit) {
    BackHandler { onClose() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "关于 Grids",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "关闭")
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = "一个支持瀑布流模式和分屏模式播放视频/图片/音频的轻量播放器。",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                GroupSection(title = "特色功能") {
                    FeatureItem("多窗口网格播放", "支持预设/自定义、智能布局，每个窗口可独立选片调节。")
                    FeatureItem("瀑布流连播", "上下滑动切换视频，自动播放相邻内容，适合连续刷片。")
                    FeatureItem("A-B 循环与无损导出", "在播放页设置 A、B 两点循环，随时把片段无损导出到源目录。")
                    FeatureItem("本地与 SAF 收藏", "收藏系统文件夹与外部存储目录，无需全盘扫描即可浏览。")
                    FeatureItem("播放列表与网络流", "支持A-B循环和多窗口播放存入播放列表，支持 http / https / rtsp 等网络串流。")
                }

                GroupSection(title = "使用技巧") {
                    TipItem("上下划动画面左侧/中间/右侧，可分别调节亮度/换视频/音量。")
                    TipItem("长按媒体卡片进入多选，可批量删除或网格播放。")
                    TipItem("播放页点按空白处显示 / 隐藏控件，拖动底部控制栏可调整位置。")
                    TipItem("网格播放时，可将其中一个全屏播放，并返回网格播放。")
                }

                GroupSection(title = "支持作者") {
                    Text(
                        text = "如果这个应用帮到了你，欢迎请作者喝杯汽水。你的支持是作者持续更新的动力。",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SupportQrCode(
                        title = "微信扫一扫",
                        imageRes = R.drawable.about_reward_wechat
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    SupportQrCode(
                        title = "支付宝扫一扫",
                        imageRes = R.drawable.about_reward_alipay,
                        aspectRatio = 681f / 1024f
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

/** 可折叠的信息分组，点击标题展开 / 收起 */
@Composable
private fun GroupSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .clickable { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "收起" else "展开",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                content = content
            )
        }
    }
}

@Composable
private fun FeatureItem(title: String, description: String) {
    Column(modifier = Modifier.padding(vertical = 5.dp)) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = description,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TipItem(text: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text("· ", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
        Text(
            text = text,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SupportQrCode(
    title: String,
    imageRes: Int,
    aspectRatio: Float = 1f
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .width(260.dp)
                .aspectRatio(aspectRatio)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
