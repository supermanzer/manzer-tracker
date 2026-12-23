package com.supermanzer.manzertracker.di

import android.content.Context
import com.supermanzer.manzertracker.data.AppDatabase
import com.supermanzer.manzertracker.data.CoffeeDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

// Room builds these classes, so Hilt cannot use an @Inject constructor and needs to be told how.
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        AppDatabase.getDatabase(context)

    @Provides
    fun provideCoffeeDao(database: AppDatabase): CoffeeDao = database.coffeeDao()
}
