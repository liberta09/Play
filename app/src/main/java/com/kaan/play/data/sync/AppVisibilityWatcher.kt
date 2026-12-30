package com.kaan.play.data.sync

import android.app.Activity
import android.app.Application
import android.os.Bundle

/** Uygulama öne geldi / arka plana geçti (etkinlik sayımı; ekran dönmesi gibi yeniden oluşturmalar sayılmaz). */
class AppVisibilityWatcher(
    private val onForeground: () -> Unit,
    private val onBackground: () -> Unit,
) : Application.ActivityLifecycleCallbacks {

    private var started = 0
    private var recreating = false

    override fun onActivityStarted(activity: Activity) {
        started++
        if (started == 1 && !recreating) onForeground()
        recreating = false
    }

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
        if (started > 0) return
        recreating = activity.isChangingConfigurations
        if (!recreating) onBackground()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
