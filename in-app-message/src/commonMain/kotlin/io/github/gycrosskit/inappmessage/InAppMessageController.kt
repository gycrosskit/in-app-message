package io.github.gycrosskit.inappmessage

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** 每个会话一个实例。所有入口由主线程串行调用。远程消息由宿主在 beforeShow 中领取。 */
@OptIn(ExperimentalTime::class)
class InAppMessageController(
    private val beforeShow: suspend (InAppMessage) -> Decision = { Decision.Allow },
) {
    internal class Entry(var message: InAppMessage) {
        var deferred = false
        var visible = false
        var autoClose: Long? = null
        val deadline get() = minOf(message.expiresAtMillis ?: Long.MAX_VALUE, autoClose ?: Long.MAX_VALUE)
    }

    internal var now: () -> Long = { Clock.System.now().toEpochMilliseconds() }
    internal val display = MutableStateFlow<Entry?>(null)
    private val queue = linkedMapOf<String, Entry>()
    private val finished = mutableSetOf<String>()
    private var window: CoroutineScope? = null
    private var context = DisplayContext(null)
    private var attached = false
    private var notify: ((MessageAction) -> Unit)? = null
    private var timer: Job? = null
    private var checking: Entry? = null
    private var checkJob: Job? = null

    fun submit(message: InAppMessage) {
        require(message.id.isNotBlank() && message.text.isNotBlank())
        when (message) {
            is Banner -> require(message.closeText.isNotBlank())
            is MessageDialog -> require(message.negativeText.isNotBlank() && message.positiveText?.isBlank() != true)
        }
        val old = queue[message.id]
        if (old == null && message.id in finished || old?.visible == true) return
        if (old != null && old === checking) {
            // 同一 ID 的领取不重发，但返回后必须按最新限制复核。
            old.message = message
        } else {
            val replacement = Entry(message)
            queue[message.id] = replacement
            if (old != null && display.value === old) {
                display.value = replacement
                if (!message.allowed(context)) discard(replacement)
            }
        }
        schedule()
    }

    fun remove(messageId: String) {
        val entry = queue[messageId] ?: return
        discard(entry)
        schedule()
    }

    fun clear() {
        queue.clear()
        finished.clear()
        display.value = null
        cancelWork()
    }

    internal fun attach(scope: CoroutineScope, onAction: (MessageAction) -> Unit) {
        check(window == null) { "Mount one InAppMessageHost per controller" }
        window = scope
        notify = onAction
    }

    internal fun detach() {
        // 窗口重建保留展示进度，更换身份使旧窗口的迟到点击失效。
        display.value?.let { old ->
            val next = Entry(old.message)
            next.visible = old.visible
            next.autoClose = old.autoClose
            queue[old.message.id] = next
            display.value = next
        }
        window = null
        notify = null
        attached = false
        context = DisplayContext(null)
        cancelWork()
    }

    private fun cancelWork() {
        timer?.cancel()
        timer = null
        checking = null
        checkJob?.cancel()
        checkJob = null
    }

    internal fun update(next: DisplayContext) {
        if (attached && next == context) return
        attached = true
        context = next
        queue.values.forEach { it.deferred = false }
        val entry = display.value
        if (entry != null && !entry.message.allowed(next)) {
            if (entry.visible) return finish(entry, Action.Closed)
            discard(entry)
        }
        schedule()
    }

    private fun discard(entry: Entry) {
        queue.remove(entry.message.id)
        if (display.value === entry) display.value = null
        if (checking === entry) {
            checking = null
            checkJob?.cancel()
            checkJob = null
        }
    }

    private fun schedule() {
        val scope = window ?: return
        timer?.cancel()
        val earliest = queue.values.minOfOrNull { it.deadline } ?: return
        if (earliest < Long.MAX_VALUE) {
            timer = scope.launch {
                yield()
                if (earliest > now()) delay(earliest - now())
                timer = null
                expire()
            }
            if (earliest <= now()) return
        }
        if (display.value != null || checkJob != null) return
        // 合并同一轮提交，避免大量同步拒绝递归调用调度。
        checkJob = scope.launch {
            yield()
            val entry = queue.values.asSequence()
                .filter { !it.deferred && it.deadline > now() && it.message.allowed(context) }
                .maxByOrNull { it.message.priority }
            if (entry == null) {
                checkJob = null
                return@launch
            }
            checking = entry
            val decision = try {
                beforeShow(entry.message)
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                Decision.Defer
            }
            currentCoroutineContext().ensureActive()
            if (checking !== entry) return@launch
            checking = null
            checkJob = null
            when (decision) {
                Decision.Allow -> {
                    // 领取已消耗机会。若此时页面不安全，不能在离开后再弹。
                    finished.add(entry.message.id)
                    if (entry.deadline <= now()) return@launch finish(entry, Action.Expired)
                    if (entry.message.allowed(context)) display.value = entry else discard(entry)
                }
                Decision.Reject -> discard(entry)
                Decision.Defer -> entry.deferred = true
            }
            schedule()
        }
    }

    private fun expire() {
        val due = queue.values.firstOrNull { it.deadline <= now() }
        if (due == null) schedule()
        else finish(due, if (due.autoClose == due.deadline) Action.Closed else Action.Expired)
    }

    internal fun shown(entry: Entry) {
        if (window == null || display.value !== entry || entry.visible || !entry.message.allowed(context)) return
        if (entry.deadline <= now()) return expire()
        entry.visible = true
        if (entry.message is Banner) entry.autoClose = now() + 5_000
        schedule()
        notify?.invoke(MessageAction(entry.message.id, Action.Visible))
    }

    internal fun act(entry: Entry, action: Action) {
        if (display.value !== entry || !entry.visible || window == null) return
        if (entry.deadline <= now()) return expire()
        finish(entry, action)
    }

    private fun finish(entry: Entry, action: Action) {
        discard(entry)
        finished.add(entry.message.id)
        try {
            notify?.invoke(MessageAction(entry.message.id, action))
        } finally {
            schedule()
        }
    }
}
