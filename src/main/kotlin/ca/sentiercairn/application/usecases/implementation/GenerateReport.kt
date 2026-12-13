package ca.sentiercairn.application.usecases.implementation
import ca.sentiercairn.domain.authenticationandaccesscontrol.AccessFacade
import ca.sentiercairn.domain.hikemanagement.HikeFacade
import ca.sentiercairn.domain.ccntrailcatalog.TrailFacade
import ca.sentiercairn.domain.trailusagereports.ReportFacade
import java.time.LocalDate
class GenerateReport(private val hikes:HikeFacade,private val access:AccessFacade,private val trails:TrailFacade) {
 fun generate(trailId:String,from:LocalDate,to:LocalDate):ca.sentiercairn.domain.trailusagereports.TrailUsageReport {
  require(access.current().administrator)
  trails.get(trailId)
  return ReportFacade(hikes).generate(trailId,from,to)
 }
}
