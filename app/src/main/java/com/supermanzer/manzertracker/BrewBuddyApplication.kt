package com.supermanzer.manzertracker

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

// @HiltAndroidApp generates the app-wide dependency container.
@HiltAndroidApp
class BrewBuddyApplication : Application()
