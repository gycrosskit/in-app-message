package io.github.gycrosskit.inappmessage

import androidx.compose.runtime.*

/** 在当前可见窗口的主题内挂载一次。窗口重建时复用 controller。 */
@Composable
fun InAppMessageHost(
    controller: InAppMessageController,
    context: DisplayContext,
    onAction: (MessageAction) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onAction)
    DisposableEffect(controller) {
        controller.attach(scope) { callback(it) }
        onDispose { controller.detach() }
    }
    SideEffect { controller.update(context) }
    key(controller) {
        val current by controller.display.collectAsState()
        val entry = current
        if (entry != null && entry.message.allowed(context) && entry.deadline > controller.now()) {
            key(entry) {
                MessageContent(
                    message = entry.message,
                    onShown = { controller.shown(entry) },
                    onPrimary = { controller.act(entry, Action.Primary) },
                    onClose = { controller.act(entry, Action.Closed) },
                )
            }
        }
    }
}
