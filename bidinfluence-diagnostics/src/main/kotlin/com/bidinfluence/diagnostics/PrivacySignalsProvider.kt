package com.bidinfluence.diagnostics

import android.content.Context
import android.preference.PreferenceManager

/**
 * Reads IAB TCF, GPP, and US Privacy values from the default shared preferences.
 * CMP files store [IABTCF_gdprApplies] as either an int or a string; both are accepted.
 */
class PrivacySignalsProvider internal constructor(
    private val values: Map<String, Any?>,
) {
    fun read(): PrivacySignals = PrivacySignals(
        tcString = string(TC_STRING),
        gdprApplies = parseGdprApplies(values[GDPR_APPLIES]),
        gppString = string(GPP_STRING),
        gppSectionIds = parseGppSectionIds(values[GPP_SID]),
        usPrivacy = string(US_PRIVACY),
    )

    fun hasActiveConsent(): Boolean {
        val signals = read()
        return !signals.tcString.isNullOrBlank() ||
            !signals.gppString.isNullOrBlank() ||
            !signals.usPrivacy.isNullOrBlank()
    }

    /** OpenRTB 2.6 fragment for `regs.ext` and `user.ext`. Empty keys are omitted. */
    fun toOpenRtbPayload(): String {
        val signals = read()
        val regs = linkedMapOf<String, Any>()
        val user = linkedMapOf<String, Any>()
        signals.gdprApplies?.let { regs["gdpr"] = it }
        signals.usPrivacy?.let { regs["us_privacy"] = it }
        signals.gppString?.let {
            regs["gpp"] = it
            user["gpp"] = it
        }
        if (signals.gppSectionIds.isNotEmpty()) {
            regs["gpp_sid"] = signals.gppSectionIds
            user["gpp_sid"] = signals.gppSectionIds
        }
        signals.tcString?.let { user["consent"] = it }
        return buildJson(
            mapOf(
                "regs" to mapOf("ext" to regs),
                "user" to mapOf("ext" to user),
            ),
        )
    }

    private fun string(key: String): String? = when (val raw = values[key]) {
        is String -> raw.takeIf { it.isNotBlank() }
        else -> null
    }

    companion object {
        const val TC_STRING = "IABTCF_TCString"
        const val GDPR_APPLIES = "IABTCF_gdprApplies"
        const val GPP_STRING = "IABGPP_HDR_GppString"
        const val GPP_SID = "IABGPP_GppSID"
        const val US_PRIVACY = "IABUSPrivacy_String"

        fun create(context: Context): PrivacySignalsProvider {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            return PrivacySignalsProvider(prefs.all)
        }

        internal fun fromSnapshot(values: Map<String, Any?>): PrivacySignalsProvider =
            PrivacySignalsProvider(values)

        fun parseGdprApplies(raw: Any?): Int? = when (raw) {
            is Int -> raw.takeIf { it == 0 || it == 1 }
            is Long -> raw.toInt().takeIf { it == 0 || it == 1 }
            is String -> raw.trim().toIntOrNull()?.takeIf { it == 0 || it == 1 }
            is Boolean -> if (raw) 1 else 0
            else -> null
        }

        fun parseGppSectionIds(raw: Any?): List<Int> = when (raw) {
            is String -> raw.split('_', ',', ' ').mapNotNull { it.toIntOrNull() }
            is Set<*> -> raw.mapNotNull { it?.toString()?.toIntOrNull() }
            is Int -> listOf(raw)
            else -> emptyList()
        }
    }
}

data class PrivacySignals(
    val tcString: String?,
    val gdprApplies: Int?,
    val gppString: String?,
    val gppSectionIds: List<Int>,
    val usPrivacy: String?,
)

private fun buildJson(value: Any?): String = when (value) {
    null -> "null"
    is String -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    is Number, is Boolean -> value.toString()
    is List<*> -> value.joinToString(prefix = "[", postfix = "]", separator = ",") { buildJson(it) }
    is Map<*, *> -> value.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (key, item) ->
        buildJson(key.toString()) + ":" + buildJson(item)
    }
    else -> buildJson(value.toString())
}
