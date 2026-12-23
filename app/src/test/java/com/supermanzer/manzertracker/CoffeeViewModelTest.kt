package com.supermanzer.manzertracker

import androidx.lifecycle.SavedStateHandle
import com.supermanzer.manzertracker.data.CoffeeBag
import com.supermanzer.manzertracker.data.CoffeeBrew
import com.supermanzer.manzertracker.data.CoffeeRepository
import com.supermanzer.manzertracker.data.Roaster
import com.supermanzer.manzertracker.ui.viewmodels.CoffeeFormType
import com.supermanzer.manzertracker.ui.viewmodels.CoffeeTab
import com.supermanzer.manzertracker.ui.viewmodels.CoffeeUiState
import com.supermanzer.manzertracker.ui.viewmodels.CoffeeViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CoffeeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val roaster = Roaster(id = 1, name = "Roaster")
    private val bag = CoffeeBag(id = 2, roasterId = 1, name = "Bag")
    private val brew = CoffeeBrew(id = 3, bagId = 2, method = "V60")

    private val dao = FakeCoffeeDao().apply {
        roasters.value = listOf(roaster)
        bags.value = listOf(bag)
        brews.value = listOf(brew)
    }

    // Lazy, so viewModelScope is first touched after the rule has installed the Main dispatcher.
    private val savedState = SavedStateHandle()
    private val viewModel by lazy { CoffeeViewModel(CoffeeRepository(dao), savedState) }
    private val state get() = viewModel.uiState.value

    @Test
    fun `starts on the brews tab with nothing open`() {
        assertEquals(CoffeeUiState(), state)
    }

    @Test
    fun `new item form follows the selected tab`() {
        val expected = mapOf(
            CoffeeTab.BREWS to CoffeeFormType.BREW,
            CoffeeTab.BAGS to CoffeeFormType.BAG,
            CoffeeTab.ROASTERS to CoffeeFormType.ROASTER
        )
        expected.forEach { (tab, form) ->
            viewModel.selectTab(tab)
            viewModel.showNewItemForm()
            assertEquals(tab, state.selectedTab)
            assertEquals(form, state.activeForm)
            assertEquals(null, state.selectedId)
        }
    }

    @Test
    fun `showing a detail selects the record, and edit keeps it selected`() {
        viewModel.showBrewDetail(brew)
        assertSheet(CoffeeFormType.BREW_DETAIL, 3)
        viewModel.editSelected()
        assertSheet(CoffeeFormType.EDIT_BREW, 3)

        viewModel.showBagDetail(bag)
        assertSheet(CoffeeFormType.BAG_DETAIL, 2)
        viewModel.editSelected()
        assertSheet(CoffeeFormType.EDIT_BAG, 2)

        viewModel.showRoasterDetail(roaster)
        assertSheet(CoffeeFormType.ROASTER_DETAIL, 1)
        viewModel.editSelected()
        assertSheet(CoffeeFormType.EDIT_ROASTER, 1)
    }

    @Test
    fun `dismissing the sheet clears the selection but keeps the tab`() {
        viewModel.selectTab(CoffeeTab.BAGS)
        viewModel.showBagDetail(bag)
        viewModel.dismissSheet()

        assertEquals(CoffeeUiState(selectedTab = CoffeeTab.BAGS), state)
    }

    @Test
    fun `cancelling a delete leaves the detail sheet open and the record in place`() {
        viewModel.showBrewDetail(brew)
        viewModel.requestDelete()
        assertEquals(true, state.confirmingDelete)

        viewModel.cancelDelete()

        assertEquals(false, state.confirmingDelete)
        assertSheet(CoffeeFormType.BREW_DETAIL, 3)
        assertEquals(listOf(brew), dao.brews.value)
    }

    @Test
    fun `confirming a brew delete removes only the brew and closes everything`() {
        val other = brew.copy(id = 30)
        dao.brews.value = listOf(other, brew)
        viewModel.showBrewDetail(brew)
        viewModel.requestDelete()
        viewModel.confirmDelete()

        assertEquals(CoffeeUiState(), state)
        assertEquals(listOf(other), dao.brews.value)
        assertEquals(listOf(bag), dao.bags.value)
        assertEquals(listOf(roaster), dao.roasters.value)
    }

    @Test
    fun `confirming a bag delete removes the selected bag`() {
        val other = bag.copy(id = 20)
        dao.bags.value = listOf(other, bag)
        viewModel.showBagDetail(bag)
        viewModel.requestDelete()
        viewModel.confirmDelete()

        assertEquals(listOf(other), dao.bags.value)
        assertEquals(listOf(roaster), dao.roasters.value)
        assertSheet(CoffeeFormType.NONE, null)
    }

    @Test
    fun `confirming a roaster delete removes the selected roaster`() {
        val other = roaster.copy(id = 10)
        dao.roasters.value = listOf(other, roaster)
        viewModel.showRoasterDetail(roaster)
        viewModel.requestDelete()
        viewModel.confirmDelete()

        assertEquals(listOf(other), dao.roasters.value)
        assertSheet(CoffeeFormType.NONE, null)
    }

    @Test
    fun `adding records stores them and closes the sheet`() {
        viewModel.showNewItemForm()
        viewModel.addBrew(CoffeeBrew(bagId = 2, method = "Drip"))
        assertSheet(CoffeeFormType.NONE, null)

        viewModel.showNewItemForm()
        viewModel.addCoffeeBag(roasterId = 1, name = "Second bag")
        assertSheet(CoffeeFormType.NONE, null)

        viewModel.showNewItemForm()
        viewModel.addRoaster("Second roaster")
        assertSheet(CoffeeFormType.NONE, null)

        assertEquals(2, dao.brews.value.size)
        assertEquals(2, dao.bags.value.size)
        assertEquals(2, dao.roasters.value.size)
    }

    @Test
    fun `updating records stores them and closes the sheet`() {
        viewModel.showBrewDetail(brew)
        viewModel.editSelected()
        viewModel.updateBrew(brew.copy(rating = 5))
        assertSheet(CoffeeFormType.NONE, null)

        viewModel.showBagDetail(bag)
        viewModel.editSelected()
        viewModel.updateCoffeeBag(bag.copy(name = "Renamed bag"))
        assertSheet(CoffeeFormType.NONE, null)

        viewModel.showRoasterDetail(roaster)
        viewModel.editSelected()
        viewModel.updateRoaster(roaster.copy(name = "Renamed roaster"))
        assertSheet(CoffeeFormType.NONE, null)

        assertEquals(5, dao.brews.value.single().rating)
        assertEquals("Renamed bag", dao.bags.value.single().name)
        assertEquals("Renamed roaster", dao.roasters.value.single().name)
    }

    @Test
    fun `a recreated view model restores the open sheet from saved state`() {
        viewModel.selectTab(CoffeeTab.BAGS)
        viewModel.showBagDetail(bag)
        viewModel.editSelected()

        val recreated = CoffeeViewModel(CoffeeRepository(dao), savedState)

        assertEquals(
            CoffeeUiState(CoffeeTab.BAGS, CoffeeFormType.EDIT_BAG, selectedId = 2),
            recreated.uiState.value
        )
    }

    private fun assertSheet(form: CoffeeFormType, id: Long?) {
        assertEquals(form, state.activeForm)
        assertEquals(id, state.selectedId)
    }
}
