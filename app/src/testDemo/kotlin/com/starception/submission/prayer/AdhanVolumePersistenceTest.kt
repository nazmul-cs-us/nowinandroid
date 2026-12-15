package com.starception.submission.prayer

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.prayer.model.PrayerNotificationPreferences
import com.starception.submission.prayer.repository.PrayerSettingsRepository
import com.starception.submission.usersettings.UserSettingsStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AdhanVolumePersistenceTest {
    private lateinit var context: Application
    private lateinit var repository: PrayerSettingsRepository
    private lateinit var dao: FakeUserSettingsDao
    private val json = Json { encodeDefaults = true }
    private val initial = PrayerNotificationPreferences(adhanVolume = 61, fajrAdhanVolume = 15,
        dhuhrAdhanVolume = 25, asrAdhanVolume = 35, maghribAdhanVolume = 45, ishaAdhanVolume = 55,
        fajrAdhanEnabled = false, vibrationEnabled = false, silentDuringPrayerMinutes = 13)

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("prayer_settings", 0).edit().clear()
            .putString("notification_preferences_json", json.encodeToString(initial)).commit()
        dao = FakeUserSettingsDao()
        repository = PrayerSettingsRepository(context, UserSettingsStore(dao))
    }

    private fun stored(): PrayerNotificationPreferences = json.decodeFromString(
        context.getSharedPreferences("prayer_settings", 0).getString("notification_preferences_json", null)!!)

    @Test fun savingOnePrayerPreservesEveryOtherPrayerTheMasterAndAllNonVolumeChoices() {
        repository.setAdhanVolumeForPrayer("Fajr", 73)
        assertEquals(initial.copy(fajrAdhanVolume = 73), stored())
        assertEquals(73, repository.notificationPreferencesFlow.value.getAdhanVolumeForPrayer("Fajr"))
    }

    @Test fun eachSavedLevelSurvivesRepositoryRecreationWithoutReplacingAnotherPrayer() {
        val values = linkedMapOf("Fajr" to 13, "Dhuhr" to 27, "Asr" to 0, "Maghrib" to 69, "Isha" to 94)
        values.forEach { (prayer, volume) -> repository.setAdhanVolumeForPrayer(prayer, volume) }
        val reopened = PrayerSettingsRepository(context, UserSettingsStore(dao)).getNotificationPreferencesFromStorage()
        values.forEach { (prayer, value) -> assertEquals(value, reopened.getAdhanVolumeForPrayer(prayer)) }
        assertEquals(61, reopened.adhanVolume)
        assertFalse(reopened.fajrAdhanEnabled)
        assertTrue(reopened.asrAdhanEnabled)
        assertEquals(13, reopened.silentDuringPrayerMinutes)
    }

    @Test fun useDefaultClearsOnlyTheSelectedOverrideAndClampsOnlyExplicitValues() {
        repository.setAdhanVolumeForPrayer("Fajr", null)
        assertEquals(initial.copy(fajrAdhanVolume = null), stored())
        assertEquals(61, stored().getAdhanVolumeForPrayer("Fajr"))
        repository.setAdhanVolumeForPrayer("Asr", -30)
        assertEquals(0, stored().getAdhanVolumeForPrayer("Asr"))
        repository.setAdhanVolumeForPrayer("Isha", 200)
        assertEquals(100, stored().getAdhanVolumeForPrayer("Isha"))
    }

    @Test fun simultaneousPrayerEditsCannotLoseEachOthersOverridesOrBackupValues() = runBlocking {
        val start = CountDownLatch(1)
        val first = thread { start.await(); repeat(20) { repository.setAdhanVolumeForPrayer("Fajr", 10+it) } }
        val second = thread { start.await(); repeat(20) { repository.setAdhanVolumeForPrayer("Dhuhr", 60+it) } }
        start.countDown(); first.join(); second.join()
        assertEquals(29, stored().fajrAdhanVolume)
        assertEquals(79, stored().dhuhrAdhanVolume)
        assertEquals(35, stored().asrAdhanVolume)
        withTimeout(5_000) {
            while (dao.meta[UserSettingsStore.KEY_NOTIFICATION_PREFS_JSON]?.let {
                val backup = json.decodeFromString<PrayerNotificationPreferences>(it)
                backup.fajrAdhanVolume == 29 && backup.dhuhrAdhanVolume == 79
            } != true) delay(10)
        }
    }

    @Test fun anUnknownPrayerDoesNotModifyThePreferences() {
        repository.setAdhanVolumeForPrayer("Sunrise", 100)
        assertEquals(initial, stored())
    }
}
