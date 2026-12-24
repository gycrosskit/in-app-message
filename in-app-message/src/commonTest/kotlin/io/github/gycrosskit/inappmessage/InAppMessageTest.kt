package io.github.gycrosskit.inappmessage

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withContext
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class InAppMessageTest {
    private val home = DisplayContext("home")
    private val blocked = home.copy(blocked = true)
    private val actions = mutableListOf<MessageAction>()
    private val banner = Banner("news", "Maintenance")
    private val dialog = MessageDialog("live", "Now", "Notice", "Close", "Join", priority = 80)

    private fun TestScope.mount(c: InAppMessageController, page: DisplayContext = home) {
        c.now = { testScheduler.currentTime }
        c.attach(backgroundScope) { actions.add(it) }
        c.update(page)
    }

    private fun TestScope.visible(c: InAppMessageController, id: String): InAppMessageController.Entry {
        runCurrent()
        val entry = assertNotNull(c.display.value)
        assertEquals(id, entry.message.id)
        c.shown(entry)
        return entry
    }

    @Test fun eligiblePriorityStableOrderAndNoPreemption() = runTest {
        val c = InAppMessageController()
        mount(c)
        c.submit(banner)
        c.submit(banner.copy(id = "second"))
        c.submit(banner.copy(text = "updated"))
        c.submit(dialog)
        val shown = visible(c, "live")
        c.submit(dialog.copy(id = "urgent", priority = 90))
        advanceTimeBy(60_000)
        assertSame(shown, c.display.value)
        c.act(shown, Action.Primary)
        c.act(shown, Action.Closed)
        c.remove("urgent")
        assertEquals("updated", visible(c, "news").message.text)
        c.remove("news")
        visible(c, "second")
        assertEquals(1, actions.count { it.id == "live" && it.action != Action.Visible })
    }

    @Test fun restrictionsOverrideRulesBeforeClaimAndCloseAfterVisibility() = runTest {
        val checked = mutableListOf<String>()
        val c = InAppMessageController { checked.add(it.id); Decision.Allow }
        mount(c, DisplayContext(null))
        c.submit(dialog.copy(pages = PageRule.Include(setOf("home"))))
        c.submit(banner.copy(pages = PageRule.Exclude(setOf("mine"))))
        runCurrent()
        c.update(blocked)
        runCurrent()
        c.update(DisplayContext("mine"))
        runCurrent()
        assertTrue(checked.isEmpty())
        c.update(home)
        visible(c, "live")
        c.update(blocked)
        c.submit(dialog)
        c.update(home)
        visible(c, "news")
        assertEquals(listOf("live", "news"), checked)
        assertEquals(Action.Closed, actions[1].action)
    }

    @Test fun blockedAfterClaimConsumesWithoutShowing() = runTest {
        val gate = CompletableDeferred<Decision>()
        var checks = 0
        val c = InAppMessageController { checks++; gate.await() }
        mount(c)
        c.submit(dialog)
        runCurrent()
        c.update(blocked)
        gate.complete(Decision.Allow)
        runCurrent()
        assertNull(c.display.value)
        c.update(home)
        c.submit(dialog)
        runCurrent()
        assertNull(c.display.value)
        assertTrue(actions.isEmpty())
        assertEquals(1, checks)
    }

    @Test fun deferAndErrorsDoNotSpinOrStarveOthers() = runTest {
        val calls = mutableListOf<String>()
        val c = InAppMessageController {
            calls.add(it.id)
            when (it.id) {
                "live" -> Decision.Defer
                "reject" -> Decision.Reject
                "err" -> error("offline")
                else -> Decision.Allow
            }
        }
        mount(c)
        listOf("live", "reject", "err").forEach { c.submit(dialog.copy(id = it)) }
        c.submit(banner)
        visible(c, "news")
        c.remove("news")
        runCurrent()
        assertEquals(4, calls.size)
        c.submit(dialog)
        runCurrent()
        assertEquals(5, calls.size)
        c.update(DisplayContext("list"))
        runCurrent()
        assertEquals(listOf("live", "err"), calls.drop(5))
    }

    @Test fun removeAndClearCancelEvenNonCooperativeClaims() = runTest {
        for (clear in listOf(false, true)) {
            val gate = CompletableDeferred<Decision>()
            val c = InAppMessageController {
                if (it is MessageDialog) withContext(NonCancellable) { gate.await() } else Decision.Allow
            }
            mount(c)
            c.submit(dialog)
            runCurrent()
            if (clear) c.clear() else c.remove("live")
            c.submit(banner.copy(id = "live"))
            val current = visible(c, "live")
            gate.complete(Decision.Allow)
            runCurrent()
            assertSame(current, c.display.value)
            c.clear()
            advanceTimeBy(6_000)
            assertNull(c.display.value)
        }
    }

    @Test fun bannerTimesFromContentMountAndSurvivesRecreation() = runTest {
        val c = InAppMessageController()
        mount(c)
        c.submit(banner)
        runCurrent()
        advanceTimeBy(6_000)
        val stale = visible(c, "news")
        advanceTimeBy(3_000)
        c.detach()
        mount(c)
        c.submit(banner)
        visible(c, "news")
        c.act(stale, Action.Closed)
        assertNotNull(c.display.value)
        advanceTimeBy(2_000)
        runCurrent()
        assertNull(c.display.value)
        c.submit(banner)
        runCurrent()
        assertNull(c.display.value)
        assertEquals(listOf(Action.Visible, Action.Closed), actions.map { it.action })
    }

    @Test fun expiresWhileBlockedAndDuringCheck() = runTest {
        val gate = CompletableDeferred<Decision>()
        val c = InAppMessageController { gate.await() }
        mount(c, blocked)
        c.submit(dialog.copy(expiresAtMillis = 100))
        c.submit(banner.copy(expiresAtMillis = 200))
        advanceTimeBy(101)
        c.update(home)
        advanceTimeBy(100)
        gate.complete(Decision.Allow)
        runCurrent()
        assertNull(c.display.value)
        assertEquals(listOf("live", "news"), actions.filter { it.action == Action.Expired }.map { it.id })
    }

    @Test fun expiredDialogCannotNavigateBeforeTimerRuns() = runTest {
        val c = InAppMessageController()
        mount(c)
        c.submit(dialog.copy(expiresAtMillis = 100))
        val entry = visible(c, "live")
        advanceTimeBy(100)
        c.act(entry, Action.Primary)
        assertEquals(Action.Expired, actions.last().action)
    }

    @Test fun reentrantDismissCanClearAndSubmitNextAccount() = runTest {
        val c = InAppMessageController()
        c.attach(backgroundScope) {
            if (it.action == Action.Closed) {
                c.clear()
                c.submit(dialog.copy(text = "new"))
            }
        }
        c.update(home)
        c.submit(dialog)
        val old = visible(c, "live")
        c.act(old, Action.Closed)
        assertEquals("new", visible(c, "live").message.text)
        c.act(old, Action.Primary)
        assertNotNull(c.display.value)
    }

    @Test fun invalidPagesAndDuplicateHostsAreRejected() = runTest {
        assertFailsWith<IllegalArgumentException> { PageRule.Include(emptySet()) }
        assertFailsWith<IllegalArgumentException> { PageRule.Exclude(setOf("")) }
        val c = InAppMessageController()
        mount(c)
        assertFailsWith<IllegalStateException> { mount(c) }
    }

    @Test fun changedRestrictionsDuringClaimAreRechecked() = runTest {
        val gate = CompletableDeferred<Decision>()
        val c = InAppMessageController { gate.await() }
        mount(c)
        c.submit(dialog)
        runCurrent()
        c.submit(dialog.copy(pages = PageRule.Exclude(setOf("home"))))
        gate.complete(Decision.Allow)
        runCurrent()
        c.update(DisplayContext("list"))
        runCurrent()
        assertNull(c.display.value)
    }
}
