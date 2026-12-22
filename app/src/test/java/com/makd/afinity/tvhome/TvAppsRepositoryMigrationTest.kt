package com.makd.afinity.tvhome

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class TvAppsRepositoryMigrationTest {

    @get:Rule val tempFolder = TemporaryFolder()

    @Test
    fun migratesLegacyPinnedAppsWhenUnset() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("tv_apps", Context.MODE_PRIVATE)
        prefs.edit { clear() }

        val dataStoreFile = File(tempFolder.root, "migrate.preferences_pb")
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { dataStoreFile },
            )
        dataStore.edit {
            it[stringPreferencesKey("tv_launcher_pinned_apps")] =
                "com.example.one, com.example.two, com.example.one"
        }

        val repoScope = TestScope(StandardTestDispatcher(testScheduler))
        TvAppsRepository(context = context, dataStore = dataStore, scope = repoScope)
        // Wait for Dispatchers.IO migration launch to finish
        val deadline = System.currentTimeMillis() + 5_000L
        while (prefs.getString("on_home", null) == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }

        assertEquals("com.example.one,com.example.two", prefs.getString("on_home", null))
        repoScope.advanceUntilIdle()
    }

    @Test
    fun doesNotOverwriteExistingOnHomeSelection() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("tv_apps", Context.MODE_PRIVATE)
        prefs.edit { putString("on_home", "com.existing.app") }

        val dataStoreFile = File(tempFolder.root, "keep.preferences_pb")
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { dataStoreFile },
            )
        dataStore.edit { it[stringPreferencesKey("tv_launcher_pinned_apps")] = "com.legacy.app" }

        val repoScope = TestScope(StandardTestDispatcher(testScheduler))
        TvAppsRepository(context = context, dataStore = dataStore, scope = repoScope)
        Thread.sleep(100)
        repoScope.advanceUntilIdle()

        assertEquals("com.existing.app", prefs.getString("on_home", null))
    }
}
