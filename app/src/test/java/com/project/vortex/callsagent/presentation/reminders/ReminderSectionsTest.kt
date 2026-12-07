package com.project.vortex.callsagent.presentation.reminders

import com.project.vortex.callsagent.common.BusinessConfig
import com.project.vortex.callsagent.common.enums.ReminderStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ReminderSectionsTest {
    private val zone = BusinessConfig.BUSINESS_TIMEZONE
    // 2026-12-07 10:00 Panama.
    private val now = Instant.parse("2026-12-07T15:00:00Z")

    private val list = listOf(
        reminder("late", "2026-12-07T14:00:00Z"),
        reminder("later-today", "2026-12-08T03:00:00Z"), // 22:00 Panama, same day
        reminder("tomorrow", "2026-12-08T15:00:00Z"),
        reminder("done", "2026-12-07T16:00:00Z", ReminderStatus.DONE),
    )

    @Test
    fun `groups pending by overdue, today and upcoming on the Panama clock`() {
        val sections = buildReminderSections(list, now, zone)
        assertEquals(listOf(ReminderSection.OVERDUE, ReminderSection.TODAY, ReminderSection.UPCOMING), sections.keys.toList())
        assertEquals(listOf("late"), sections[ReminderSection.OVERDUE]!!.map { it.mobileSyncId })
        assertEquals(listOf("later-today"), sections[ReminderSection.TODAY]!!.map { it.mobileSyncId })
        assertEquals(listOf("tomorrow"), sections[ReminderSection.UPCOMING]!!.map { it.mobileSyncId })
    }

    @Test
    fun `calendar dots only count pending, the day list shows every status`() {
        assertEquals(
            setOf(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 8)),
            daysWithPendingReminders(list, zone),
        )
        assertEquals(
            listOf("late", "done", "later-today"),
            remindersOn(list, LocalDate.of(2026, 12, 7), zone).map { it.mobileSyncId },
        )
    }
}
