package io.github.gycrosskit.inappmessage

/** page 由宿主从已登记的页面映射。未知或被宿主拦截时，任何消息都不得领取。 */
data class DisplayContext(val page: String?, val blocked: Boolean = false)

sealed interface PageRule {
    data object All : PageRule
    class Include(pages: Set<String>) : PageRule {
        internal val pages = checkedPages(pages)
    }
    class Exclude(pages: Set<String>) : PageRule {
        internal val pages = checkedPages(pages)
    }
}

private fun checkedPages(pages: Set<String>) = pages.toSet().also {
    require(it.isNotEmpty() && it.none(String::isBlank))
}

sealed interface InAppMessage {
    val id: String
    val text: String
    val priority: Int
    val pages: PageRule
    val expiresAtMillis: Long?
}

data class Banner(
    override val id: String,
    override val text: String,
    val closeText: String = "关闭",
    override val priority: Int = 20,
    override val pages: PageRule = PageRule.All,
    override val expiresAtMillis: Long? = null,
) : InAppMessage

data class MessageDialog(
    override val id: String,
    override val text: String,
    val title: String,
    val negativeText: String,
    val positiveText: String? = null,
    override val priority: Int = 20,
    override val pages: PageRule = PageRule.All,
    override val expiresAtMillis: Long? = null,
) : InAppMessage

internal fun InAppMessage.allowed(context: DisplayContext): Boolean {
    if (context.blocked || context.page.isNullOrBlank()) return false
    return when (val rule = pages) {
        PageRule.All -> true
        is PageRule.Include -> context.page in rule.pages
        is PageRule.Exclude -> context.page !in rule.pages
    }
}

enum class Decision { Allow, Defer, Reject }
enum class Action { Visible, Primary, Closed, Expired }
data class MessageAction(val id: String, val action: Action)
