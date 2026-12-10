/*
 * Copyright 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.core.data.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.ConnectivityManager.NetworkCallback
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.core.content.getSystemService
import androidx.tracing.trace
import com.starception.submission.core.network.Dispatcher
import com.starception.submission.core.network.NiaDispatchers.IO
import com.starception.submission.core.network.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ConnectivityManagerNetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    @param:ApplicationScope appScope: CoroutineScope,
    @param:Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) : NetworkMonitor {
    override val isOnline: SharedFlow<Boolean> = callbackFlow {
        val connectivityManager = context.getSystemService<ConnectivityManager>()
        if (connectivityManager == null) {
            channel.trySend(false)
            channel.close()
            return@callbackFlow
        }

        // Only the default route can serve app traffic. A mobile link may advertise
        // INTERNET without working data, so wait for Android's validation result.
        val defaultNetwork = AtomicReference(connectivityManager.activeNetwork)
        val callback = object : NetworkCallback() {
            override fun onAvailable(network: Network) {
                // The callback announces the new default before activeNetwork or
                // getNetworkCapabilities necessarily reflects it. Await its caps.
                defaultNetwork.set(network)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (network == defaultNetwork.get()) channel.trySend(capabilities.hasValidatedInternet())
            }

            override fun onLost(network: Network) {
                // Losing the old mobile/Wi-Fi route must not mark its replacement offline.
                if (defaultNetwork.compareAndSet(network, null)) {
                    val replacement = connectivityManager.activeNetwork?.takeUnless { it == network }
                    defaultNetwork.set(replacement)
                    channel.trySend(replacement?.let(connectivityManager::getNetworkCapabilities)?.hasValidatedInternet() ?: false)
                }
            }
        }

        val callbackRegistered = try {
            trace("NetworkMonitor.registerNetworkCallback") {
                connectivityManager.registerDefaultNetworkCallback(callback)
            }
            true
        } catch (exception: RuntimeException) {
            // ConnectivityManager enforces a per-UID callback quota shared with
            // libraries such as WorkManager. Exceeding it throws
            // TooManyRequestsException from this coroutine and used to terminate
            // the whole app. Keep reporting a safe, periodically refreshed value
            // until a later subscription can register the callback again.
            Log.e(TAG, "Unable to register network callback; using polling fallback", exception)
            false
        }

        /**
         * Sends the latest connectivity status to the underlying channel.
         */
        channel.trySend(connectivityManager.isCurrentlyConnected())
        // Some OEMs miss a callback or return a stale snapshot during handover.
        // One app-owned reconciliation loop heals this while the flow is observed;
        // it does not ping a server or equate a Wi-Fi association with internet.
        val reconciliation = launch {
            while (isActive) {
                delay(POLL_INTERVAL_MILLIS)
                defaultNetwork.set(connectivityManager.activeNetwork)
                channel.trySend(connectivityManager.isCurrentlyConnected())
            }
        }
        awaitClose {
            reconciliation.cancel()
            if (callbackRegistered) {
                runCatching {
                    connectivityManager.unregisterNetworkCallback(callback)
                }.onFailure { exception ->
                    Log.w(TAG, "Unable to unregister network callback", exception)
                }
            }
        }
    }
        .distinctUntilChanged()
        .conflate()
        .flowOn(ioDispatcher)
        // callbackFlow is cold. Sharing it at application scope guarantees that
        // activity recreation and multiple collectors still use one platform
        // callback rather than consuming ConnectivityManager's per-UID quota.
        .shareIn(
            scope = appScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS, replayExpirationMillis = 0),
            replay = 1,
        )

    private fun ConnectivityManager.isCurrentlyConnected() = activeNetwork
        ?.let(::getNetworkCapabilities)
        ?.hasValidatedInternet() ?: false

    private companion object {
        const val TAG = "NetworkMonitor"
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val POLL_INTERVAL_MILLIS = 5_000L
    }
}

internal fun NetworkCapabilities.hasValidatedInternet(): Boolean =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
