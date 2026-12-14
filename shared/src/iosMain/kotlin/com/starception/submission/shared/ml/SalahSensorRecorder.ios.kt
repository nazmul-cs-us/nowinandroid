/*
 * Copyright 2026 The Android Open Source Project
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

package com.starception.submission.shared.ml

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSDate
import platform.Foundation.NSOperationQueue
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRecursiveLock
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.darwin.NSObjectProtocol

private const val SAMPLE_HZ = 50.0

/**
 * Streams 50Hz sensor windows through CoreMotion's accelerometer and gyroscope,
 * assembling timestamp-paired windows off Main. start/stop belong on Main;
 * sample callbacks run serially on the sensor queue and must not call UIKit.
 * No unsupported background mode is used to keep CoreMotion alive.
 */
@OptIn(ExperimentalForeignApi::class)
actual class SalahSensorRecorder actual constructor() {
    private val motion = CMMotionManager()

    private val queue = NSOperationQueue().apply {
        name = "com.starception.submission.salah-sensors"
        maxConcurrentOperationCount = 1
    }
    private val stateLock = NSRecursiveLock()
    private val windows = SalahSensorWindowBuffer()
    private var active = false
    private var generation = 0L
    private var observer: NSObjectProtocol? = null
    private var previousIdleTimer: Boolean? = null

    actual fun start(sessionId: String, keepScreenAwake: Boolean,
        onInterrupted: (String) -> Unit, onSample: (SalahDataSample) -> Unit): Boolean {
        stop()
        if (!motion.isAccelerometerAvailable() || !motion.isGyroAvailable()) {
            return false
        }
        val wallAnchor = (NSDate().timeIntervalSince1970 * 1000).toLong()
        val sensorAnchor = nowNs()
        stateLock.lock()
        val token: Long
        try { windows.reset(); active = true; generation++; token = generation }
        finally { stateLock.unlock() }
        if (keepScreenAwake) {
            previousIdleTimer = UIApplication.sharedApplication.idleTimerDisabled
            UIApplication.sharedApplication.idleTimerDisabled = true
        }
        fun interrupt(reason: String) {
            NSOperationQueue.mainQueue().addOperationWithBlock {
                stateLock.lock()
                val current = try { active && generation == token } finally { stateLock.unlock() }
                if (current) { stop(); onInterrupted(reason) }
            }
        }
        observer = NSNotificationCenter.defaultCenter.addObserverForName(
            UIApplicationWillResignActiveNotification, `object` = null, queue = NSOperationQueue.mainQueue(),
        ) { interrupt("Paused: keep the app open for live motion detection. iOS can suspend background sensors.") }
        val interval = 1.0 / SAMPLE_HZ
        motion.accelerometerUpdateInterval = interval
        motion.gyroUpdateInterval = interval
        motion.startAccelerometerUpdatesToQueue(queue) { data, error ->
            if (error != null) { interrupt("Motion access unavailable: ${error.localizedDescription}"); return@startAccelerometerUpdatesToQueue }
            val reading = data ?: return@startAccelerometerUpdatesToQueue
            stateLock.lock()
            try {
                if (active && generation == token) reading.acceleration.useContents {
                    windows.addAccelerometer((reading.timestamp * 1e9).toLong(),
                        SalahSensorWindowBuffer.coreMotionAcceleration(x), SalahSensorWindowBuffer.coreMotionAcceleration(y),
                        SalahSensorWindowBuffer.coreMotionAcceleration(z), nowNs())?.let { window ->
                        if (SalahSensorWindowBuffer.isCurrent(window.sensorTimestampNs, nowNs()))
                            onSample(window.asSample(wallAnchor, sensorAnchor, sessionId))
                    }
                }
            } finally { stateLock.unlock() }
        }
        motion.startGyroUpdatesToQueue(queue) { data, error ->
            if (error != null) { interrupt("Motion access unavailable: ${error.localizedDescription}"); return@startGyroUpdatesToQueue }
            val reading = data ?: return@startGyroUpdatesToQueue
            stateLock.lock()
            try {
                if (active && generation == token) reading.rotationRate.useContents {
                    windows.addGyroscope((reading.timestamp * 1e9).toLong(), x.toFloat(), y.toFloat(), z.toFloat(), nowNs())
                        ?.let { window -> if (SalahSensorWindowBuffer.isCurrent(window.sensorTimestampNs, nowNs()))
                            onSample(window.asSample(wallAnchor, sensorAnchor, sessionId)) }
                }
            } finally { stateLock.unlock() }
        }
        return true
    }

    actual fun stop() {
        stateLock.lock()
        try { active = false; generation++; windows.reset() } finally { stateLock.unlock() }
        motion.stopAccelerometerUpdates()
        motion.stopGyroUpdates()
        observer?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }; observer = null
        previousIdleTimer?.let { UIApplication.sharedApplication.idleTimerDisabled = it }; previousIdleTimer = null
    }

    private fun nowNs() = (NSProcessInfo.processInfo.systemUptime * 1e9).toLong()
}
