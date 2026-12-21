package com.kaan.play.ui.addons

import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Play'i açılış ekranından yeniden başlatır (eklenti kodu değiştikten sonra; çalışan sağlayıcı listesine dokunulmaz).
 * Yeni görev açılış etkinliğiyle kurulur, sonra süreç kapanır; Room/DataStore yazımları zaten tamamlanmıştır.
 */
internal fun restartApp(context: Context) {
    val pm = context.packageManager
    val launch = pm.getLaunchIntentForPackage(context.packageName)
        ?: pm.getLeanbackLaunchIntentForPackage(context.packageName)
    val component = launch?.component ?: return
    Log.i("PlayUpdate", "yeniden başlatılıyor")
    context.startActivity(Intent.makeRestartActivityTask(component))
    Runtime.getRuntime().exit(0)
}
