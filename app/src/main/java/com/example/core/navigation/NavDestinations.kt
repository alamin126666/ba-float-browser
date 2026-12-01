package com.example.core.navigation

import kotlinx.serialization.Serializable

sealed interface MainDestination {
    @Serializable
    data object Home : MainDestination

    @Serializable
    data object Browser : MainDestination

    @Serializable
    data object Floating : MainDestination

    @Serializable
    data object Library : MainDestination

    @Serializable
    data object Settings : MainDestination

    @Serializable
    data object SplitView : MainDestination
}
