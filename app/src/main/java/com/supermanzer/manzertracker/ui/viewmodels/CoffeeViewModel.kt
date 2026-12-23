package com.supermanzer.manzertracker.ui.viewmodels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supermanzer.manzertracker.data.CoffeeBag
import com.supermanzer.manzertracker.data.CoffeeBrew
import com.supermanzer.manzertracker.data.CoffeeRepository
import com.supermanzer.manzertracker.data.Roaster
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

private const val UI_STATE_KEY = "uiState"

@HiltViewModel
class CoffeeViewModel @Inject constructor(
    private val repository: CoffeeRepository,
    private val savedState: SavedStateHandle
) : ViewModel() {

    val allRoasters: StateFlow<List<Roaster>> = repository.allRoasters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBags: StateFlow<List<CoffeeBag>> = repository.allBags
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBrews: StateFlow<List<CoffeeBrew>> = repository.allBrews
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Held in SavedStateHandle so it survives process death, like the form fields' rememberSaveable.
    // If only the fields survived, an old draft would resurface the next time that form was opened.
    val uiState: StateFlow<CoffeeUiState> = savedState.getStateFlow(UI_STATE_KEY, CoffeeUiState())

    fun selectTab(tab: CoffeeTab) {
        updateState { it.copy(selectedTab = tab) }
    }

    fun showNewItemForm() {
        val form = when (uiState.value.selectedTab) {
            CoffeeTab.BREWS -> CoffeeFormType.BREW
            CoffeeTab.BAGS -> CoffeeFormType.BAG
            CoffeeTab.ROASTERS -> CoffeeFormType.ROASTER
        }
        showSheet(form)
    }

    fun showBrewDetail(brew: CoffeeBrew) = showSheet(CoffeeFormType.BREW_DETAIL, brew.id)

    fun showBagDetail(bag: CoffeeBag) = showSheet(CoffeeFormType.BAG_DETAIL, bag.id)

    fun showRoasterDetail(roaster: Roaster) = showSheet(CoffeeFormType.ROASTER_DETAIL, roaster.id)

    // Swaps a detail sheet for the matching edit form, keeping the same record selected.
    fun editSelected() {
        updateState {
            it.copy(
                activeForm = when (it.activeForm) {
                    CoffeeFormType.BREW_DETAIL -> CoffeeFormType.EDIT_BREW
                    CoffeeFormType.BAG_DETAIL -> CoffeeFormType.EDIT_BAG
                    CoffeeFormType.ROASTER_DETAIL -> CoffeeFormType.EDIT_ROASTER
                    else -> it.activeForm
                }
            )
        }
    }

    fun dismissSheet() = showSheet(CoffeeFormType.NONE)

    fun requestDelete() {
        updateState { it.copy(confirmingDelete = true) }
    }

    fun cancelDelete() {
        updateState { it.copy(confirmingDelete = false) }
    }

    fun confirmDelete() {
        val state = uiState.value
        val id = state.selectedId
        dismissSheet()
        viewModelScope.launch {
            // first() reads the database directly, so this does not depend on the screen collecting.
            when (state.activeForm) {
                CoffeeFormType.BREW_DETAIL ->
                    repository.allBrews.first().find { it.id == id }?.let { repository.deleteBrew(it) }
                CoffeeFormType.BAG_DETAIL ->
                    repository.allBags.first().find { it.id == id }?.let { repository.deleteBag(it) }
                CoffeeFormType.ROASTER_DETAIL ->
                    repository.allRoasters.first().find { it.id == id }?.let { repository.deleteRoaster(it) }
                else -> Unit
            }
        }
    }

    private fun updateState(transform: (CoffeeUiState) -> CoffeeUiState) {
        savedState[UI_STATE_KEY] = transform(uiState.value)
    }

    private fun showSheet(form: CoffeeFormType, id: Long? = null) {
        updateState { it.copy(activeForm = form, selectedId = id, confirmingDelete = false) }
    }

    // Saving always closes the sheet it was made from.
    fun addRoaster(name: String, location: String? = null) {
        dismissSheet()
        viewModelScope.launch {
            repository.addRoaster(Roaster(name = name, location = location))
        }
    }

    fun updateRoaster(roaster: Roaster) {
        dismissSheet()
        viewModelScope.launch {
            repository.updateRoaster(roaster)
        }
    }

    fun addCoffeeBag(
        roasterId: Long,
        name: String,
        origin: String? = null,
        variety: String? = null,
        process: String? = null,
        roastDate: LocalDate? = null,
        region: String? = null
    ) {
        dismissSheet()
        viewModelScope.launch {
            repository.addBag(
                CoffeeBag(
                    roasterId = roasterId,
                    name = name,
                    origin = origin,
                    variety = variety,
                    process = process,
                    roastDate = roastDate,
                    region = region
                )
            )
        }
    }

    fun updateCoffeeBag(bag: CoffeeBag) {
        dismissSheet()
        viewModelScope.launch {
            repository.updateBag(bag)
        }
    }

    fun addBrew(brew: CoffeeBrew) {
        dismissSheet()
        viewModelScope.launch {
            repository.addBrew(brew)
        }
    }

    fun updateBrew(brew: CoffeeBrew) {
        dismissSheet()
        viewModelScope.launch {
            repository.updateBrew(brew)
        }
    }
}
