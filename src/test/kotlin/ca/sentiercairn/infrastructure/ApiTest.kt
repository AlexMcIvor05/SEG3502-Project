package ca.sentiercairn.infrastructure

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.boot.SpringApplication
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ApiTest {
    @TempDir
    lateinit var temp: Path

    private val http = HttpClient.newHttpClient()
    private val json = jacksonObjectMapper()
    private val demoPassword = "Cairn-demo-2026"

    private fun withServer(database: String, test: (String) -> Unit) {
        SpringApplication.run(
            Server::class.java,
            "--server.port=0",
            "--server.address=127.0.0.1",
            "--DB_PATH=${temp.resolve(database)}",
            "--TRAILS_FILE=catalog/trails.json",
            "--DEMO_PASSWORD=$demoPassword",
            "--SMTP_HOST=127.0.0.1",
            "--SMTP_PORT=1"
        ).use { context ->
            val port = (context as ServletWebServerApplicationContext).webServer.port
            test("http://127.0.0.1:$port/api")
        }
    }

    private fun request(
        base: String,
        path: String,
        body: Map<String, Any>? = null,
        cookie: String? = null
    ): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI.create("$base/$path"))
        if (cookie != null) request.header("Cookie", cookie)
        if (body != null) {
            request.header("Content-Type", "application/json")
            request.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun login(base: String, id: String, password: String = demoPassword, cookie: String? = null) =
        request(base, "login", mapOf("email" to "$id@example.org", "password" to password), cookie)

    private fun session(response: HttpResponse<String>): String {
        assertEquals(200, response.statusCode(), response.body())
        return response.headers().firstValue("Set-Cookie").orElseThrow().substringBefore(';')
    }

    private fun payload(response: HttpResponse<String>): JsonNode {
        assertEquals(200, response.statusCode(), response.body())
        return json.readTree(response.body())
    }

    @Test
    fun loginAssignsRolesAndRotatesSession() = withServer("login.db") { api ->
        assertEquals(401, login(api, "admin", "incorrect").statusCode())
        assertEquals(401, request(api, "me").statusCode())
        val hikerLogin = login(api, "hiker")
        val hiker = session(hikerLogin)
        assertTrue(!payload(hikerLogin)["administrator"].asBoolean())
        val adminLogin = login(api, "admin", cookie = hiker)
        assertNotEquals(hiker, session(adminLogin))
        assertTrue(payload(adminLogin)["administrator"].asBoolean())
        assertEquals(401, request(api, "me", cookie = hiker).statusCode())
        val organizer = payload(login(api, "organizer"))
        assertTrue(organizer["organizer"].asBoolean())
    }

    @Test
    fun logoutInvalidatesTheSession() = withServer("logout.db") { api ->
        val cookie = session(login(api, "hiker"))
        assertEquals(200, request(api, "me", cookie = cookie).statusCode())
        assertEquals(200, request(api, "logout", emptyMap(), cookie).statusCode())
        assertEquals(401, request(api, "me", cookie = cookie).statusCode())
    }

    @Test
    fun profileReturnsEditableDetailsWithoutPasswordData() = withServer("profile.db") { api ->
        assertEquals(401, request(api, "profile").statusCode())

        val hikerProfile = payload(request(api, "profile", cookie = session(login(api, "hiker"))))
        assertEquals("hiker@example.org", hikerProfile["email"].asText())
        assertEquals("hiker", hikerProfile["firstName"].asText())
        assertEquals("5550100", hikerProfile["phoneNumber"].asText())
        assertEquals("EXPERT", hikerProfile["skill"].asText())
        assertTrue(!hikerProfile.has("passwordHash"))

        val organizerProfile = payload(request(api, "profile", cookie = session(login(api, "organizer"))))
        assertEquals("demo", organizerProfile["certificationNumber"].asText())
        assertEquals("EXPERT", organizerProfile["organizerLevel"].asText())
    }

    @Test
    fun hikersCanViewAndCancelOnlyTheirActiveRegistrations() = withServer("my-registrations.db") { api ->
        val today = LocalDate.now(ZoneId.of("America/Toronto"))
        val start = today.plusDays(5)
        val organizer = session(login(api, "organizer"))
        val hiker = session(login(api, "hiker"))

        assertEquals(401, request(api, "my-registrations").statusCode())
        val hikeId = payload(request(api, "hikes", mapOf(
            "title" to "My upcoming hike",
            "description" to "Test registration listing",
            "trailId" to "pioneers",
            "startsAt" to "${start}T12:00:00",
            "durationMinutes" to 60,
            "registrationDeadline" to "${start.minusDays(1)}T12:00:00",
            "capacity" to 5
        ), organizer))["hikeId"].asText()
        val registration = payload(request(api, "register-hike", mapOf("hikeId" to hikeId), hiker))
        val registrationId = registration["registrationId"].asText()

        assertEquals(0, payload(request(api, "my-registrations", cookie = organizer)).size())
        val registrations = payload(request(api, "my-registrations", cookie = hiker))
        assertEquals(1, registrations.size())
        assertEquals(registrationId, registrations[0]["registrationId"].asText())
        assertEquals(hikeId, registrations[0]["hikeId"].asText())
        assertEquals("CONFIRMED", registrations[0]["status"].asText())
        assertTrue(registrations[0]["canCancel"].asBoolean())

        assertEquals(200, request(api, "cancel-registration", mapOf("registrationId" to registrationId), hiker).statusCode())
        assertEquals(0, payload(request(api, "my-registrations", cookie = hiker)).size())
    }

    @Test
    fun hikerRegistrationExplainsInvalidFieldsAndInvitationCodes() = withServer("registration.db") { api ->
        val valid = mutableMapOf<String, Any>(
            "invitationCode" to "cairn-demo",
            "email" to "new-hiker@example.org",
            "password" to "test-password",
            "firstName" to "New",
            "lastName" to "Hiker",
            "dateOfBirth" to "1990-04-23",
            "phoneNumber" to "5550102",
            "emergencyContactName" to "Contact",
            "emergencyContactPhone" to "5550103",
            "liabilityWaiverAccepted" to true,
            "guardianConsentAccepted" to false,
            "guardianName" to "",
            "address" to "",
            "skill" to "BEGINNER"
        )

        val missingDate = request(api, "register-hiker", valid - "dateOfBirth")
        assertEquals(400, missingDate.statusCode())
        assertTrue(missingDate.body().contains("date de naissance"))

        valid["liabilityWaiverAccepted"] = false
        val missingWaiver = request(api, "register-hiker", valid)
        assertEquals(400, missingWaiver.statusCode())
        assertTrue(missingWaiver.body().contains("décharge de responsabilité"))

        valid["liabilityWaiverAccepted"] = true
        assertEquals(200, request(api, "register-hiker", valid).statusCode())

        valid["email"] = "another-hiker@example.org"
        val reusedInvitation = request(api, "register-hiker", valid)
        assertEquals(400, reusedInvitation.statusCode())
        assertTrue(reusedInvitation.body().contains("invalide ou a déjà été utilisé"))
    }

    @Test
    fun reportsRequireAnAdminAndFilterByTrailAndPeriod() = withServer("reports.db") { api ->
        val today = LocalDate.now(ZoneId.of("America/Toronto"))
        val date = today.plusDays(5)
        val organizer = session(login(api, "organizer"))
        val admin = session(login(api, "admin"))
        val hiker = session(login(api, "hiker"))
        val criteria = mapOf("trailId" to "pioneers", "from" to date.toString(), "to" to date.toString())
        assertEquals(401, request(api, "report", criteria).statusCode())
        assertEquals(403, request(api, "report", criteria, hiker).statusCode())
        assertEquals(400, request(api, "report", criteria + ("trailId" to "unknown"), admin).statusCode())
        assertEquals(400, request(api, "report", criteria + ("from" to date.plusDays(1).toString()), admin).statusCode())

        fun create(trail: String, day: LocalDate): String = payload(
            request(api, "hikes", mapOf(
                "title" to "Sortie", "description" to "Test", "trailId" to trail,
                "startsAt" to "${day}T12:00:00", "durationMinutes" to 60,
                "registrationDeadline" to "${day.minusDays(1)}T12:00:00", "capacity" to 5
            ), organizer)
        )["hikeId"].asText()

        val hike = create("pioneers", date)
        assertEquals(200, request(api, "register-hike", mapOf("hikeId" to hike), hiker).statusCode())
        val cancelled = create("pioneers", date)
        assertEquals(200, request(api, "cancel-hike", mapOf("hikeId" to cancelled, "reason" to "Test"), admin).statusCode())
        create("pioneers", date.plusDays(1))
        create("sugarbush", date)
        val report = payload(request(api, "report", criteria, admin))
        assertEquals(2, report["hikes"].asInt())
        assertEquals(1, report["participants"].asInt())
        assertEquals(1, report["cancellations"].asInt())
    }
}
