package ca.sentiercairn.domain.securepersistenceandaudit

import java.time.*
data class DomainEvent(val type: String, val entityId: String, val actor: String, val at: LocalDateTime)
fun interface EventPublisher { fun publish(event: DomainEvent) }
