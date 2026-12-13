package ca.sentiercairn.domain.hikerprofilesandqualifications

import java.time.*
import ca.sentiercairn.domain.ccntrailcatalog.Difficulty
import ca.sentiercairn.domain.securepersistenceandaudit.*
enum class Membership { ACTIVE, EXPIRED, SUSPENDED }
enum class Skill { BEGINNER, INTERMEDIATE, ADVANCED, EXPERT }
data class EmergencyContact(val name: String, val phone: String)
data class Certification(val number: String, val issued: LocalDate, val expires: LocalDate, val level: Skill) { init { require(number.isNotBlank() && !expires.isBefore(issued)) }; fun validOn(date: LocalDate, difficulty: Difficulty) = date in issued..expires && level.ordinal >= difficulty.ordinal }
data class Hiker(val id: String, val email: String, val firstName: String, val lastName: String, val birth: LocalDate, val phone: String, val emergency: EmergencyContact, val guardian: String?, val passwordHash: String, val address: String = "", val skill: Skill = Skill.BEGINNER, val membership: Membership = Membership.ACTIVE, val certification: Certification? = null) { fun compatible(d: Difficulty) = d.ordinal <= skill.ordinal + 1 }
interface HikerRepository { fun find(id: String): Hiker?; fun byEmail(email: String): Hiker?; fun save(hiker: Hiker) }
fun interface HikerFactory { fun create(hiker: Hiker): Hiker }
interface InvitationRepository { fun valid(code: String): Boolean; fun consume(code: String) }
class HikerRegistrationException(val userMessage: String) : RuntimeException(userMessage)
class ProfileFacade(private val repository: HikerRepository, private val factory: HikerFactory, private val invitations: InvitationRepository, private val events: EventPublisher) {
 fun get(id: String) = requireNotNull(repository.find(id))
 fun register(hiker: Hiker, code: String, now: LocalDateTime): Hiker {
  if (!invitations.valid(code)) throw HikerRegistrationException("Le code d’invitation est invalide ou a déjà été utilisé.")
  if (repository.byEmail(hiker.email) != null) throw HikerRegistrationException("Cette adresse courriel est déjà associée à un compte.")
  val created = factory.create(hiker)
  repository.save(created)
  invitations.consume(code)
  events.publish(DomainEvent("HikerRegistered", created.id, created.id, now))
  events.publish(DomainEvent("InvitationConsumed", created.id, created.id, now))
  return created
 }
 fun update(hiker: Hiker, actor: String, now: LocalDateTime) { require(repository.byEmail(hiker.email)?.id.let { it == null || it == hiker.id }); repository.save(hiker); events.publish(DomainEvent("HikerUpdated", hiker.id, actor, now)) }
}
