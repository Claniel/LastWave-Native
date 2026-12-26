package com.lastwave.app.shots

import com.lastwave.app.data.skin.SkinStore
import com.lastwave.app.playback.MusicPlayer
import com.lastwave.app.ui.navigation.AppRouteNavigator
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ShotAccess {
    fun skins(): SkinStore
    fun player(): MusicPlayer
    fun routes(): AppRouteNavigator
}
