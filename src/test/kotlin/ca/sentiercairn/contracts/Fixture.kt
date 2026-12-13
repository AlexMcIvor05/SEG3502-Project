package ca.sentiercairn.contracts
import ca.sentiercairn.application.dtos.queries.*
import ca.sentiercairn.application.usecases.implementation.UseCases
import ca.sentiercairn.application.services.*
import ca.sentiercairn.domain.authenticationandaccesscontrol.*
import ca.sentiercairn.domain.ccntrailcatalog.*
import ca.sentiercairn.domain.hikemanagement.*
import ca.sentiercairn.domain.hikerprofilesandqualifications.*
import ca.sentiercairn.domain.registrationandwaitlist.*
import ca.sentiercairn.domain.notificationsandreminders.*
import ca.sentiercairn.domain.securepersistenceandaudit.*
import java.time.*
class Fixture {
 val now=LocalDateTime.of(2026,6,1,10,0)
 val hikes=linkedMapOf<String,Hike>(); val people=linkedMapOf<String,Hiker>(); val events=mutableListOf<DomainEvent>(); val emails=mutableListOf<Notification>()
 var invitation=true; var failEmail=false; var forecast=true; var failWeather=false; var actor=Actor("hiker"); var serial=0
 val trail=Trail("trail","Gatineau",Difficulty.EASY,Season.ALL_YEAR,true,"Parking")
 val publisher=EventPublisher { events.add(it) }
 val registrations=RegistrationFacade(RegistrationFactory { id,at,status -> Registration("r${++serial}",id,at,status) })
 val hf=HikeFacade(object:HikeRepository { override fun find(id:String)=hikes[id]; override fun all()=hikes.values.toList(); override fun save(hike:Hike){hikes[hike.id]=hike} },HikeFactory { it },registrations,publisher)
 val pf=ProfileFacade(object:HikerRepository { override fun find(id:String)=people[id]; override fun byEmail(email:String)=people.values.find{it.email==email}; override fun save(hiker:Hiker){people[hiker.id]=hiker} },HikerFactory { it },object:InvitationRepository { override fun valid(code:String)=invitation && code=="valid"; override fun consume(code:String){invitation=false} },publisher)
 val use=UseCases(hf,pf,TrailFacade(object:TrailRepository { override fun find(id:String)=trail.takeIf{it.id==id} }),AccessFacade { actor },EmailService { if(failEmail) error("email unavailable"); emails.add(it) },WeatherService { _,_->if(failWeather) error("forecast unavailable") else forecast },PasswordHasher { "stub-hash" },publisher,Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC))
 fun person(id:String)=Hiker(id,"$id@example.org",id,"Test",now.toLocalDate().minusYears(30),"123",EmergencyContact("Contact","456"),null,"hash",certification=Certification("cert",now.toLocalDate().minusYears(1),now.toLocalDate().plusYears(1),Skill.EXPERT))
 init { listOf("hiker","other","organizer").forEach{people[it]=person(it)} }
 fun hike(capacity:Int=2, deadline:LocalDateTime=now.plusHours(2)):Hike=Hike("h${++serial}","Walk","Details",trail.id,"organizer",now.plusDays(1),60,deadline,capacity).also{hikes[it.id]=it}
 fun register(h:Hike,id:String)=h.add(id,now.minusHours(1),registrations)
 fun profileCommand()=RegisterHikerCommand("valid","new@example.org","password","New","Hiker",now.toLocalDate().minusYears(25),"123","Contact","456",true)
 fun createCommand()=CreateHikeCommand("Walk","Details",trail.id,now.plusDays(1),60,now.plusHours(2),2)
}
