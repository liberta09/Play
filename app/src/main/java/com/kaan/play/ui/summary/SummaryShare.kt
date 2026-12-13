package com.kaan.play.ui.summary

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.kaan.play.R
import java.io.File

/** Play Özeti kartını mevcut FileProvider (`cacheDir/summary`) ile sistem paylaşım ekranına verir. */
object SummaryShare {

    private fun sendIntent(): Intent = Intent(Intent.ACTION_SEND).setType("image/png")

    /** Paylaşma hedefi yoksa (TV) düğme gizlenir. */
    fun canShare(context: Context): Boolean {
        val pm = context.packageManager
        val tv = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) || !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        if (tv) return false
        return runCatching { pm.queryIntentActivities(sendIntent(), 0).isNotEmpty() }.getOrDefault(false)
    }

    fun share(context: Context, file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val send = sendIntent()
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        val chooser = Intent.createChooser(send, context.getString(R.string.summary_share_chooser))
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}
