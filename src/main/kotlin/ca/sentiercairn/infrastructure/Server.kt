package ca.sentiercairn.infrastructure
import ca.sentiercairn.application.dtos.queries.*
import ca.sentiercairn.application.usecases.implementation.UseCases
import ca.sentiercairn.application.services.*
import ca.sentiercairn.domain.authenticationandaccesscontrol.*
import ca.sentiercairn.domain.ccntrailcatalog.*
import ca.sentiercairn.domain.hikemanagement.*
import ca.sentiercairn.domain.hikerprofilesandqualifications.*
import ca.sentiercairn.domain.registrationandwaitlist.*
import ca.sentiercairn.domain.securepersistenceandaudit.*
import ca.sentiercairn.domain.trailusagereports.*
import com.fasterxml.jackson.module.kotlin.*
import com.fasterxml.jackson.databind.*
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.web.bind.annotation.*
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.scheduling.annotation.*
import jakarta.servlet.http.HttpServletRequest
import java.sql.DriverManager
import java.time.*
import java.util.UUID
import java.net.URI
import java.net.http.*
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.springframework.mail.SimpleMailMessage
@SpringBootApplication(proxyBeanMethods=false)
@EnableScheduling
class Server
fun main(args:Array<String>) { SpringApplication.run(Server::class.java,*args) }
class Store(private val dbPath: String) {
 private val keyFile=java.nio.file.Path.of(dbPath+".key")
 private val key:javax.crypto.spec.SecretKeySpec = run {
  if(!java.nio.file.Files.exists(keyFile)) {
   val bytes=ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
   try { java.nio.file.Files.write(keyFile,bytes,java.nio.file.StandardOpenOption.CREATE_NEW) } catch(_:java.nio.file.FileAlreadyExistsException) {}
   runCatching { java.nio.file.Files.setPosixFilePermissions(keyFile,java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")) }
  }
  javax.crypto.spec.SecretKeySpec(java.nio.file.Files.readAllBytes(keyFile),"AES")
 }
 private fun seal(value:String):String {
  val nonce=ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
  val cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,key,javax.crypto.spec.GCMParameterSpec(128,nonce))
  return "gcm:"+java.util.Base64.getEncoder().encodeToString(nonce+cipher.doFinal(value.toByteArray(Charsets.UTF_8)))
 }
 private fun unseal(value:String):String {
  if(!value.startsWith("gcm:")) return value
  val bytes=java.util.Base64.getDecoder().decode(value.substring(4))
  val cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(javax.crypto.Cipher.DECRYPT_MODE,key,javax.crypto.spec.GCMParameterSpec(128,bytes.copyOfRange(0,12)))
  return cipher.doFinal(bytes.copyOfRange(12,bytes.size)).toString(Charsets.UTF_8)
 }

 val json=jacksonObjectMapper().registerModule(JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
 private val db=DriverManager.getConnection("jdbc:sqlite:$dbPath")
 fun close() = db.close()
 init { db.createStatement().use { it.execute("CREATE TABLE IF NOT EXISTS records (kind TEXT, id TEXT, body TEXT NOT NULL, PRIMARY KEY(kind,id))") } }
 @Synchronized fun put(kind:String,id:String,value:Any) { db.prepareStatement("INSERT OR REPLACE INTO records VALUES(?,?,?)").use { it.setString(1,kind);it.setString(2,id);it.setString(3,seal(json.writeValueAsString(value)));it.executeUpdate() } }
 @Synchronized fun rows(kind:String):List<String> = db.prepareStatement("SELECT body FROM records WHERE kind=?").use { p -> p.setString(1,kind);p.executeQuery().use { r -> buildList { while(r.next()) add(unseal(r.getString(1))) } } }
 inline fun <reified T> all(kind:String):List<T> = rows(kind).map { json.readValue<T>(it) }
}
data class SavedHike(val id:String,val title:String,val description:String,val trailId:String,val organizerId:String,val startsAt:LocalDateTime,val durationMinutes:Int,val deadline:LocalDateTime,val capacity:Int,val status:HikeStatus,val registrations:List<Registration>) {
 fun restore()=Hike.restore(id,title,description,trailId,organizerId,startsAt,durationMinutes,deadline,capacity,status,registrations)
}
data class Login(val email:String,val password:String)
data class ReportRequest(val trailId:String,val from:LocalDate,val to:LocalDate)
@Service
class CairnService(
 @Value("\${DB_PATH:cairn.db}") dbPath: String,
 @Value("\${TRAILS_FILE:catalog/trails.json}") private val catalogPath: String,
 @Value("\${DEMO_PASSWORD:Cairn-demo-2026}") private val demoPassword: String,
 @Value("\${SMTP_HOST:mail}") private val smtpHost: String,
 @Value("\${SMTP_PORT:1025}") private val smtpPort: Int
) {
 private val store=Store(dbPath)
 @jakarta.annotation.PreDestroy
 fun closeStore() = store.close()
 private val encoder=BCryptPasswordEncoder(); private val clock=Clock.system(ZoneId.of("America/Toronto")); private val actor=ThreadLocal<Actor>()
 private val people=object:HikerRepository {
  override fun find(id:String)=store.all<Hiker>("person").find{it.id==id}
  override fun byEmail(email:String)=store.all<Hiker>("person").find{it.email==email}
  override fun save(hiker:Hiker)=store.put("person",hiker.id,hiker)
 }
 private val events=EventPublisher { store.put("event",UUID.randomUUID().toString(),it) }
 private val hikes=HikeFacade(object:HikeRepository {
  override fun all()=store.all<SavedHike>("hike").map{it.restore()}
  override fun find(id:String)=all().find{it.id==id}
  override fun save(hike:Hike)=with(hike){store.put("hike",id,SavedHike(id,title,description,trailId,organizerId,startsAt,durationMinutes,deadline,capacity,status,registrations))}
 },HikeFactory{it},RegistrationFacade(RegistrationFactory{id,at,status->Registration(UUID.randomUUID().toString(),id,at,status)}),events)
 private val profiles=ProfileFacade(people,HikerFactory{it},object:InvitationRepository {
  override fun valid(code:String)=code in (System.getenv("INVITATION_CODES")?:"cairn-demo").split(",") && code !in store.all<String>("used")
  override fun consume(code:String)=store.put("used",code,code)
 },events)
 private val trails=TrailFacade(object:TrailRepository { override fun find(id:String)=store.all<Trail>("trail").find{it.id==id} })
 private val reportUse=ca.sentiercairn.application.usecases.implementation.GenerateReport(hikes,AccessFacade{actor.get()?:error("Missing actor")},trails)
 private val use=UseCases(hikes,profiles,trails,AccessFacade{actor.get()?:error("Missing actor")},EmailService { n ->
  val mail=JavaMailSenderImpl();mail.host=smtpHost;mail.port=smtpPort;mail.javaMailProperties["mail.smtp.connectiontimeout"]="3000";mail.javaMailProperties["mail.smtp.timeout"]="3000"
  mail.send(SimpleMailMessage().apply { from="cairn@example.org";setTo(n.recipient);subject=n.subject;text=n.body })
 },WeatherService { trail,date ->
  val position = requireNotNull(trail.meetingCoordinates)
  val url=(System.getenv("WEATHER_URL")?:"https://api.open-meteo.com/v1/forecast")+"?latitude=${position.latitude}&longitude=${position.longitude}&daily=precipitation_sum&timezone=America%2FToronto&start_date=$date&end_date=$date"
  val response=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build().send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(4)).build(),HttpResponse.BodyHandlers.ofString());require(response.statusCode()==200);val precipitation=store.json.readTree(response.body()).path("daily").path("precipitation_sum").path(0);require(precipitation.isNumber);precipitation.asDouble()>0
 },PasswordHasher{encoder.encode(it)},events,clock)
 init {
  val today=LocalDate.now(clock)
  for(id in listOf("admin","organizer","hiker")) if(people.find(id)==null) people.save(Hiker(id,"$id@example.org",id,"Demo",today.minusYears(30),"5550100",EmergencyContact("Demo","5550101"),null,encoder.encode(demoPassword),skill=Skill.EXPERT,certification=if(id=="organizer") Certification("demo",today.minusYears(1),today.plusYears(1),Skill.EXPERT) else null))
  val catalog = java.io.File(catalogPath)
  if (catalog.isFile) store.json.readValue<List<Trail>>(catalog).forEach { store.put("trail",it.id,it) }
  else check(catalogPath == "catalog/trails.json") { "Catalogue introuvable" }
  if(store.all<Trail>("trail").isEmpty()) store.put("trail","demo",Trail("demo","Sentier de démonstration (non CCN)",Difficulty.EASY,Season.ALL_YEAR,true,"Parking démo"))
 }
 private fun identity(r:HttpServletRequest):Actor? { val a=r.getSession(false)?.getAttribute("actor") as? Actor ?: return null; return a.takeIf { people.find(it.id)?.membership==Membership.ACTIVE } }
 private fun <T> secured(r:HttpServletRequest,admin:Boolean=false,action:()->T):T = synchronized(this) { val a=identity(r)?:throw ResponseStatusException(HttpStatus.UNAUTHORIZED);if(people.find(a.id)?.membership!=Membership.ACTIVE)throw ResponseStatusException(HttpStatus.FORBIDDEN);if(admin&&!a.administrator)throw ResponseStatusException(HttpStatus.FORBIDDEN);actor.set(a);try{action()}finally{actor.remove()} }
 fun login(c:Login,r:HttpServletRequest):Map<String,Any> = synchronized(this) { val h=people.byEmail(c.email.trim().lowercase());if(h==null||h.membership!=Membership.ACTIVE||!encoder.matches(c.password,h.passwordHash))throw ResponseStatusException(HttpStatus.UNAUTHORIZED);r.getSession(false)?.invalidate();val a=Actor(h.id,h.id=="admin");r.getSession(true).setAttribute("actor",a);mapOf("id" to h.id,"administrator" to a.administrator,"organizer" to (h.certification!=null)) }
 fun logout(r:HttpServletRequest){r.getSession(false)?.invalidate()}
 fun browse(r:HttpServletRequest,trailName:String?,difficulty:String?,hikeDate:String?)=synchronized(this){use.browse(BrowseHikesQuery(trailName=trailName,difficulty=difficulty,hikeDate=hikeDate?.let{LocalDate.parse(it)},requestingHikerId=identity(r)?.id))}
 fun catalog(r:HttpServletRequest)=secured(r){store.all<Trail>("trail").filter{it.hikingAllowed}}
 fun me(r:HttpServletRequest)=secured(r){val h=people.find(identity(r)!!.id)!!;mapOf("id" to h.id,"administrator" to (h.id=="admin"),"organizer" to (h.certification!=null))}
 fun profile(r:HttpServletRequest)=secured(r){
  val h=people.find(identity(r)!!.id)!!
  mapOf(
   "id" to h.id,
   "email" to h.email,
   "firstName" to h.firstName,
   "lastName" to h.lastName,
   "phoneNumber" to h.phone,
   "emergencyContactName" to h.emergency.name,
   "emergencyContactPhone" to h.emergency.phone,
   "address" to h.address,
   "skill" to h.skill.name,
   "membershipStatus" to h.membership.name,
   "certificationNumber" to (h.certification?.number ?: ""),
   "certificationIssuedOn" to (h.certification?.issued?.toString() ?: ""),
   "certificationExpiresOn" to (h.certification?.expires?.toString() ?: ""),
   "organizerLevel" to (h.certification?.level?.name ?: "")
  )
 }
 fun myRegistrations(r:HttpServletRequest)=secured(r){
  val hikerId=identity(r)!!.id
  val evaluatedAt=LocalDateTime.now(clock)
  hikes.all().flatMap { hike ->
   val trail=trails.get(hike.trailId)
   hike.registrations
    .filter { it.hikerId==hikerId && it.status!=RegistrationStatus.CANCELLED }
    .map { registration ->
     mapOf(
      "registrationId" to registration.id,
      "hikeId" to hike.id,
      "title" to hike.title,
      "trailName" to trail.name,
      "startsAt" to hike.startsAt,
      "status" to registration.status.name,
      "canCancel" to hike.accepting(evaluatedAt)
     )
    }
  }.sortedBy { it["startsAt"].toString() }
 }
 fun create(c:CreateHikeCommand,r:HttpServletRequest)=secured(r){use.create(c)}
 fun register(c:RegisterForHikeCommand,r:HttpServletRequest)=secured(r){use.register(c)}
 fun cancel(c:CancelRegistrationCommand,r:HttpServletRequest)=secured(r){use.cancel(c)}
 fun cancelHike(c:CancelHikeCommand,r:HttpServletRequest)=secured(r){use.cancel(c)}
 fun newHiker(c:RegisterHikerCommand)=synchronized(this){use.register(c)}
 fun update(c:UpdateHikerCommand,r:HttpServletRequest)=secured(r){use.update(c)}
 fun report(c:ReportRequest,r:HttpServletRequest)=secured(r,true){reportUse.generate(c.trailId,c.from,c.to)}
 fun close(r:HttpServletRequest)=secured(r,true){use.close(CloseDueHikesCommand(LocalDateTime.now(clock)))}
 fun reminders(r:HttpServletRequest)=secured(r,true){use.send(SendHikeRemindersCommand(LocalDate.now(clock)))}
 @Scheduled(fixedDelay=60000) fun scheduledClose(){synchronized(this){use.close(CloseDueHikesCommand(LocalDateTime.now(clock)))}}
 @Scheduled(cron="0 0 9 * * *",zone="America/Toronto") fun scheduledReminders(){synchronized(this){use.send(SendHikeRemindersCommand(LocalDate.now(clock)))}}
}

@RestController
@RequestMapping("/api")
class Api(private val app: CairnService) {
 @PostMapping("/login") fun login(@RequestBody c: Login, r: HttpServletRequest) = app.login(c, r)
 @PostMapping("/logout") fun logout(r: HttpServletRequest) = app.logout(r)
 @GetMapping("/hikes") fun browse(
  r: HttpServletRequest,
  @RequestParam(name = "trailName", required = false) trailName: String?,
  @RequestParam(name = "difficulty", required = false) difficulty: String?,
  @RequestParam(name = "hikeDate", required = false) hikeDate: String?
 ) = app.browse(r, trailName, difficulty, hikeDate)
 @GetMapping("/trails") fun catalog(r: HttpServletRequest) = app.catalog(r)
 @GetMapping("/me") fun me(r: HttpServletRequest) = app.me(r)
 @GetMapping("/profile") fun profile(r:HttpServletRequest) = app.profile(r)
 @GetMapping("/my-registrations") fun myRegistrations(r:HttpServletRequest) = app.myRegistrations(r)
 @PostMapping("/hikes") fun create(@RequestBody c: CreateHikeCommand, r: HttpServletRequest) = app.create(c, r)
 @PostMapping("/register-hike") fun register(@RequestBody c: RegisterForHikeCommand, r: HttpServletRequest) = app.register(c, r)
 @PostMapping("/cancel-registration") fun cancel(@RequestBody c: CancelRegistrationCommand, r: HttpServletRequest) = app.cancel(c, r)
 @PostMapping("/cancel-hike") fun cancelHike(@RequestBody c: CancelHikeCommand, r: HttpServletRequest) = app.cancelHike(c, r)
 @PostMapping("/register-hiker") fun newHiker(@RequestBody c: RegisterHikerCommand) = app.newHiker(c)
 @PostMapping("/update-hiker") fun update(@RequestBody c: UpdateHikerCommand, r: HttpServletRequest) = app.update(c, r)
 @PostMapping("/report") fun report(@RequestBody c: ReportRequest, r: HttpServletRequest) = app.report(c, r)
 @PostMapping("/close") fun close(r: HttpServletRequest) = app.close(r)
 @PostMapping("/reminders") fun reminders(r: HttpServletRequest) = app.reminders(r)
 @ExceptionHandler(HikerRegistrationException::class) @ResponseStatus(HttpStatus.BAD_REQUEST)
 fun invalidHikerRegistration(e:HikerRegistrationException)=mapOf("error" to e.userMessage)
 @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException::class) @ResponseStatus(HttpStatus.BAD_REQUEST)
 fun unreadableRequest()=mapOf("error" to "Requête incomplète ou format invalide. Vérifiez la date de naissance (AAAA-MM-JJ) et les champs obligatoires.")
 @ExceptionHandler(IllegalArgumentException::class,NoSuchElementException::class) @ResponseStatus(HttpStatus.BAD_REQUEST) fun invalid()=mapOf("error" to "Opération refusée ou données invalides")
}
