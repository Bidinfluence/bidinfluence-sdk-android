# Privacy, consent, and AAID

This note describes the direct Android SDK (`liteNoVideo` and `fullVideo`). It does not cover AppLovin, LevelPlay, Flutter, Unity, or iOS.

## Fields

| Field | Meaning |
| --- | --- |
| `gdpr` | Applicability only. `1` applies, `0` does not, omitted / null means **unknown**. Unknown is not `0`. |
| `hasUserConsent` | Explicit integrator signal. `true` grant, `false` denial, null **unknown**. Not inferred from a TC string. |
| `gdprConsent` | Raw IAB TC string. A non-empty string is not a boolean grant. |
| `coppa` | `true` blocks AAID. Null is unknown, not `false`. |
| `doNotSell` | Explicit do-not-sell / do-not-share flag. `true` blocks AAID. It is **not** turned into an IAB US Privacy string. |
| `usPrivacy` | The actual `IABUSPrivacy_String`, or an explicit string from `SDKConfig`. |

`hasAdsConsent()` is true only for an explicit `hasUserConsent=true` that is not blocked by COPPA or do-not-sell. That still does not authorize AAID when GDPR applies. `hasAnalyticsConsent()` stays false: this SDK has no separate analytics-consent source and does not copy it from advertising consent. `isConsentRequired()` is true only when resolved applicability is `1` and explicit consent is not `true`.

## Where CMP data is read

Automatic values come from the default SharedPreferences file `{applicationId}_preferences`:

- `IABTCF_TCString`
- `IABTCF_gdprApplies` (integer `0` or `1`)
- `IABTCF_AddtlConsent`
- `IABGPP_HDR_GppString`
- `IABUSPrivacy_String`

Missing, empty, and wrong-type values stay unknown. Deleting a key drops the previous automatic value. The SDK does not copy those keys into a private `ConsentManager` file and does not write a synthetic TC string.

GPP and Additional Consent are read for diagnostics (present / absent). They are not added as new HTTP parameters because this repository does not confirm a wire name for them. `us_privacy` is sent when a real string exists. Native requests also keep the existing `ccpa` alias of that same string.

## Source priority

For each field, independently:

1. Explicit `SDKConfig` value, including `false` and `0`.
2. Current CMP value.
3. Unknown.

Pass `null` to the builder method (`gdpr(null)`, `gdprConsent(null)`, `usPrivacy(null)`, `hasUserConsent(null)`, `coppa(null)`, `doNotSell(null)`) to return that field to automatic mode.

A manually pinned `gdprConsent(...)` is not refreshed from CMP. The integrator owns updates to that string. Call `setConfig(...)` with a new config, or clear the override with `null`, after the CMP changes.

`setConfig(...)` applies on the next request. Re-initialize is not required and an ad already on screen is not torn down.

## AAID

One policy gates every SDK-controlled image, native, video, rewarded, and outstream request.

AAID is fetched and sent only when all of the following hold:

- `coppa` is not true
- `doNotSell` is not true
- `hasUserConsent` is explicitly true
- `gdpr` is explicitly `0` (not applicable), from config or CMP, and CMP `IABTCF_gdprApplies` is not `1`

Otherwise the result is DENIED or UNKNOWN. UNKNOWN is not permission: `AdvertisingIdClient` is not called and `ifa` is omitted. There is no fallback to Android ID, a fingerprint, or a generated UUID.

When GDPR applies (`gdpr=1`), AAID stays blocked even if `hasUserConsent` is true. This SDK does not include a TCF vendor/purpose decoder and does not have a confirmed Bidinfluence vendor id, so a TC string cannot be treated as a grant.

Limit-ad-tracking, an empty id, the all-zero id, or an `AdvertisingIdClient` error also omit `ifa`. `dnt=1` in those cases. `dnt` is not a substitute for `gdpr` or consent.

If consent is revoked while `AdvertisingIdClient` is in flight, the returned id is discarded. The next request does not reuse the previous id.

`prepareOutboundUrl()` runs on the transport thread after the request is queued and before the socket opens. It rewrites `gdpr`, `gdpr_consent`, `us_privacy`, `ccpa`, `coppa`, `dnt`, and `ifa` from the latest resolved privacy state. A manual `SDKConfig` override stays in that state and is not replaced by a newer CMP value. A stale `ifa` is kept only when those privacy fields are unchanged and AAID is still allowed.

There is no SDK stats/telemetry client in this repository. Ad requests are the SDK-controlled calls that carry `ifa`. Third-party VAST tracking URLs and WebView creatives are not rewritten.

## Examples

Automatic CMP reading:

```java
SDKConfig config = new SDKConfig.Builder(context)
        .enableLogging(false)
        .build();
BidinfluenceSDK.initialize(context, config);
```

Explicit refusal while GDPR still applies:

```java
SDKConfig config = new SDKConfig.Builder(context)
        .gdpr(1)
        .gdprConsent(actualTcString)
        .hasUserConsent(false)
        .coppa(false)
        .enableLogging(false)
        .build();
```

`gdpr` stays `1`. The TC string is forwarded unchanged when present. `ifa` is absent.

Child-directed:

```java
new SDKConfig.Builder(context).coppa(true).build();
```

Update during the session:

```java
BidinfluenceSDK sdk = /* existing instance */;
sdk.setConfig(new SDKConfig.Builder(context)
        .gdpr(1)
        .hasUserConsent(false)
        .build());
```

## Logging

Production logging defaults to off. `enableLogging(true)` turns on redacted diagnostics: field present or absent, signal source, known versus unknown GDPR, and the AAID block reason. Full AAID, `user_id`, TC, Additional Consent, GPP, US Privacy, and URLs that failed to parse are not logged.

## Migration

Reading the CMP automatically is not the same as permission to send the advertising id.

- `hasUserConsent=null` blocks AAID. The SDK does not infer a grant from a TC string or from the mere presence of CMP keys.
- `gdpr=1` blocks AAID in this implementation, including when `hasUserConsent` is explicitly true. There is no TCF purpose check and no confirmed vendor id, so applicability stays unresolved for the identifier.
- `SDKConfig.gdpr(0)` does not override CMP `IABTCF_gdprApplies=1` for AAID. The more restrictive signal wins. The HTTP `gdpr` value can still be the explicit `0`; `ifa` is still omitted.
- This is a conservative SDK policy, not a statement that every integration was previously non-compliant or that the backend will fill the same inventory.
- Requests that used to include AAID with no privacy configuration, or under GDPR applicability, will now omit it. That can reduce personalized demand and monetization until an integrator sets an explicit allowed state (`hasUserConsent(true)` and applicability `0` from both config and CMP).
- GPP (`IABGPP_HDR_GppString`) and Additional Consent (`IABTCF_AddtlConsent`) are read only. They are not added to ad requests, so end-to-end support for those signals is not finished.

Older integrations that sent AAID with no privacy configuration no longer do. To send AAID, set an explicit `hasUserConsent(true)`, set `gdpr(0)` only when CMP does not say GDPR applies, and do not set COPPA or do-not-sell. That is not a claim of full regulatory compliance, and this SDK does not assert that the backend serves a non-personalized ad when `ifa` is missing.

## Not confirmed here

- Bidinfluence TCF vendor id and the purpose set required before AAID can be ALLOWED under `gdpr=1`
- A wire name for GPP or Additional Consent
- Server handling of a missing `ifa` or unknown `gdpr`
