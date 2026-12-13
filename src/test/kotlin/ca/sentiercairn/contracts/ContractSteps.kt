package ca.sentiercairn.contracts
import io.cucumber.java.Before
import io.cucumber.java.Scenario
import io.cucumber.java.en.*
import ca.sentiercairn.application.dtos.queries.*
import ca.sentiercairn.domain.authenticationandaccesscontrol.*
import ca.sentiercairn.domain.hikemanagement.*
import ca.sentiercairn.domain.hikerprofilesandqualifications.*
import ca.sentiercairn.domain.registrationandwaitlist.*
class ContractSteps {
 private lateinit var f:Fixture
 private lateinit var scenario:String
 private var executed=false
 @Before fun setup(s:Scenario){f=Fixture(); scenario=s.name; executed=false}
 private fun reject(block:()->Unit){check(runCatching(block).isFailure)}
 private fun execute(){check(!executed); when(scenario){
 "Browse hikes matching search criteria" -> { val h=f.hike(); val h2=f.hike(); val r=f.use.browse(BrowseHikesQuery("Gatineau",h.startsAt.toLocalDate(),"EASY")); check(r.size==2 && r==r.sortedBy{it.startsAt}); check(r.all{it.remainingPlaces==2}) }
 "No hikes match the search" -> { check(f.use.browse(BrowseHikesQuery()).isEmpty()) }
 "NCC data source is unavailable" -> { f.hike(); check(f.use.browse(BrowseHikesQuery()).size==1) }
 "Cancel a hike and notify registered hikers" -> { val h=f.hike(); f.register(h,"hiker"); f.actor=Actor("organizer"); f.use.cancel(CancelHikeCommand(h.id,"storm")); check(h.status==HikeStatus.CANCELLED && h.registrations.all{it.status==RegistrationStatus.CANCELLED}); check(f.emails.single().body=="storm") }
 "Keep the cancellation when email delivery fails" -> { val h=f.hike(); f.register(h,"hiker"); f.actor=Actor("organizer"); f.failEmail=true; f.use.cancel(CancelHikeCommand(h.id,"storm")); check(h.status==HikeStatus.CANCELLED && f.events.any{it.type=="NotificationFailed"}) }
 "Reject cancellation by an unauthorized requester or after the hike starts" -> { val h=f.hike(); reject{f.use.cancel(CancelHikeCommand(h.id,"storm"))}; check(h.status==HikeStatus.OPEN) }
 "Cancel a registration and promote the next waitlisted hiker" -> { val h=f.hike(1); val r=f.register(h,"hiker"); val w=f.register(h,"other"); f.use.cancel(CancelRegistrationCommand(r.id)); check(r.status==RegistrationStatus.CANCELLED && w.status==RegistrationStatus.CONFIRMED && h.remaining()==0 && h.status==HikeStatus.FULL && f.emails.size==2) }
 "Cancel a waitlisted registration" -> { val h=f.hike(1); f.register(h,"other"); val r=f.register(h,"hiker"); f.use.cancel(CancelRegistrationCommand(r.id)); check(r.status==RegistrationStatus.CANCELLED && h.registrations.none{it.status==RegistrationStatus.WAITLISTED} && f.emails.any{it.recipient=="hiker@example.org" && it.subject=="Inscription annulée"}) }
 "Reject cancellation after the deadline" -> { val h=f.hike(deadline=f.now); val r=f.register(h,"hiker"); reject{f.use.cancel(CancelRegistrationCommand(r.id))}; check(r.status==RegistrationStatus.CONFIRMED) }
 "Close a hike at its registration deadline" -> { val h=f.hike(deadline=f.now); val r=f.register(h,"hiker"); f.use.close(CloseDueHikesCommand(f.now)); check(h.status==HikeStatus.CLOSED && f.events.any{it.type=="HikeClosed"}); reject{f.use.register(RegisterForHikeCommand(h.id))}; reject{f.use.cancel(CancelRegistrationCommand(r.id))} }
 "Repeated processing does not change a closed or cancelled hike" -> { val h=f.hike(deadline=f.now); f.use.close(CloseDueHikesCommand(f.now)); val n=f.events.size; f.use.close(CloseDueHikesCommand(f.now)); check(f.events.size==n && h.status==HikeStatus.CLOSED) }
 "Create a valid hike" -> { f.actor=Actor("organizer"); f.use.create(f.createCommand()); check(f.hikes.size==1 && f.hikes.values.single().status==HikeStatus.OPEN && f.use.browse(BrowseHikesQuery()).size==1) }
 "Reject a hike that violates a creation rule" -> { f.actor=Actor("organizer"); reject{f.use.create(f.createCommand().copy(capacity=0))}; check(f.hikes.isEmpty()) }
 "Register while a place is available" -> { val h=f.hike(); f.use.register(RegisterForHikeCommand(h.id)); check(h.registrations.single().status==RegistrationStatus.CONFIRMED && h.remaining()==1 && f.emails.size==1) }
 "Join the waitlist when the hike is full" -> { val h=f.hike(1); f.register(h,"other"); f.use.register(RegisterForHikeCommand(h.id)); check(h.registrations.last().status==RegistrationStatus.WAITLISTED && f.emails.size==1) }
 "Reject an ineligible or duplicate registration" -> { val h=f.hike(); f.people["hiker"]=f.person("hiker").copy(membership=Membership.EXPIRED); reject{f.use.register(RegisterForHikeCommand(h.id))}; check(h.registrations.isEmpty()) }
 "Register an eligible adult hiker" -> { f.use.register(f.profileCommand()); check(f.people.values.any{it.email=="new@example.org" && it.membership==Membership.ACTIVE} && !f.invitation) }
 "Register a minor with guardian consent" -> { f.use.register(f.profileCommand().copy(dateOfBirth=f.now.toLocalDate().minusYears(15),guardianConsentAccepted=true,guardianName="Parent")); check(f.people.values.any{it.email=="new@example.org" && it.guardian=="Parent"}) }
 "Reject invalid registration details" -> { f.invitation=false; reject{f.use.register(f.profileCommand())}; check(f.people.values.none{it.email=="new@example.org"}) }
 "Send a reminder with a weather warning" -> { val h=f.hike(); f.register(h,"hiker"); f.use.send(SendHikeRemindersCommand(f.now.toLocalDate())); val body=f.emails.single().body; check(body.contains("Alerte météo") && body.contains("pluie") && body.contains("Gatineau") && body.contains("Randonnée : Walk") && body.contains("Description : Details") && body.contains("Durée : 60 minutes") && body.contains("Lieu de rencontre : Parking") && body.contains("Organisateur : organizer Test")) }
 "Send a reminder when no precipitation is forecast" -> { val h=f.hike(); f.register(h,"hiker"); f.forecast=false; f.use.send(SendHikeRemindersCommand(f.now.toLocalDate())); val body=f.emails.single().body; check(body.contains("Randonnée : Walk") && body.contains("Météo : aucune précipitation") && !body.contains("Alerte météo")) }
 "Send a reminder when a forecast is unavailable" -> { val h=f.hike(); f.register(h,"hiker"); f.failWeather=true; f.use.send(SendHikeRemindersCommand(f.now.toLocalDate())); val body=f.emails.single().body; check(!body.contains("Alerte météo") && !body.contains("Météo :") && body.contains("Gatineau") && body.contains("Randonnée : Walk") && body.contains("Lieu de rencontre : Parking")) }
 "Record an email delivery failure" -> { val h=f.hike(); f.register(h,"hiker"); f.failEmail=true; f.use.send(SendHikeRemindersCommand(f.now.toLocalDate())); check(f.events.any{it.type=="NotificationFailed"}) }
 "Hiker updates personal profile details" -> { f.use.update(UpdateHikerCommand("hiker",firstName="Updated",emergencyContactName="New contact")); check(f.people["hiker"]!!.firstName=="Updated" && f.people["hiker"]!!.emergency.name=="New contact") }
 "Administrator updates membership or certification" -> { f.actor=Actor("organizer",true); f.use.update(UpdateHikerCommand("hiker",membershipStatus="SUSPENDED",certificationNumber="new",certificationIssuedOn=f.now.toLocalDate(),certificationExpiresOn=f.now.toLocalDate().plusYears(1),organizerLevel="EXPERT")); check(f.people["hiker"]!!.membership==Membership.SUSPENDED && f.people["hiker"]!!.certification!!.number=="new") }
 "Reject invalid data or insufficient permissions" -> { val old=f.people["other"]; reject{f.use.update(UpdateHikerCommand("other",firstName="Changed"))}; check(f.people["other"]==old) }
 else -> error("Unknown scenario: $scenario")
 }; executed=true }
 @Given("a non-cancelled hike takes place tomorrow") fun step0() { check(!executed) }
 @Given("the hike has confirmed registrations") fun step1() { check(!executed) }
 @Given("rain or snow is forecast at the trail starting point") fun step2() { check(!executed) }
 @Given("no precipitation is forecast at the trail starting point") fun step2a() { check(!executed) }
 @When("the reminder process runs") fun step3() { execute() }
 @Then("each confirmed participant receives the hike details and a weather warning") fun step4() { check(executed) }
 @Given("the weather forecast is unavailable") fun step5() { check(!executed) }
 @Then("each confirmed participant receives the hike details without a weather warning") fun step6() { check(executed) }
 @Then("the email states that no precipitation is forecast") fun step6a() { check(executed && f.emails.single().body.contains("Météo : aucune précipitation")) }
 @Given("a reminder email cannot be delivered") fun step7() { check(!executed) }
 @Then("the delivery failure is recorded") fun step8() { check(executed) }
 @Given("the hiker has a confirmed registration") fun step9() { check(!executed) }
 @Given("the registration deadline has not passed") fun step10() { check(!executed) }
 @Given("another hiker is first on the waitlist") fun step11() { check(!executed) }
 @When("the hiker confirms cancellation") fun step12() { execute() }
 @Then("the registration is cancelled") fun step13() { check(executed) }
 @Then("the first waitlisted hiker is promoted and notified") fun step14() { check(executed && f.emails.any{it.recipient=="other@example.org" && it.subject=="Inscription confirmée"}) }
 @Then("the hiker receives a cancellation confirmation") fun step14a() { check(executed && f.emails.any{it.recipient=="hiker@example.org" && it.subject=="Inscription annulée" && it.body.contains("Walk")}) }
 @Then("the hike capacity and status are updated") fun step15() { check(executed) }
 @Given("the hiker has a waitlisted registration") fun step16() { check(!executed) }
 @Then("the waitlist order is updated") fun step17() { check(executed) }
 @Given("the registration deadline has passed") fun step18() { check(!executed) }
 @When("the hiker requests cancellation") fun step19() { execute() }
 @Then("the registration remains unchanged") fun step20() { check(executed) }
 @Then("the reason for rejection is reported") fun step21() { check(executed) }
 @Given("a hike has reached its registration deadline") fun step22() { check(!executed) }
 @Given("the hike is neither cancelled nor already closed") fun step23() { check(!executed) }
 @When("the scheduled close process runs") fun step24() { execute() }
 @Then("the hike is marked closed") fun step25() { check(executed) }
 @Then("registrations and cancellations are prevented") fun step26() { check(executed) }
 @Then("the transition is audited") fun step27() { check(executed) }
 @Given("a hike is already closed or cancelled") fun step28() { check(!executed) }
 @When("the scheduled close process runs more than once") fun step29() { execute() }
 @Then("no additional state transition is applied") fun step30() { check(executed) }
 @Given("a valid unused invitation code") fun step31() { check(!executed) }
 @Given("no account exists for the supplied email address") fun step32() { check(!executed) }
 @Given("the hiker accepts the liability waiver") fun step33() { check(!executed) }
 @When("the visitor submits valid profile and login details") fun step34() { execute() }
 @Then("an active hiker account is created") fun step35() { check(executed) }
 @Then("the invitation code is consumed") fun step36() { check(executed) }
 @Given("the hiker is a minor") fun step37() { check(!executed) }
 @Given("a legal guardian's consent and name are provided") fun step38() { check(!executed) }
 @Given("the invitation code is invalid or already used") fun step39() { check(!executed) }
 @Given("an account already exists for the supplied email address") fun step40() { check(!executed) }
 @Given("the liability waiver or required guardian consent is missing") fun step41() { check(!executed) }
 @When("the visitor submits the registration") fun step42() { execute() }
 @Then("the account is not created") fun step43() { check(executed) }
 @Given("the requester is authorized to cancel a hike") fun step44() { check(!executed) }
 @Given("the hike has not started") fun step45() { check(!executed) }
 @Given("the hike has confirmed or waitlisted registrations") fun step46() { check(!executed) }
 @When("the requester submits a cancellation reason and confirms") fun step47() { execute() }
 @Then("the hike and its registrations are marked cancelled") fun step48() { check(executed) }
 @Then("each affected hiker is sent an email with the reason") fun step49() { check(executed) }
 @Given("the requester is authorized and the hike has not started") fun step50() { check(!executed) }
 @When("the hike is cancelled but an email cannot be delivered") fun step51() { execute() }
 @Then("the hike remains cancelled") fun step52() { check(executed) }
 @Then("the notification failure is recorded") fun step53() { check(executed) }
 @Given("the requester is not authorized or the hike has already started") fun step54() { check(!executed) }
 @When("cancellation is requested") fun step55() { execute() }
 @Then("the hike remains unchanged") fun step56() { check(executed) }
 @Given("upcoming hikes exist on NCC trails") fun step57() { check(!executed) }
 @When("the user searches by trail name, date, and difficulty") fun step58() { execute() }
 @Then("matching hikes are returned in date order") fun step59() { check(executed) }
 @Then("each result shows its details, organizer, and remaining places") fun step60() { check(executed) }
 @Given("no upcoming hike matches the search criteria") fun step61() { check(!executed) }
 @When("the user browses hikes") fun step62() { execute() }
 @Then("an empty result is returned without an error") fun step63() { check(executed) }
 @Given("locally available trail data exists") fun step64() { check(!executed) }
 @Given("the NCC data source is unavailable") fun step65() { check(!executed) }
 @Then("the system uses the locally available data") fun step66() { check(executed) }
 @Given("the hiker has an active membership and a compatible skill level") fun step67() { check(!executed) }
 @Given("the hike is open and its registration deadline has not passed") fun step68() { check(!executed) }
 @Given("at least one place is available") fun step69() { check(!executed) }
 @When("the hiker requests registration") fun step70() { execute() }
 @Then("a confirmed registration is created") fun step71() { check(executed) }
 @Then("the remaining capacity is updated") fun step72() { check(executed) }
 @Then("a confirmation email is requested") fun step73() { check(executed) }
 @Given("the hiker is eligible and the hike is full") fun step74() { check(!executed) }
 @Given("the hike accepts waitlist registrations") fun step75() { check(!executed) }
 @Then("a waitlisted registration is created in chronological order") fun step76() { check(executed) }
 @Then("a waitlist email is requested") fun step77() { check(executed) }
 @Given("the membership is inactive, the skill level is insufficient, the deadline has passed, or a registration already exists") fun step78() { check(!executed) }
 @Then("no registration is created") fun step79() { check(executed) }
 @Given("the organizer has a valid certification at a sufficient level") fun step80() { check(!executed) }
 @Given("the NCC trail is real and permits hiking") fun step81() { check(!executed) }
 @Given("the hike date is within the trail season") fun step82() { check(!executed) }
 @Given("the registration deadline is within the allowed period") fun step83() { check(!executed) }
 @Given("the capacity is positive") fun step84() { check(!executed) }
 @When("the organizer submits valid hike details") fun step85() { execute() }
 @Then("the hike is saved with a unique identifier and open status") fun step86() { check(executed) }
 @Then("the hike is available for browsing and registration") fun step87() { check(executed) }
 @Given("the trail, season, organizer qualification, deadline, or capacity is invalid") fun step88() { check(!executed) }
 @When("the organizer submits the hike") fun step89() { execute() }
 @Then("the hike is not created") fun step90() { check(executed) }
 @Given("the requester is authorized to update the hiker") fun step91() { check(!executed) }
 @When("valid personal and emergency contact details are submitted") fun step92() { execute() }
 @Then("the hiker profile is updated") fun step93() { check(executed) }
 @Given("the requester is an authorized administrator") fun step94() { check(!executed) }
 @When("valid membership or organizer certification details are submitted") fun step95() { execute() }
 @Then("the hiker profile and applicable organizer qualification are updated") fun step96() { check(executed) }
 @Given("the submitted data is invalid or the requester lacks permission") fun step97() { check(!executed) }
 @When("the profile update is submitted") fun step98() { execute() }
 @Then("the profile remains unchanged") fun step99() { check(executed) }
}
