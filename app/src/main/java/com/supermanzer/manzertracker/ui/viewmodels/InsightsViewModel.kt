package com.supermanzer.manzertracker.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supermanzer.manzertracker.data.BrewInsights
import com.supermanzer.manzertracker.data.CoffeeRepository
import com.supermanzer.manzertracker.data.buildBrewInsights
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class InsightsViewModel @Inject constructor(repository: CoffeeRepository) : ViewModel() {

    private val selectedBagId = MutableStateFlow<Long?>(null)
    private val selectedRoasterId = MutableStateFlow<Long?>(null)

    // The bag whose details sheet is open, if any. Separate from the chart's selectedBagId.
    private val _detailBagId = MutableStateFlow<Long?>(null)
    val detailBagId: StateFlow<Long?> = _detailBagId.asStateFlow()

    // null until the first database read arrives, so the screen can tell "loading" from "no data".
    val insights: StateFlow<BrewInsights?> = combine(
        repository.allBrews,
        repository.allBags,
        repository.allRoasters,
        selectedBagId,
        selectedRoasterId
    ) { brews, bags, roasters, bagId, roasterId ->
        buildBrewInsights(brews, bags, roasters, bagId, roasterId, Instant.now())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun selectBag(bagId: Long) {
        selectedBagId.value = bagId
    }

    fun selectRoaster(roasterId: Long) {
        selectedRoasterId.value = roasterId
    }

    fun showBagDetail(bagId: Long) {
        _detailBagId.value = bagId
    }

    fun dismissBagDetail() {
        _detailBagId.value = null
    }
}
