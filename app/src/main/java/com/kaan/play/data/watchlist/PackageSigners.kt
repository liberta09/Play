package com.kaan.play.data.watchlist

import android.content.pm.PackageManager
import android.os.Build

/** Bir paketin şu anki imza sertifikalarının SHA-256'ları (küçük harf onaltılık); okunamazsa null. */
internal object PackageSigners {

    @Suppress("DEPRECATION")
    fun digests(pm: PackageManager, packageName: String): List<String>? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return null
            info.apkContentsSigners
        } else {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return null
        return signatures.map { WatchedShareRules.sha256Hex(it.toByteArray()) }
    }
}
