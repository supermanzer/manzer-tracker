package com.supermanzer.manzertracker.data

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

// The only way ViewModels reach coffee data. It holds no state, so it does not need to be a singleton.
class CoffeeRepository @Inject constructor(private val coffeeDao: CoffeeDao) {

    val allRoasters: Flow<List<Roaster>> = coffeeDao.getAllRoasters()
    val allBags: Flow<List<CoffeeBag>> = coffeeDao.getAllCoffeeBags()
    val allBrews: Flow<List<CoffeeBrew>> = coffeeDao.getAllBrews()

    suspend fun addRoaster(roaster: Roaster) = coffeeDao.insertRoaster(roaster)
    suspend fun updateRoaster(roaster: Roaster) = coffeeDao.updateRoaster(roaster)
    suspend fun deleteRoaster(roaster: Roaster) = coffeeDao.deleteRoaster(roaster)

    suspend fun addBag(bag: CoffeeBag) = coffeeDao.insertCoffeeBag(bag)
    suspend fun updateBag(bag: CoffeeBag) = coffeeDao.updateCoffeeBag(bag)
    suspend fun deleteBag(bag: CoffeeBag) = coffeeDao.deleteCoffeeBag(bag)

    suspend fun addBrew(brew: CoffeeBrew) = coffeeDao.insertBrew(brew)
    suspend fun updateBrew(brew: CoffeeBrew) = coffeeDao.updateBrew(brew)
    suspend fun deleteBrew(brew: CoffeeBrew) = coffeeDao.deleteBrew(brew)
}
