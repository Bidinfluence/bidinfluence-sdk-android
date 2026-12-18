package com.bidinfluence.diagnostics

import android.content.Context
import android.util.Log

/**
 * Self-check for the Variant 3 PoC: classpath clashes, privacy coverage, edge-to-edge, and R8.
 */
class SdkDoctorV2(
    private val context: Context,
) {
    fun run(): DoctorReport {
        val findings = listOf(
            classpath(),
            privacy(),
            edgeToEdge(),
            r8(),
        )
        val report = DoctorReport(findings)
        report.format().lineSequence().forEach { Log.i(TAG, it) }
        return report
    }

    private fun classpath(): DoctorFinding {
        val prebid = present("org.prebid.mobile.PrebidMobile")
        val media3 = present("androidx.media3.exoplayer.ExoPlayer")
        val bidinfluenceOmid = present("com.iab.omid.library.bidinfluence.Omid")
        val prebidOmid = present("com.iab.omid.library.prebid.Omid")
        return when {
            bidinfluenceOmid && prebidOmid -> DoctorFinding(
                Severity.ERROR,
                "Double OMID namespace",
                "Prebid already ships com.iab.omid.library.prebid and bidinfluence-omsdk looks for " +
                    "com.iab.omid.library.bidinfluence. Keep one partner build or the JS session script will clash.",
            )
            prebid && media3 -> DoctorFinding(
                Severity.WARN,
                "Prebid 3.4.1 and Media3 are both on the classpath",
                "Prebid Mobile 3.4.1 brings its own Media3. fullVideo pins media3 1.4.1. " +
                    "Force a single media3 version before release or ExoPlayer can crash at runtime.",
            )
            else -> DoctorFinding(
                Severity.OK,
                "Classpath: prebid=$prebid media3=$media3 bidinfluenceOmid=$bidinfluenceOmid",
                "No duplicate OMID namespace detected. OM SDK stays a no-op until the certified AAR is added.",
            )
        }
    }

    private fun privacy(): DoctorFinding {
        val provider = PrivacySignalsProvider.create(context)
        return if (provider.hasActiveConsent()) {
            DoctorFinding(
                Severity.OK,
                "Privacy signal present",
                "TCF, GPP, or US Privacy is in the default preferences. Pass toOpenRtbPayload() into the auction.",
            )
        } else {
            DoctorFinding(
                Severity.WARN,
                "No consent string",
                "IABTCF_TCString, IABGPP_HDR_GppString, and IABUSPrivacy_String are empty. " +
                    "Demand will treat the user as unknown and eCPM usually drops. Initialize a CMP before the first auction.",
            )
        }
    }

    private fun edgeToEdge(): DoctorFinding {
        val target = context.applicationInfo.targetSdkVersion
        return if (target >= 35) {
            DoctorFinding(
                Severity.WARN,
                "targetSdk $target uses edge-to-edge",
                "Close, skip, and mute buttons must be offset with WindowInsetsCompat " +
                    "(systemBars + displayCutout). registerFriendlyObstructions() does this for the PoC overlay.",
            )
        } else {
            DoctorFinding(
                Severity.OK,
                "targetSdk $target",
                "Below 35. Still apply WindowInsetsCompat before raising targetSdk to 35 or 36.",
            )
        }
    }

    private fun r8(): DoctorFinding {
        return try {
            val type = Class.forName(BRIDGE)
            val kept = type.constructors.any { it.parameterCount == 5 }
            if (kept) {
                DoctorFinding(
                    Severity.OK,
                    "Prebid bridge constructor is reachable",
                    "BidinfluencePrebidBannerEventHandler still has its 5-arg constructor after this build.",
                )
            } else {
                DoctorFinding(
                    Severity.ERROR,
                    "Prebid bridge constructor was stripped",
                    "R8 Full Mode removed BidinfluencePrebidBannerEventHandler.<init>. " +
                        "Keep it in bidinfluence-prebid-bridge/consumer-rules.pro.",
                )
            }
        } catch (missing: ClassNotFoundException) {
            DoctorFinding(
                Severity.ERROR,
                "Prebid bridge class is missing",
                "com.bidinfluence.prebid.BidinfluencePrebidBannerEventHandler is not on the classpath. " +
                    "Add bidinfluence-prebid-bridge and the consumer ProGuard keep rule.",
            )
        }
    }

    private fun present(className: String): Boolean = try {
        Class.forName(className)
        true
    } catch (_: ClassNotFoundException) {
        false
    }

    companion object {
        const val TAG = "SdkDoctorV2"
        private const val BRIDGE = "com.bidinfluence.prebid.BidinfluencePrebidBannerEventHandler"
    }
}

enum class Severity { OK, WARN, ERROR }

data class DoctorFinding(
    val severity: Severity,
    val title: String,
    val instruction: String,
)

data class DoctorReport(
    val findings: List<DoctorFinding>,
) {
    fun format(): String = buildString {
        appendLine("SDK Doctor 2.0")
        findings.forEach { finding ->
            append(finding.severity.name)
            append(" | ")
            append(finding.title)
            append(" | ")
            appendLine(finding.instruction)
        }
    }.trimEnd()
}
