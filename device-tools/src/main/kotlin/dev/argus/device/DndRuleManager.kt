package dev.argus.device

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.service.notification.Condition

/**
 * Su Android 15+ Argus gestisce solo le [AutomaticZenRule] di sua proprietà: legge lo stato della
 * rule, non il filtro globale creato da Android o dall'utente. Prima di API 35 resta il
 * comportamento storico di [NotificationManager.setInterruptionFilter].
 */
class DndRuleManager(context: Context) {
    private val appContext = context.applicationContext
    private val notificationManager: NotificationManager
        get() = appContext.getSystemService(NotificationManager::class.java)

    fun currentInterruptionFilter(): Int? = synchronized(LOCK) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return@synchronized notificationManager.currentInterruptionFilter
        }
        val active = mutableListOf<Int>()
        for ((id, rule) in ownedRules()) {
            if (!rule.isEnabled) continue
            when (notificationManager.getAutomaticZenRuleState(id)) {
                Condition.STATE_TRUE -> active += rule.interruptionFilter
                Condition.STATE_FALSE -> Unit
                else -> return@synchronized null
            }
        }
        when {
            active.isEmpty() -> NotificationManager.INTERRUPTION_FILTER_ALL
            active.all { it == active.first() } -> active.first()
            else -> null
        }
    }

    fun setInterruptionFilter(filter: Int) = synchronized(LOCK) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            notificationManager.setInterruptionFilter(filter)
            return@synchronized
        }

        val rules = ownedRules()
        if (filter == NotificationManager.INTERRUPTION_FILTER_ALL) {
            // OFF deattiva le rule Argus senza rimuoverle: restano gestite e visibili in Android.
            for ((id, rule) in rules) {
                setRuleState(id, rule, enabled = false)
            }
            return@synchronized
        }

        val canonical = rules.entries.firstOrNull {
            it.value.name == RULE_NAME && it.value.conditionId == CONDITION_ID
        } ?: rules.entries.firstOrNull()
        val rule = if (canonical == null) {
            AutomaticZenRule.Builder(RULE_NAME, CONDITION_ID)
                .setConfigurationActivity(ComponentName(appContext.packageName, MAIN_ACTIVITY))
                .setInterruptionFilter(filter)
                .setEnabled(true)
                .build()
        } else {
            AutomaticZenRule.Builder(canonical.value)
                .setInterruptionFilter(filter)
                .setEnabled(true)
                .build()
        }
        val id = if (canonical == null) {
            notificationManager.addAutomaticZenRule(rule).also {
                if (it.isNullOrBlank()) error("addAutomaticZenRule returned no id")
            }
        } else {
            if (!notificationManager.updateAutomaticZenRule(canonical.key, rule)) {
                error("updateAutomaticZenRule refused")
            }
            canonical.key
        }
        setRuleState(id, rule, enabled = true)
        // Deattiva i duplicati senza rimuoverli: restano gestiti da Argus ma inattivi.
        for ((otherId, otherRule) in ownedRules()) {
            if (otherId != id) {
                setRuleState(otherId, otherRule, enabled = false)
            }
        }
    }

    private fun ownedRules(): Map<String, AutomaticZenRule> =
        notificationManager.automaticZenRules

    private fun setRuleState(id: String, rule: AutomaticZenRule, enabled: Boolean) {
        val condition = Condition(
            rule.conditionId,
            rule.name,
            if (enabled) Condition.STATE_TRUE else Condition.STATE_FALSE,
        )
        notificationManager.setAutomaticZenRuleState(id, condition)
    }

    private companion object {
        const val RULE_NAME = "Argus"
        const val MAIN_ACTIVITY = "dev.argus.MainActivity"
        val CONDITION_ID: Uri = Uri.parse("condition://argus/dnd")
        val LOCK = Any()
    }
}
