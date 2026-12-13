package ca.sentiercairn.domain.trailusagereports

import java.time.*
import ca.sentiercairn.domain.hikemanagement.*
import ca.sentiercairn.domain.registrationandwaitlist.RegistrationStatus
data class TrailUsageReport(val hikes: Int, val participants: Int, val cancellations: Int)
class ReportFacade(private val hikes: HikeFacade) { fun generate(trailId: String, from: LocalDate, to: LocalDate): TrailUsageReport { require(from <= to); val selected=hikes.all().filter { it.trailId==trailId && it.startsAt.toLocalDate() in from..to }; return TrailUsageReport(selected.size,selected.sumOf { h -> h.registrations.count { it.status==RegistrationStatus.CONFIRMED } },selected.count { it.status==HikeStatus.CANCELLED }) } }
