package com.supermanzer.manzertracker

import com.supermanzer.manzertracker.data.CoffeeRepository
import com.supermanzer.manzertracker.ui.viewmodels.InsightsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class InsightsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `bag detail opens for the requested bag and can be dismissed`() {
        val viewModel = InsightsViewModel(CoffeeRepository(FakeCoffeeDao()))
        assertNull(viewModel.detailBagId.value)

        viewModel.showBagDetail(2)
        assertEquals(2L, viewModel.detailBagId.value)

        viewModel.dismissBagDetail()
        assertNull(viewModel.detailBagId.value)
    }
}
