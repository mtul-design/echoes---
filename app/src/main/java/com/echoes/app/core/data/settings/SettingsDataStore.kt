package com.echoes.app.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

val Context.echoesSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "echoes_settings",
)
