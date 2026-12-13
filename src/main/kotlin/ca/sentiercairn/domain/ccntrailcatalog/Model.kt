package ca.sentiercairn.domain.ccntrailcatalog

import java.time.*
enum class Difficulty { EASY, MODERATE, DIFFICULT, VERY_DIFFICULT }
enum class Season { ALL_YEAR, SUMMER, WINTER }
data class Coordinates(val latitude: Double, val longitude: Double) {
 init { require(latitude in -90.0..90.0 && longitude in -180.0..180.0) }
}
data class Trail(val id: String, val name: String, val difficulty: Difficulty, val season: Season, val hikingAllowed: Boolean, val meetingPoint: String, val meetingCoordinates: Coordinates? = null) {
 fun openOn(date: LocalDate) = season == Season.ALL_YEAR || (season == Season.SUMMER && date.monthValue in 5..10) || (season == Season.WINTER && date.monthValue !in 5..10)
}
interface TrailRepository { fun find(id: String): Trail? }
class TrailFacade(private val repository: TrailRepository) { fun get(id: String) = requireNotNull(repository.find(id)) }
