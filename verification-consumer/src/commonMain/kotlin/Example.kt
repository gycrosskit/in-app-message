package sample

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.dgtang.live.kuikly.core.ui.KuiklyAppColors
import com.dgtang.live.kuikly.core.ui.ProvideKuiklyTheme
import com.tencent.kuikly.compose.foundation.layout.Box
import com.tencent.kuikly.compose.foundation.layout.fillMaxSize
import com.tencent.kuikly.compose.ui.Modifier
import io.github.gycrosskit.inappmessage.*

@Composable
fun LocalNotice(colors: KuiklyAppColors, context: DisplayContext, onAction: (MessageAction) -> Unit) {
    val notices = remember { InAppMessageController() }
    ProvideKuiklyTheme(colors) {
        Box(Modifier.fillMaxSize()) {
            InAppMessageHost(notices, context, onAction)
        }
    }
    LaunchedEffect(notices) {
        notices.submit(Banner("maintenance", "今晚 22 点进行系统维护"))
        notices.submit(MessageDialog("update", "使用前请阅读更新说明", "公告", "稍后", "查看"))
    }
}
