package com.byteman.kino.model

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PrefsOption<T>(
    private val key: Preferences.Key<T>,
    var default: T,
    private val dataStore: DataStore<Preferences>,
) {
    fun get(): Flow<T> = dataStore.data.map { it[key] ?: default }

    suspend fun set(value: T) {
        dataStore.edit { preferences -> preferences[key] = value }
    }
}

fun DataStore<Preferences>.intPrefsOption(
    key: String,
    default: Int,
) = PrefsOption(intPreferencesKey(key), default, this)

fun DataStore<Preferences>.boolPrefsOption(
    key: String,
    default: Boolean,
) = PrefsOption(booleanPreferencesKey(key), default, this)

fun DataStore<Preferences>.floatPrefsOption(
    key: String,
    default: Float,
) = PrefsOption(floatPreferencesKey(key), default, this)

fun DataStore<Preferences>.stringPrefsOption(
    key: String,
    default: String,
) = PrefsOption(stringPreferencesKey(key), default, this)

// fun DataStore<Preferences>.stringSetOption(key: String, default: Set<String>)  =
//    PrefsOption(stringSetPreferencesKey(key),  default, this)
