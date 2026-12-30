package com.kaan.play.data.sync

import kotlinx.serialization.Serializable

@Serializable
data class LocalProfileSummary(
    val id: String,
    val name: String,
    val avatar: String = "aurora",
    val isChild: Boolean = false,
    val pinHash: String? = null,
    val isAdmin: Boolean = false,
    val isHidden: Boolean = false,
    val syncCode: String? = null,
    /** Kullanıcının profili oluşturduğu an; 0 = bilinmiyor (1.4.3 ve öncesi ya da kendiliğinden oluşan "Varsayılan"). */
    val createdAt: Long = 0L,
) {
    val hasPin: Boolean get() = !pinHash.isNullOrBlank()
}
