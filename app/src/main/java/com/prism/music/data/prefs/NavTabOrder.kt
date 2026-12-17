package com.prism.music.data.prefs

/** The folding Search accessory stays last; Home and Library retain access to core content. */
internal object NavTabOrder {
    val defaults get() = listOf(NavTab.HOME, NavTab.EXPLORE, NavTab.PODCASTS, NavTab.LIBRARY, NavTab.SEARCH)
    val required = setOf(NavTab.HOME, NavTab.LIBRARY, NavTab.SEARCH)
    fun canonical(tab: NavTab): NavTab = if (tab == NavTab.RADIO) NavTab.PODCASTS else tab
    val offered get() = NavTab.entries.filterNot { it == NavTab.RADIO }
    fun read(raw: String?): List<NavTab> = raw?.split(',')?.mapNotNull { name ->
        NavTab.entries.firstOrNull { it.name == name }
    }?.takeIf { it.isNotEmpty() }?.let(::normalize) ?: defaults

    fun normalize(tabs: List<NavTab>): List<NavTab> {
        if (tabs == defaults || tabs == listOf(NavTab.HOME)) return tabs
        val primary = tabs.map(::canonical).distinct().filter { it != NavTab.SEARCH }.toMutableList()
        if (NavTab.HOME !in primary) primary.add(0, NavTab.HOME)
        if (NavTab.LIBRARY !in primary) primary.add(primary.indexOf(NavTab.HOME) + 1, NavTab.LIBRARY)
        while (primary.size >= NavTab.MAX) primary.removeAt(primary.indexOfLast { it !in required })
        return primary + NavTab.SEARCH
    }
}
