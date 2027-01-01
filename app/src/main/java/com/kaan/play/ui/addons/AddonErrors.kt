package com.kaan.play.ui.addons

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.kaan.play.R
import com.kaan.play.data.addon.AddonException
import com.kaan.play.data.addon.AddonException.Kind

/** Hata türünden yerelleştirilmiş, anlaşılır mesaj. Sunucudan gelen metin ya da URL asla gösterilmez. */
@Composable
fun AddonException.userMessage(): String = userMessage(LocalContext.current)

/** Aynı mesaj, kompozisyon dışından (Toast). */
fun AddonException.userMessage(context: Context): String = when (kind) {
    Kind.InvalidUrl -> context.getString(R.string.addon_error_invalid_url)
    Kind.AlreadyAdded -> context.getString(R.string.addon_error_already_added)
    Kind.UnsupportedKind -> context.getString(R.string.addon_error_unsupported_kind)
    Kind.Network -> context.getString(R.string.addon_error_network)
    Kind.Http -> context.getString(R.string.addon_error_http, detail.orEmpty())
    Kind.TooLarge -> context.getString(R.string.addon_error_too_large)
    Kind.NotJson -> context.getString(R.string.addon_error_not_json)
    Kind.MissingField -> context.getString(R.string.addon_error_missing_field, detail.orEmpty())
    Kind.InvalidField -> context.getString(R.string.addon_error_invalid_field, detail.orEmpty())
    Kind.NoStreamResource -> context.getString(R.string.addon_error_no_stream)
    Kind.UnsupportedTypes -> context.getString(R.string.addon_error_unsupported_types)
    Kind.NoPlugins -> context.getString(R.string.addon_error_no_plugins)
    Kind.PluginFileFailed -> pluginFileFailedMessage(context, detail)
    Kind.KindMismatch -> when (detectedType?.name?.lowercase() ?: detail) {
        "cloudstream" -> context.getString(R.string.addon_error_mismatch_cloudstream)
        "nuvio_repo" -> context.getString(R.string.addon_error_mismatch_nuvio_repo)
        "nuvio_plugin" -> context.getString(R.string.addon_error_mismatch_nuvio_plugin)
        "external_catalog" -> context.getString(R.string.addon_error_mismatch_external_catalog)
        else -> context.getString(R.string.addon_error_unsupported_kind)
    }
}

/**
 * [Kind.PluginFileFailed] ayrıntısı Faz 3'te (CloudStream) "ad::sebepKodu" biçiminde gelebilir
 * (sebep `CsRepository.downloadOne`'da belirlenir); Faz 2 (Nuvio) yalnızca adı gönderir, sebep yok.
 */
private fun pluginFileFailedMessage(context: Context, detail: String?): String {
    val name = detail?.substringBefore("::").orEmpty()
    val code = detail?.substringAfter("::", "").orEmpty()
    val reason = pluginFailReasonText(context, code)
    return if (reason != null) {
        context.getString(R.string.addon_error_plugin_file_reason, name, reason)
    } else {
        context.getString(R.string.addon_error_plugin_file, name)
    }
}

@Composable
internal fun pluginFailReasonText(code: String): String? = pluginFailReasonText(LocalContext.current, code)

private fun pluginFailReasonText(context: Context, code: String): String? = when {
    code.isEmpty() -> null
    code.startsWith("http:") -> context.getString(R.string.cs_fail_reason_http, code.removePrefix("http:"))
    code == "toolarge" -> context.getString(R.string.cs_fail_reason_too_large)
    code == "network" -> context.getString(R.string.cs_fail_reason_network)
    code == "hash" -> context.getString(R.string.cs_fail_reason_hash)
    code == "db" -> context.getString(R.string.cs_fail_reason_db)
    else -> context.getString(R.string.cs_fail_reason_invalid)
}
