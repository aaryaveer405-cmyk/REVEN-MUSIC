package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface RevenRoute {
    @Serializable data object Splash : RevenRoute
    @Serializable data object Welcome : RevenRoute
    @Serializable data object TermsOnboarding : RevenRoute
    @Serializable data object ProfileSetup : RevenRoute
    @Serializable data object ImportOnboarding : RevenRoute

    // Primary tabs
    @Serializable data object Home : RevenRoute
    @Serializable data object Search : RevenRoute
    @Serializable data class Library(val openImporter: Boolean = false) : RevenRoute
    @Serializable data object Hub : RevenRoute

    // Secondary routes
    @Serializable data class PlaylistDetail(val playlistId: String) : RevenRoute
    @Serializable data class CollectionDetail(val mode: String, val title: String) : RevenRoute
    @Serializable data class LibraryCategory(val category: String) : RevenRoute
    @Serializable data object LikedSongs : RevenRoute
    @Serializable data object Downloads : RevenRoute
    @Serializable data object History : RevenRoute
    @Serializable data object Settings : RevenRoute
    @Serializable data object Equalizer : RevenRoute
    @Serializable data class Wrapped(val initialYearly: Boolean = false) : RevenRoute
    @Serializable data object About : RevenRoute
    @Serializable data object TermsFull : RevenRoute
    @Serializable data object MeetDev : RevenRoute
    @Serializable data object HelpUs : RevenRoute
}
