package ca.sentiercairn.application.usecases.implementation
import ca.sentiercairn.application.dtos.queries.*
import ca.sentiercairn.application.dtos.results.*
import ca.sentiercairn.application.usecases.*
import ca.sentiercairn.application.services.*
import ca.sentiercairn.domain.authenticationandaccesscontrol.*
import ca.sentiercairn.domain.ccntrailcatalog.*
import ca.sentiercairn.domain.hikemanagement.*
import ca.sentiercairn.domain.hikerprofilesandqualifications.*
import ca.sentiercairn.domain.registrationandwaitlist.*
import ca.sentiercairn.domain.notificationsandreminders.*
import ca.sentiercairn.domain.securepersistenceandaudit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
class UseCases(private val hikes: HikeFacade, private val profiles: ProfileFacade, private val trails: TrailFacade, private val access: AccessFacade, private val email: EmailService, private val weather: WeatherService, private val passwords: PasswordHasher, private val events: EventPublisher, private val clock: Clock, private val notifications: NotificationFacade = NotificationFacade()) : BrowseHikes, RegisterHiker, RegisterForHike, CancelRegistration, UpdateHiker, CloseDueHikes, SendHikeReminders, CreateHike, CancelHike {
 private fun now()=LocalDateTime.now(clock)
 private val reminderDateTime=DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH 'h' mm",Locale.FRENCH)
 private fun notify(n: Notification): Boolean = try { email.send(n); true } catch(e: Exception) { events.publish(DomainEvent("NotificationFailed",n.recipient,"SYSTEM",now())); false }
 override fun browse(query: BrowseHikesQuery): List<HikeSummary> = hikes.all().filter { it.accepting(now()) }.mapNotNull { h -> val t=trails.get(h.trailId); if(query.trailName?.let { !t.name.contains(it,true) } == true || query.hikeDate?.let { it != h.startsAt.toLocalDate() } == true || query.difficulty?.let { !it.equals(t.difficulty.name,true) } == true) null else { val o=profiles.get(h.organizerId); HikeSummary(h.id,h.title,t.name,h.startsAt,t.difficulty.name,o.firstName+" "+o.lastName,h.remaining(),query.requestingHikerId?.let { profiles.get(it).compatible(t.difficulty) }) } }.sortedBy { it.startsAt }
 override fun register(command: RegisterHikerCommand): HikerRegistrationResult {
  val c = command
  val time = now()
  val today = time.toLocalDate()
  if (!c.liabilityWaiverAccepted) throw HikerRegistrationException("Acceptez la décharge de responsabilité pour créer le compte.")
  if (!c.email.contains("@")) throw HikerRegistrationException("Entrez une adresse courriel valide.")
  if (c.password.isBlank()) throw HikerRegistrationException("Le mot de passe est obligatoire.")
  if (c.firstName.isBlank()) throw HikerRegistrationException("Le prénom est obligatoire.")
  if (c.lastName.isBlank()) throw HikerRegistrationException("Le nom est obligatoire.")
  if (c.phoneNumber.isBlank()) throw HikerRegistrationException("Le numéro de téléphone est obligatoire.")
  if (c.emergencyContactName.isBlank()) throw HikerRegistrationException("Le nom du contact d’urgence est obligatoire.")
  if (c.emergencyContactPhone.isBlank()) throw HikerRegistrationException("Le téléphone du contact d’urgence est obligatoire.")
  if (c.dateOfBirth.isAfter(today)) throw HikerRegistrationException("La date de naissance ne peut pas être dans le futur.")
  if (c.dateOfBirth.plusYears(18).isAfter(today) && (!c.guardianConsentAccepted || c.guardianName.isNullOrBlank())) {
   throw HikerRegistrationException("Pour une personne de moins de 18 ans, le consentement et le nom du tuteur sont obligatoires.")
  }
  val skill = Skill.entries.firstOrNull { it.name.equals(c.skill, ignoreCase = true) }
   ?: throw HikerRegistrationException("Le niveau doit être BEGINNER, INTERMEDIATE, ADVANCED ou EXPERT.")
  val h = Hiker(
   UUID.randomUUID().toString(), c.email.trim().lowercase(), c.firstName, c.lastName,
   c.dateOfBirth, c.phoneNumber, EmergencyContact(c.emergencyContactName, c.emergencyContactPhone),
   c.guardianName, passwords.hash(c.password), c.address, skill
  )
  return HikerRegistrationResult(profiles.register(h, c.invitationCode, time).id)
 }
 override fun register(command: RegisterForHikeCommand): HikeRegistrationResult { val actor=access.current(); val h=profiles.get(actor.id); val hike=hikes.get(command.hikeId); require(h.membership==Membership.ACTIVE && h.compatible(trails.get(hike.trailId).difficulty)); val r=hikes.register(hike.id,h.id,now()); val confirmed=r.status==RegistrationStatus.CONFIRMED; val position=if(confirmed) null else hikes.get(hike.id).registrations.filter { it.status==RegistrationStatus.WAITLISTED }.indexOfFirst { it.id==r.id }+1; notify(Notification(h.email,"Inscription",if(confirmed) "Inscription confirmée" else "Position : $position")); return HikeRegistrationResult(r.id,if(confirmed) HikeRegistrationStatus.CONFIRMED else HikeRegistrationStatus.WAITLISTED,position) }
 override fun cancel(command: CancelRegistrationCommand) {
  val actorId=access.current().id
  val hike=hikes.all().first { candidate -> candidate.registrations.any { it.id==command.registrationId } }
  val registration=hike.registrations.first { it.id==command.registrationId }
  val hiker=profiles.get(registration.hikerId)
  val promoted=hikes.cancelRegistration(command.registrationId,actorId,now())
  notify(Notification(hiker.email,"Inscription annulée","Votre inscription à « ${hike.title} » le ${hike.startsAt} a été annulée."))
  promoted?.let { notify(Notification(profiles.get(it.hikerId).email,"Inscription confirmée","Une place est disponible.")) }
 }
 override fun update(command: UpdateHikerCommand) { val c=command; val a=access.current(); val h=profiles.get(c.hikerId); require(a.administrator || a.id==h.id); val certChange=listOf(c.certificationNumber,c.certificationIssuedOn,c.certificationExpiresOn,c.organizerLevel).any { it!=null }; require(a.administrator || (c.membershipStatus==null && !certChange)); val cert=if(certChange) Certification(requireNotNull(c.certificationNumber),requireNotNull(c.certificationIssuedOn),requireNotNull(c.certificationExpiresOn),Skill.valueOf(requireNotNull(c.organizerLevel).uppercase())) else h.certification; val updated=h.copy(firstName=c.firstName?:h.firstName,lastName=c.lastName?:h.lastName,email=c.email?.trim()?.lowercase()?:h.email,phone=c.phoneNumber?:h.phone,emergency=EmergencyContact(c.emergencyContactName?:h.emergency.name,c.emergencyContactPhone?:h.emergency.phone),membership=c.membershipStatus?.let { Membership.valueOf(it.uppercase()) }?:h.membership,certification=cert,address=c.address?:h.address,skill=c.skill?.let { Skill.valueOf(it.uppercase()) }?:h.skill); require(updated.email.contains("@") && updated.firstName.isNotBlank() && updated.lastName.isNotBlank()); profiles.update(updated,a.id,now()) }
 override fun close(command: CloseDueHikesCommand)=CloseDueHikesResult(hikes.close(command.evaluatedAt))
 override fun send(command: SendHikeRemindersCommand): ReminderDispatchResult {
  var attempted=0
  var sent=0
  hikes.all()
   .filter { it.status!=HikeStatus.CANCELLED && it.startsAt.toLocalDate()==command.reminderDate.plusDays(1) }
   .forEach { hike ->
    val trail=trails.get(hike.trailId)
    val forecast=runCatching {
     if(weather.precipitation(trail,hike.startsAt.toLocalDate())) PrecipitationForecast.EXPECTED
     else PrecipitationForecast.NONE
    }.getOrDefault(PrecipitationForecast.UNAVAILABLE)
    val organizer=profiles.get(hike.organizerId)
    hike.registrations.filter { it.status==RegistrationStatus.CONFIRMED }.forEach { registration ->
     attempted++
     val hiker=profiles.get(registration.hikerId)
     val details=buildString {
      appendLine("Bonjour ${hiker.firstName},")
      appendLine()
      appendLine("Voici les informations de votre randonnée prévue demain :")
      appendLine()
      appendLine("Randonnée : ${hike.title}")
      if(hike.description.isNotBlank()) appendLine("Description : ${hike.description}")
      appendLine("Sentier : ${trail.name}")
      appendLine("Départ : ${hike.startsAt.format(reminderDateTime)}")
      appendLine("Durée : ${hike.durationMinutes} minutes")
      appendLine("Lieu de rencontre : ${trail.meetingPoint}")
      append("Organisateur : ${organizer.firstName} ${organizer.lastName}")
     }
     if(notify(notifications.reminder(hiker.email,details,forecast))) sent++
    }
   }
  return ReminderDispatchResult(attempted,sent,attempted-sent)
 }
 override fun create(command: CreateHikeCommand): CreateHikeResult { val c=command; val a=access.current(); val o=profiles.get(a.id); val t=trails.get(c.trailId); val time=now(); require(t.hikingAllowed && t.openOn(c.startsAt.toLocalDate()) && o.certification?.validOn(c.startsAt.toLocalDate(),t.difficulty)==true && c.startsAt>time && c.registrationDeadline>time); val h=Hike(UUID.randomUUID().toString(),c.title,c.description,c.trailId,o.id,c.startsAt,c.durationMinutes,c.registrationDeadline,c.capacity); return CreateHikeResult(hikes.create(h,a.id,time).id) }
 override fun cancel(command: CancelHikeCommand) { val a=access.current(); val h=hikes.get(command.hikeId); require(a.administrator || a.id==h.organizerId); hikes.cancel(h.id,a.id,now(),command.reason).forEach { notify(Notification(profiles.get(it.hikerId).email,"Randonnée annulée",command.reason)) } }
}
