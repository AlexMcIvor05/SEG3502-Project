package ca.sentiercairn.application.services
import java.time.LocalDate
import ca.sentiercairn.domain.ccntrailcatalog.Trail
import ca.sentiercairn.domain.notificationsandreminders.Notification
fun interface EmailService { fun send(notification: Notification) }
fun interface WeatherService { fun precipitation(trail: Trail, date: LocalDate): Boolean }
fun interface PasswordHasher { fun hash(password: String): String }
