package app.podstash.ui.nav

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Bottom navigation tabs. Switching tabs resets the back stack to the tab root (prototype behaviour). */
enum class Tab { LIBRARY, DISCOVER, UP_NEXT, PROFILE }

sealed interface Destination : NavKey {
    /** Tab whose bottom-nav item is highlighted while this screen is shown. */
    val tab: Tab
}

@Serializable data object LibraryDest : Destination {
    override val tab = Tab.LIBRARY
}

@Serializable data object DiscoverDest : Destination {
    override val tab = Tab.DISCOVER
}

@Serializable data object UpNextDest : Destination {
    override val tab = Tab.UP_NEXT
}

@Serializable data object ProfileDest : Destination {
    override val tab = Tab.PROFILE
}

@Serializable data class PodcastDest(
    val podcastId: String,
) : Destination {
    override val tab = Tab.LIBRARY
}

@Serializable data class PodcastSettingsDest(
    val podcastId: String,
) : Destination {
    override val tab = Tab.LIBRARY
}

@Serializable data class PodcastEffectsDest(
    val podcastId: String,
) : Destination {
    override val tab = Tab.LIBRARY
}

/** Discover → category chip: that category's chart. */
@Serializable data class CategoryDest(
    val genreId: Int,
    val name: String,
) : Destination {
    override val tab = Tab.DISCOVER
}

/** Episode details page; [tab] keeps the bottom-nav highlight of the screen it was opened from. */
@Serializable data class EpisodeDest(
    val episodeId: String,
    override val tab: Tab = Tab.LIBRARY,
) : Destination

@Serializable data object StatsDest : Destination {
    override val tab = Tab.PROFILE
}

@Serializable data object DownloadsDest : Destination {
    override val tab = Tab.PROFILE
}

@Serializable data object SettingsDest : Destination {
    override val tab = Tab.PROFILE
}

/** Settings subpages. */
enum class SettingsPage { GENERAL, APPEARANCE, STORAGE, AUTO_DOWNLOAD, AUTO_QUEUE, AUDIOBOOKS, OPML, ABOUT }

@Serializable data class SettingsPageDest(
    val page: SettingsPage,
) : Destination {
    override val tab = Tab.PROFILE
}

fun Tab.root(): Destination =
    when (this) {
        Tab.LIBRARY -> LibraryDest
        Tab.DISCOVER -> DiscoverDest
        Tab.UP_NEXT -> UpNextDest
        Tab.PROFILE -> ProfileDest
    }
