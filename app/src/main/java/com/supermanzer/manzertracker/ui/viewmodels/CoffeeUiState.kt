package com.supermanzer.manzertracker.ui.viewmodels

import java.io.Serializable

enum class CoffeeFormType {
    NONE, BREW, ROASTER, BAG, BREW_DETAIL, EDIT_BREW, EDIT_BAG, EDIT_ROASTER, BAG_DETAIL, ROASTER_DETAIL
}

enum class CoffeeTab {
    BREWS, BAGS, ROASTERS
}

// Everything about "what is the Coffee screen showing", as one immutable snapshot.
// Serializable so SavedStateHandle can put it in the saved instance state Bundle.
data class CoffeeUiState(
    val selectedTab: CoffeeTab = CoffeeTab.BREWS,
    val activeForm: CoffeeFormType = CoffeeFormType.NONE,
    // The brew, bag or roaster being shown or edited; activeForm says which of the three it is.
    // An ID rather than the entity, so the screen always draws the current database row.
    val selectedId: Long? = null,
    val confirmingDelete: Boolean = false
) : Serializable
