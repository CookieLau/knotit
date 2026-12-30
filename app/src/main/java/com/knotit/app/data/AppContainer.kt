package com.knotit.app.data

import android.content.Context
import com.knotit.app.data.local.BackupManager
import com.knotit.app.data.local.KnotDatabase
import com.knotit.app.data.local.PhotoCompressor
import com.knotit.app.data.local.UserPreferencesRepository
import com.knotit.app.data.remote.AuthSyncManager
import com.knotit.app.data.repository.KnotRepository

class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: KnotDatabase = KnotDatabase.create(appContext)

    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(appContext)

    val knotRepository: KnotRepository = KnotRepository(
        database = database,
        preferencesRepository = preferencesRepository
    )

    val photoCompressor: PhotoCompressor = PhotoCompressor(appContext)

    val backupManager: BackupManager = BackupManager(
        context = appContext,
        database = database
    )

    val authSyncManager: AuthSyncManager = AuthSyncManager(
        context = appContext,
        database = database,
        preferencesRepository = preferencesRepository
    )

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun getInstance(context: Context): AppContainer {
            return instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
        }
    }
}
