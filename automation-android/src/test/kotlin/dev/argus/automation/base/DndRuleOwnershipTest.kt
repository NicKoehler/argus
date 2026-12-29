package dev.argus.automation.base

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.service.notification.Condition
import androidx.test.core.app.ApplicationProvider
import dev.argus.device.AndroidPublicStateSource
import dev.argus.engine.model.DndMode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DndRuleOwnershipTest {
    private val base: Context = ApplicationProvider.getApplicationContext()

    private fun notificationManager(): NotificationManager {
        val manager = base.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        return manager
    }

    @Test
    fun `surface actions manage only the Argus rule and public state ignores the global filter`() {
        val manager = notificationManager()
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        val surface = AndroidBaseActionSurface(base, isProcessForeground = { true })
        val source = AndroidPublicStateSource(base)

        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, source.interruptionFilter())

        surface.setInterruptionFilter(DndMode.PRIORITY)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, source.interruptionFilter())
        assertEquals(1, manager.automaticZenRules.size)

        surface.setInterruptionFilter(DndMode.OFF)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, source.interruptionFilter())
        assertEquals(1, manager.automaticZenRules.size)
        assertEquals(
            Condition.STATE_FALSE,
            manager.getAutomaticZenRuleState(manager.automaticZenRules.keys.single()),
        )
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, manager.currentInterruptionFilter)
    }

    @Test
    fun `action surface verifies global device DND while public state reads the Argus rule`() {
        val manager = notificationManager()
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        val surface = AndroidBaseActionSurface(base, isProcessForeground = { true })
        val source = AndroidPublicStateSource(base)

        assertEquals(DndMode.PRIORITY, surface.currentDndMode())
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, source.interruptionFilter())
    }

    @Test
    fun `non-OFF deactivates duplicates and OFF deactivates all Argus rules without removing them`() {
        val manager = notificationManager()
        val surface = AndroidBaseActionSurface(base, isProcessForeground = { true })
        surface.setInterruptionFilter(DndMode.PRIORITY)
        val legacy = AutomaticZenRule.Builder("Legacy", Uri.parse("condition://legacy/dnd"))
            .setConfigurationActivity(ComponentName(base.packageName, "dev.argus.MainActivity"))
            .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            .setEnabled(true)
            .build()
        val legacyId = manager.addAutomaticZenRule(legacy)
        manager.setAutomaticZenRuleState(
            legacyId,
            Condition(legacy.conditionId, legacy.name, Condition.STATE_TRUE),
        )
        assertEquals(2, manager.automaticZenRules.size)

        surface.setInterruptionFilter(DndMode.TOTAL)

        assertEquals(2, manager.automaticZenRules.size)
        val canonicalId = manager.automaticZenRules.entries.first { it.value.name == "Argus" }.key
        assertEquals(Condition.STATE_TRUE, manager.getAutomaticZenRuleState(canonicalId))
        assertEquals(Condition.STATE_FALSE, manager.getAutomaticZenRuleState(legacyId))

        surface.setInterruptionFilter(DndMode.OFF)

        assertEquals(2, manager.automaticZenRules.size)
        for (id in manager.automaticZenRules.keys) {
            assertEquals(Condition.STATE_FALSE, manager.getAutomaticZenRuleState(id))
        }
    }

    @Test
    fun `a deactivated or disabled Argus rule reads as OFF`() {
        val manager = notificationManager()
        val surface = AndroidBaseActionSurface(base, isProcessForeground = { true })
        val source = AndroidPublicStateSource(base)
        surface.setInterruptionFilter(DndMode.PRIORITY)
        val id = manager.automaticZenRules.keys.single()
        val rule = manager.automaticZenRules.getValue(id)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, source.interruptionFilter())

        manager.setAutomaticZenRuleState(
            id,
            Condition(rule.conditionId, rule.name, Condition.STATE_FALSE),
        )
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, source.interruptionFilter())

        manager.setAutomaticZenRuleState(
            id,
            Condition(rule.conditionId, rule.name, Condition.STATE_TRUE),
        )
        val disabled = AutomaticZenRule.Builder(rule).setEnabled(false).build()
        assertTrue(manager.updateAutomaticZenRule(id, disabled))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, source.interruptionFilter())
    }

    @Test
    fun `public state source reads the Argus rule rather than the global filter`() {
        val manager = notificationManager()
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        val source = AndroidPublicStateSource(base)
        val surface = AndroidBaseActionSurface(base, isProcessForeground = { true })

        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, source.interruptionFilter())

        surface.setInterruptionFilter(DndMode.TOTAL)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_NONE, source.interruptionFilter())

        surface.setInterruptionFilter(DndMode.OFF)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, source.interruptionFilter())
    }
}
