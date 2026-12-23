package com.supermanzer.manzertracker

import com.supermanzer.manzertracker.data.CoffeeBag
import com.supermanzer.manzertracker.data.CoffeeBrew
import com.supermanzer.manzertracker.data.CoffeeDao
import com.supermanzer.manzertracker.data.Roaster
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

// In-memory stand-in for the Room DAO. IDs are assigned like autoGenerate; there are no cascades.
class FakeCoffeeDao : CoffeeDao {
    val roasters = MutableStateFlow(emptyList<Roaster>())
    val bags = MutableStateFlow(emptyList<CoffeeBag>())
    val brews = MutableStateFlow(emptyList<CoffeeBrew>())
    private var nextId = 100L

    override suspend fun insertRoaster(roaster: Roaster): Long {
        val row = if (roaster.id == 0L) roaster.copy(id = nextId++) else roaster
        roasters.value += row
        return row.id
    }

    override suspend fun updateRoaster(roaster: Roaster) {
        roasters.value = roasters.value.map { if (it.id == roaster.id) roaster else it }
    }

    override suspend fun deleteRoaster(roaster: Roaster) {
        roasters.value = roasters.value.filterNot { it.id == roaster.id }
    }

    override fun getAllRoasters(): Flow<List<Roaster>> = roasters

    override suspend fun insertCoffeeBag(bag: CoffeeBag): Long {
        val row = if (bag.id == 0L) bag.copy(id = nextId++) else bag
        bags.value += row
        return row.id
    }

    override suspend fun updateCoffeeBag(bag: CoffeeBag) {
        bags.value = bags.value.map { if (it.id == bag.id) bag else it }
    }

    override suspend fun deleteCoffeeBag(bag: CoffeeBag) {
        bags.value = bags.value.filterNot { it.id == bag.id }
    }

    override fun getBagsForRoaster(roasterId: Long): Flow<List<CoffeeBag>> =
        bags.map { all -> all.filter { it.roasterId == roasterId } }

    override fun getAllCoffeeBags(): Flow<List<CoffeeBag>> = bags

    override suspend fun insertBrew(brew: CoffeeBrew): Long {
        val row = if (brew.id == 0L) brew.copy(id = nextId++) else brew
        brews.value += row
        return row.id
    }

    override suspend fun updateBrew(brew: CoffeeBrew) {
        brews.value = brews.value.map { if (it.id == brew.id) brew else it }
    }

    override suspend fun deleteBrew(brew: CoffeeBrew) {
        brews.value = brews.value.filterNot { it.id == brew.id }
    }

    override fun getBrewsForBag(bagId: Long): Flow<List<CoffeeBrew>> =
        brews.map { all -> all.filter { it.bagId == bagId } }

    override fun getAllBrews(): Flow<List<CoffeeBrew>> = brews
}
