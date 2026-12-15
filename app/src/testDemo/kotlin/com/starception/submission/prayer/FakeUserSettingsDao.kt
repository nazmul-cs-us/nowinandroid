package com.starception.submission.prayer

import com.starception.submission.usersettings.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.ConcurrentHashMap

internal class FakeUserSettingsDao : UserSettingsDao {
    val meta = ConcurrentHashMap<String, String>()
    private val countries = ConcurrentHashMap<String, PrayerCountrySettingsEntity>()
    private val snapshots = MutableStateFlow<List<PrayerCountrySettingsEntity>>(emptyList())
    override suspend fun upsertCountry(entity: PrayerCountrySettingsEntity) {
        countries[entity.countryCode] = entity
        snapshots.value = countries.values.toList()
    }
    override suspend fun getCountry(code: String) = countries[code]
    override suspend fun getAllCountries() = countries.values.toList()
    override fun observeAll(): Flow<List<PrayerCountrySettingsEntity>> = snapshots
    override suspend fun getMeta(key: String) = meta[key]
    override suspend fun putMeta(entity: SettingsMetaEntity) {
        val value = entity.value
        if (value == null) meta.remove(entity.key) else meta[entity.key] = value
    }
}
