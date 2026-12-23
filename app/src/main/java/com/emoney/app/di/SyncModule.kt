package com.emoney.app.di

import com.emoney.app.data.sync.SyncPreferences
import com.emoney.app.data.sync.SyncPreferencesImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {
    @Binds
    @Singleton
    abstract fun bindSyncPreferences(impl: SyncPreferencesImpl): SyncPreferences
}

