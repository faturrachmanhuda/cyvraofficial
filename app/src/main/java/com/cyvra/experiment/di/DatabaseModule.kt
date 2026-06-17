package com.cyvra.experiment.di

import android.content.Context
import androidx.room.Room
import com.cyvra.experiment.data.local.AppDatabase
import com.cyvra.experiment.data.local.BlockedWebsiteDao
import com.cyvra.experiment.data.local.ProtectedAppDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "cyvra_database"
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    @Singleton
    fun provideProtectedAppDao(database: AppDatabase): ProtectedAppDao {
        return database.protectedAppDao()
    }

    @Provides
    @Singleton
    fun provideBlockedWebsiteDao(database: AppDatabase): BlockedWebsiteDao {
        return database.blockedWebsiteDao()
    }
}
