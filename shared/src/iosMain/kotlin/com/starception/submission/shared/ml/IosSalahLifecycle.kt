package com.starception.submission.shared.ml

import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState.UIApplicationStateActive
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.darwin.NSObjectProtocol

/** One app-wide observer even when the native tab host creates several Compose roots. */
internal object IosSalahLifecycle {
    private var installed = false
    private val observers = mutableListOf<NSObjectProtocol>()
    fun install(factory: (() -> SalahLiveClassifier?)?) {
        ForegroundSalahMonitoring.configure(factory)
        if (!installed) {
            installed = true
            val center = NSNotificationCenter.defaultCenter
            observers += center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue()) {
                ForegroundSalahMonitoring.setAppActive(true)
            }
            observers += center.addObserverForName(UIApplicationWillResignActiveNotification, null, NSOperationQueue.mainQueue()) {
                ForegroundSalahMonitoring.setAppActive(false)
            }
        }
        ForegroundSalahMonitoring.setAppActive(UIApplication.sharedApplication.applicationState == UIApplicationStateActive)
    }
}
