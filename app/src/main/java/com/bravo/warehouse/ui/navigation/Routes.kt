package com.bravo.warehouse.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface BravoRoute {
    @Serializable
    data object Dashboard : BravoRoute

    @Serializable
    data object Items : BravoRoute

    @Serializable
    data object Warehouses : BravoRoute

    @Serializable
    data class Supply(val draftId: Long = 0L) : BravoRoute

    @Serializable
    data class Dispatch(val draftId: Long = 0L) : BravoRoute

    @Serializable
    data class Transfer(val draftId: Long = 0L) : BravoRoute

    @Serializable
    data class Returns(val draftId: Long = 0L) : BravoRoute

    @Serializable
    data class Stocktaking(val draftId: Long = 0L) : BravoRoute

    @Serializable
    data object Documents : BravoRoute

    @Serializable
    data object Reports : BravoRoute

    @Serializable
    data object Settings : BravoRoute

    @Serializable
    data object Backup : BravoRoute

    @Serializable
    data object AuditLog : BravoRoute
}
