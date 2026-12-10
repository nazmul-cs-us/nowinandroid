package com.starception.submission.core.data.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.shadows.ShadowNetworkCapabilities

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class ConnectivityManagerNetworkMonitorTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private fun connectivity(): ConnectivityManager {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadowOf(manager).apply { clearAllNetworks(); setActiveNetworkInfo(null); setNetworkCallbacksEnabled(false) }
        return manager
    }

    private fun caps(validated: Boolean): NetworkCapabilities {
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).apply {
            addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (validated) addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        return capabilities
    }

    @Test fun validatedDefaultCallbackRecoversEvenBeforeActiveNetworkSnapshotCatchesUp() = runTest {
        val manager = connectivity()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val monitor = ConnectivityManagerNetworkMonitor(context, backgroundScope, dispatcher)
        val values = mutableListOf<Boolean>()
        backgroundScope.launch(dispatcher) { monitor.isOnline.collect(values::add) }
        runCurrent()
        assertFalse(values.last())
        val callback = shadowOf(manager).networkCallbacks.single()
        val wifi = ShadowNetwork.newInstance(42)
        callback.onAvailable(wifi)
        callback.onCapabilitiesChanged(wifi, caps(true))
        runCurrent()
        assertNull(manager.activeNetwork)
        assertTrue(values.last())
    }

    @Test fun oldRouteCapabilitiesAndLossCannotOverwriteTheValidatedWifiReplacement() = runTest {
        val manager = connectivity()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val monitor = ConnectivityManagerNetworkMonitor(context, backgroundScope, dispatcher)
        val values = mutableListOf<Boolean>()
        backgroundScope.launch(dispatcher) { monitor.isOnline.collect(values::add) }
        runCurrent()
        val callback = shadowOf(manager).networkCallbacks.single()
        val old = ShadowNetwork.newInstance(41)
        val wifi = ShadowNetwork.newInstance(42)
        callback.onAvailable(old)
        callback.onAvailable(wifi)
        callback.onCapabilitiesChanged(wifi, caps(true))
        callback.onCapabilitiesChanged(old, caps(false))
        callback.onLost(old)
        runCurrent()
        assertTrue(values.last())
        callback.onLost(wifi)
        runCurrent()
        assertFalse(values.last())
    }

    @Test fun wifiWithoutValidatedInternetRemainsOfflineRatherThanHidingACaptivePortal() = runTest {
        val manager = connectivity()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val monitor = ConnectivityManagerNetworkMonitor(context, backgroundScope, dispatcher)
        val values = mutableListOf<Boolean>()
        backgroundScope.launch(dispatcher) { monitor.isOnline.collect(values::add) }
        runCurrent()
        val callback = shadowOf(manager).networkCallbacks.single()
        val wifi = ShadowNetwork.newInstance(42)
        callback.onAvailable(wifi)
        callback.onCapabilitiesChanged(wifi, caps(false))
        runCurrent()
        assertFalse(values.last())
        callback.onCapabilitiesChanged(wifi, caps(true))
        runCurrent()
        assertTrue(values.last())
    }

    @Test fun snapshotReconciliationHealsAMissedReconnectAndMultipleCollectorsShareOneCallback() = runTest {
        val manager = connectivity()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val monitor = ConnectivityManagerNetworkMonitor(context, backgroundScope, dispatcher)
        val values = mutableListOf<Boolean>()
        val first = backgroundScope.launch(dispatcher) { monitor.isOnline.collect(values::add) }
        val second = backgroundScope.launch(dispatcher) { monitor.isOnline.collect {} }
        runCurrent()
        assertEquals(1, shadowOf(manager).networkCallbacks.size)
        val info = ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED, ConnectivityManager.TYPE_WIFI, 0, true, true)
        shadowOf(manager).setActiveNetworkInfo(info)
        val active = manager.activeNetwork!!
        shadowOf(manager).setNetworkCapabilities(active, caps(true))
        advanceTimeBy(5001)
        runCurrent()
        assertTrue(values.last())
        first.cancel(); second.cancel()
        advanceTimeBy(5001)
        runCurrent()
        assertTrue(shadowOf(manager).networkCallbacks.isEmpty())
    }
}
