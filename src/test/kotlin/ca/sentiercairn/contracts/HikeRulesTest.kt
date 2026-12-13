package ca.sentiercairn.contracts

import ca.sentiercairn.domain.hikemanagement.*
import ca.sentiercairn.domain.registrationandwaitlist.*
import java.time.LocalDateTime
import java.util.UUID
import kotlin.test.*

class HikeRulesTest {
    private val now = LocalDateTime.of(2026, 12, 2, 12, 0)
    private val factory = RegistrationFacade(RegistrationFactory { id, at, status -> Registration(UUID.randomUUID().toString(), id, at, status) })
    private fun hike() = Hike("h", "Test", "Test", "t", "o", now.plusDays(2), 60, now.plusDays(1), 1)
    @Test fun fifoPromotion() {
        val h = hike()
        val first = h.add("a", now, factory)
        val second = h.add("b", now, factory)
        val third = h.add("c", now, factory)
        assertEquals(RegistrationStatus.WAITLISTED, second.status)
        assertEquals(second.id, h.cancelRegistration(first.id, "a", now)?.id)
        assertEquals(RegistrationStatus.CONFIRMED, second.status)
        assertEquals(RegistrationStatus.WAITLISTED, third.status)
    }
    @Test fun deadlineAndOwnership() {
        val h = hike()
        val r = h.add("a", now, factory)
        assertFailsWith<IllegalArgumentException> { h.cancelRegistration(r.id, "b", now) }
        assertFailsWith<IllegalArgumentException> { h.add("a", now, factory) }
        assertTrue(h.close(h.deadline))
        assertFailsWith<IllegalArgumentException> { h.add("b", h.deadline, factory) }
        assertFailsWith<IllegalArgumentException> { h.cancelRegistration(r.id, "a", h.deadline) }
    }
}
