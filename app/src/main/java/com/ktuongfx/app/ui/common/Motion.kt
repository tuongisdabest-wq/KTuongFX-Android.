package com.ktuongfx.app.ui.common

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/** Bấm vào thì thu nhỏ nhẹ còn 96% (không có gợn sóng), thả ra thì về lại. */
fun Modifier.pressClickable(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "press")
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

/**
 * Hiện dần + trượt nhẹ từ dưới lên, chỉ lần đầu mục xuất hiện ([key] đã nằm trong [seen] thì hiện luôn,
 * để cuộn lên xuống trong danh sách lười không bị chạy lại hiệu ứng).
 */
fun Modifier.fadeInOnce(seen: MutableSet<String>, key: String, delayMs: Int = 0): Modifier = composed {
    val first = remember { key !in seen }
    var shown by remember { mutableStateOf(!first) }
    LaunchedEffect(Unit) {
        seen.add(key)
        shown = true
    }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(durationMillis = 450, delayMillis = delayMs), label = "fadeIn")
    graphicsLayer {
        alpha = a
        translationY = (1f - a) * 24f
    }
}
