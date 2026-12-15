package com.aether.aod

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.aodStore by preferencesDataStore(name = "aether_aod")

class AodPreferencesRepository(private val context: Context) {
    private val key = stringPreferencesKey("config")
    val config: Flow<AodConfig> = context.aodStore.data.map { AodConfig.fromJson(it[key]) }
    suspend fun current(): AodConfig = config.first()
    suspend fun save(c: AodConfig) { context.aodStore.edit { it[key] = c.toJson() } }
}
