package ca.sentiercairn.domain.hikemanagement

import java.time.*
import ca.sentiercairn.domain.registrationandwaitlist.*
import ca.sentiercairn.domain.securepersistenceandaudit.*
enum class HikeStatus { OPEN, FULL, CLOSED, CANCELLED }
class Hike(val id: String, val title: String, val description: String, val trailId: String, val organizerId: String, val startsAt: LocalDateTime, val durationMinutes: Int, val deadline: LocalDateTime, val capacity: Int) {
 init { require(title.isNotBlank() && durationMinutes > 0 && capacity > 0 && deadline <= startsAt && deadline >= startsAt.minusWeeks(2)) }
 var status = HikeStatus.OPEN; private set
 private val entries = mutableListOf<Registration>()
 val registrations: List<Registration> get() = entries.toList()
 companion object {
  fun restore(id:String,title:String,description:String,trailId:String,organizerId:String,startsAt:LocalDateTime,durationMinutes:Int,deadline:LocalDateTime,capacity:Int,status:HikeStatus,registrations:List<Registration>):Hike = Hike(id,title,description,trailId,organizerId,startsAt,durationMinutes,deadline,capacity).also { it.status=status; it.entries.addAll(registrations) }
 }
 fun remaining() = capacity - entries.count { it.status == RegistrationStatus.CONFIRMED }
 fun accepting(now: LocalDateTime) = status in listOf(HikeStatus.OPEN,HikeStatus.FULL) && now < deadline
 fun finished(now: LocalDateTime) = status != HikeStatus.CANCELLED && now >= startsAt.plusMinutes(durationMinutes.toLong())
 fun add(hikerId: String, now: LocalDateTime, factory: RegistrationFacade): Registration { require(accepting(now)); require(entries.none { it.hikerId == hikerId && it.status != RegistrationStatus.CANCELLED }); val r = factory.create(hikerId, now, if (remaining()>0) RegistrationStatus.CONFIRMED else RegistrationStatus.WAITLISTED); entries.add(r); refresh(); return r }
 fun cancelRegistration(id: String, actor: String, now: LocalDateTime): Registration? { require(accepting(now)); val r = entries.first { it.id == id }; require(r.hikerId == actor && r.status != RegistrationStatus.CANCELLED); val confirmed = r.status == RegistrationStatus.CONFIRMED; r.status = RegistrationStatus.CANCELLED; val promoted = if (confirmed) entries.firstOrNull { it.status == RegistrationStatus.WAITLISTED } else null; promoted?.status = RegistrationStatus.CONFIRMED; refresh(); return promoted }
 private fun refresh() { status = if (remaining()==0) HikeStatus.FULL else HikeStatus.OPEN }
 fun close(now: LocalDateTime): Boolean { if (now < deadline || status !in listOf(HikeStatus.OPEN,HikeStatus.FULL)) return false; status = HikeStatus.CLOSED; return true }
 fun cancel(now: LocalDateTime, reason: String): List<Registration> { require(now < startsAt && status != HikeStatus.CANCELLED && reason.isNotBlank()); status = HikeStatus.CANCELLED; return entries.filter { it.status != RegistrationStatus.CANCELLED }.onEach { it.status = RegistrationStatus.CANCELLED } }
}
interface HikeRepository { fun find(id: String): Hike?; fun all(): List<Hike>; fun save(hike: Hike) }
fun interface HikeFactory { fun create(hike: Hike): Hike }
class HikeFacade(private val repo: HikeRepository, private val factory: HikeFactory, private val registrations: RegistrationFacade, private val events: EventPublisher) {
 fun all() = repo.all(); fun get(id: String) = requireNotNull(repo.find(id))
 private fun emit(type: String, id: String, actor: String, now: LocalDateTime) = events.publish(DomainEvent(type,id,actor,now))
 fun create(hike: Hike, actor: String, now: LocalDateTime): Hike { val h = factory.create(hike); repo.save(h); emit("HikeCreated",h.id,actor,now); return h }
 fun register(id: String, actor: String, now: LocalDateTime): Registration { val h=get(id); val old=h.status; val r=h.add(actor,now,registrations); repo.save(h); emit("RegistrationCreated",r.id,actor,now); if(old!=h.status) emit("HikeStatusChanged",id,actor,now); return r }
 fun cancelRegistration(id: String, actor: String, now: LocalDateTime): Registration? { val h=all().first { it.registrations.any { r -> r.id==id } }; val old=h.status; val promoted=h.cancelRegistration(id,actor,now); repo.save(h); emit("RegistrationCancelled",id,actor,now); promoted?.let { emit("RegistrationPromoted",it.id,actor,now) }; if(old!=h.status) emit("HikeStatusChanged",h.id,actor,now); return promoted }
 fun close(now: LocalDateTime): Int = all().count { h -> if(h.close(now)) { repo.save(h); emit("HikeClosed",h.id,"SYSTEM",now); true } else false }
 fun cancel(id: String, actor: String, now: LocalDateTime, reason: String): List<Registration> { val h=get(id); val affected=h.cancel(now,reason); repo.save(h); emit("HikeCancelled",id,actor,now); affected.forEach { emit("RegistrationCancelled",it.id,actor,now) }; return affected }
}
