package ca.sentiercairn.domain.notificationsandreminders

import java.time.*
data class Notification(val recipient: String, val subject: String, val body: String)
enum class PrecipitationForecast { EXPECTED, NONE, UNAVAILABLE }
class NotificationFacade {
 fun reminder(recipient: String, details: String, forecast: PrecipitationForecast): Notification {
  val weatherDetails=when(forecast) {
   PrecipitationForecast.EXPECTED -> "\n\nAlerte météo : des précipitations (pluie ou neige) sont prévues au point de rencontre. Prévoyez des vêtements appropriés."
   PrecipitationForecast.NONE -> "\n\nMétéo : aucune précipitation n’est prévue au point de rencontre pour cette journée."
   PrecipitationForecast.UNAVAILABLE -> ""
  }
  return Notification(recipient,"Rappel de randonnée",details+weatherDetails)
 }
}
