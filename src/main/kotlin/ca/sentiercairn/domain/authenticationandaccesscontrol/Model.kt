package ca.sentiercairn.domain.authenticationandaccesscontrol

import java.time.*
data class Actor(val id: String, val administrator: Boolean = false)
fun interface AccessFacade { fun current(): Actor }
