package ca.sentiercairn.domain.registrationandwaitlist

import java.time.*
enum class RegistrationStatus { CONFIRMED, WAITLISTED, CANCELLED }
data class Registration(val id: String, val hikerId: String, val createdAt: LocalDateTime, var status: RegistrationStatus)
fun interface RegistrationFactory { fun create(hikerId: String, at: LocalDateTime, status: RegistrationStatus): Registration }
class RegistrationFacade(private val factory: RegistrationFactory) { fun create(hikerId: String, at: LocalDateTime, status: RegistrationStatus) = factory.create(hikerId, at, status) }
