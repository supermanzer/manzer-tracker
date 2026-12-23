package com.supermanzer.manzertracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.supermanzer.manzertracker.ui.components.BagDetail
import com.supermanzer.manzertracker.ui.components.BagItem
import com.supermanzer.manzertracker.ui.components.BrewDetail
import com.supermanzer.manzertracker.ui.components.BrewItem
import com.supermanzer.manzertracker.ui.components.RoasterDetail
import com.supermanzer.manzertracker.ui.components.RoasterItem
import com.supermanzer.manzertracker.ui.viewmodels.CoffeeFormType
import com.supermanzer.manzertracker.ui.viewmodels.CoffeeTab
import com.supermanzer.manzertracker.ui.viewmodels.CoffeeViewModel
import com.supermanzer.manzertracker.ui.theme.coffeeGradient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoffeeScreen(viewModel: CoffeeViewModel = hiltViewModel()) {

    val brews by viewModel.allBrews.collectAsState()
    val bags by viewModel.allBags.collectAsState()
    val roasters by viewModel.allRoasters.collectAsState()

    val uiState by viewModel.uiState.collectAsState()
    val selectedTab = uiState.selectedTab
    val activeForm = uiState.activeForm

    // Resolved from the current lists each time, so an edited record is never shown stale.
    val selectedBrew = brews.find { it.id == uiState.selectedId }
    val selectedBag = bags.find { it.id == uiState.selectedId }
    val selectedRoaster = roasters.find { it.id == uiState.selectedId }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val coffeeGradient = coffeeGradient()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(onClick = viewModel::showNewItemForm) {
                Icon(Icons.Default.Add, contentDescription = "Add Item")
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(coffeeGradient)
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = { tabPositions ->
                    if (selectedTab.ordinal < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab.ordinal])
                        )
                    }
                }
            ) {
                CoffeeTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(tab.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                when (selectedTab) {
                    CoffeeTab.BREWS -> {
                        Text(text = "Recent Brews", style = MaterialTheme.typography.headlineMedium)
                        Spacer(modifier = Modifier.height(16.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(brews, key = { it.id }) { brew ->
                                val bag = bags.find { it.id == brew.bagId }
                                val roaster = roasters.find { it.id == bag?.roasterId }
                                BrewItem(
                                    brew = brew,
                                    bag = bag,
                                    roaster = roaster,
                                    onClick = { viewModel.showBrewDetail(brew) }
                                )
                            }
                        }
                    }
                    CoffeeTab.BAGS -> {
                        Text(text = "Coffee Bags", style = MaterialTheme.typography.headlineMedium)
                        Spacer(modifier = Modifier.height(16.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(bags, key = { it.id }) { bag ->
                                val roaster = roasters.find { it.id == bag.roasterId }
                                BagItem(
                                    bag = bag,
                                    roaster = roaster,
                                    onClick = { viewModel.showBagDetail(bag) }
                                )
                            }
                        }
                    }
                    CoffeeTab.ROASTERS -> {
                        Text(text = "Roasters", style = MaterialTheme.typography.headlineMedium)
                        Spacer(modifier = Modifier.height(16.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(roasters, key = { it.id }) { roaster ->
                                RoasterItem(
                                    roaster = roaster,
                                    onClick = { viewModel.showRoasterDetail(roaster) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeForm != CoffeeFormType.NONE) {
            ModalBottomSheet(
                onDismissRequest = viewModel::dismissSheet,
                sheetState = sheetState
            ) {
                // key() keeps a form's saved input from being restored into a different record.
                key(uiState.selectedId) {
                    when (activeForm) {
                        CoffeeFormType.BREW -> CoffeeBrewForm(
                            bags = bags,
                            roasters = roasters,
                            previousBrews = brews,
                            onSave = viewModel::addBrew
                        )
                        CoffeeFormType.EDIT_BREW -> selectedBrew?.let { brew ->
                            CoffeeBrewForm(
                                brew = brew,
                                bags = bags,
                                roasters = roasters,
                                onSave = viewModel::updateBrew
                            )
                        }
                        CoffeeFormType.ROASTER -> RoasterForm(
                            onSave = { name, location ->
                                viewModel.addRoaster(name, location)
                            }
                        )
                        CoffeeFormType.EDIT_ROASTER -> selectedRoaster?.let { roaster ->
                            RoasterForm(
                                roaster = roaster,
                                onSave = { name, location ->
                                    viewModel.updateRoaster(roaster.copy(name = name, location = location))
                                }
                            )
                        }
                        CoffeeFormType.BAG -> CoffeeBagForm(
                            roasters = roasters,
                            onSave = { roasterId, name, origin, variety, process, roastDate, region ->
                                viewModel.addCoffeeBag(roasterId, name, origin, variety, process, roastDate, region)
                            }
                        )
                        CoffeeFormType.EDIT_BAG -> selectedBag?.let { bag ->
                            CoffeeBagForm(
                                bag = bag,
                                roasters = roasters,
                                onSave = { roasterId, name, origin, variety, process, roastDate, region ->
                                    viewModel.updateCoffeeBag(bag.copy(
                                        roasterId = roasterId,
                                        name = name,
                                        origin = origin,
                                        variety = variety,
                                        process = process,
                                        roastDate = roastDate,
                                        region = region
                                    ))
                                }
                            )
                        }
                        CoffeeFormType.BREW_DETAIL -> {
                            selectedBrew?.let { brew ->
                                val bag = bags.find { it.id == brew.bagId }
                                val roaster = roasters.find { it.id == bag?.roasterId }
                                BrewDetail(
                                    brew = brew,
                                    bag = bag,
                                    roaster = roaster,
                                    onEditBrew = viewModel::editSelected,
                                    onDeleteBrew = viewModel::requestDelete
                                )
                            }
                        }
                        CoffeeFormType.BAG_DETAIL -> {
                            selectedBag?.let { bag ->
                                val roaster = roasters.find { it.id == bag.roasterId }
                                BagDetail(
                                    bag = bag,
                                    roaster = roaster,
                                    onEditBag = viewModel::editSelected,
                                    onDeleteBag = viewModel::requestDelete
                                )
                            }
                        }
                        CoffeeFormType.ROASTER_DETAIL -> {
                            selectedRoaster?.let { roaster ->
                                RoasterDetail(
                                    roaster = roaster,
                                    onEditRoaster = viewModel::editSelected,
                                    onDeleteRoaster = viewModel::requestDelete
                                )
                            }
                        }
                        else -> {}
                    }
                }
            }
        }

        if (uiState.confirmingDelete) {
            AlertDialog(
                onDismissRequest = viewModel::cancelDelete,
                title = { Text("Delete Item") },
                text = { Text("Are you sure you want to delete this item? This action cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = viewModel::confirmDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::cancelDelete) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
}
