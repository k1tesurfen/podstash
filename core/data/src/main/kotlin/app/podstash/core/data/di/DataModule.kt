package app.podstash.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import app.podstash.core.data.db.PodstashDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): PodstashDatabase =
        Room
            .databaseBuilder(context, PodstashDatabase::class.java, PodstashDatabase.NAME)
            .addMigrations(*PodstashDatabase.MIGRATIONS)
            .build()

    @Provides
    @Singleton
    fun settingsStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    @Singleton
    fun clock(): Clock = Clock.systemDefaultZone()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    @dagger.Binds
    abstract fun downloadScheduler(impl: app.podstash.core.data.work.WorkScheduler): app.podstash.core.data.sync.DownloadScheduler
}

@Module
@InstallIn(SingletonComponent::class)
object WorkModule {
    @Provides
    fun workManager(
        @ApplicationContext context: Context,
    ): androidx.work.WorkManager = androidx.work.WorkManager.getInstance(context)
}
