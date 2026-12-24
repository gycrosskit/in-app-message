package io.github.gycrosskit.inappmessage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import com.dgtang.live.kuikly.core.ui.KuiklyTheme
import com.dgtang.live.kuikly.core.ui.appClickable
import com.dgtang.live.kuikly.core.ui.component.AppDialog
import com.dgtang.live.kuikly.core.ui.component.AppText
import com.tencent.kuikly.compose.foundation.background
import com.tencent.kuikly.compose.foundation.layout.Row
import com.tencent.kuikly.compose.foundation.layout.fillMaxWidth
import com.tencent.kuikly.compose.foundation.layout.heightIn
import com.tencent.kuikly.compose.foundation.layout.padding
import com.tencent.kuikly.compose.foundation.shape.RoundedCornerShape
import com.tencent.kuikly.compose.ui.Alignment
import com.tencent.kuikly.compose.ui.Modifier
import com.tencent.kuikly.compose.ui.platform.LocalConfiguration
import com.tencent.kuikly.compose.ui.semantics.Role
import com.tencent.kuikly.compose.ui.text.style.TextAlign
import com.tencent.kuikly.compose.ui.text.style.TextOverflow
import com.tencent.kuikly.compose.ui.unit.dp
import com.tencent.kuikly.compose.ui.unit.sp

@Composable
internal fun MessageContent(message: InAppMessage, onShown: () -> Unit, onPrimary: () -> Unit, onClose: () -> Unit) {
    when (message) {
        is Banner -> {
            MessageBanner(message, onClose)
            SideEffect(onShown)
        }
        is MessageDialog -> AppDialog(
            title = message.title,
            confirmText = message.positiveText,
            onConfirm = onPrimary,
            dismissText = message.negativeText,
            onDismiss = onClose,
            cancelable = true,
        ) {
            SideEffect(onShown)
            AppText(
                message.text,
                modifier = Modifier.fillMaxWidth(),
                color = KuiklyTheme.colors.dialogText,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MessageBanner(message: Banner, onClose: () -> Unit) {
    val configuration = LocalConfiguration.current
    val safe = configuration.safeAreaInsets
    val colors = KuiklyTheme.colors
    // 横幅只有关闭操作。仅卡片区域响应点击，安全区和页面其余区域不拦截触摸。
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(
                start = safe.left.dp + 12.dp,
                end = safe.right.dp + 12.dp,
                top = maxOf(safe.top, configuration.statusBarHeight).dp + 8.dp,
            )
            .background(colors.primaryContainer, RoundedCornerShape(12.dp))
            .appClickable(role = Role.Button, onClickLabel = message.closeText, onClick = onClose)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(
            message.text,
            modifier = Modifier.weight(1f),
            color = colors.onPrimaryContainer,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        AppText(
            message.closeText,
            modifier = Modifier.padding(start = 12.dp),
            color = colors.onPrimaryContainer,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
    }
}
