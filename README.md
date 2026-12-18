# Bidinfluence SDK for Android

A comprehensive Android SDK for displaying various types of ads including image ads, video ads, native ads, and skippable video ads with GDPR/CCPA compliance.

## Features

- **Multiple Ad Types**: Image, Video, Native, and Skippable Video ads
- **Display Modes**: Full-screen and windowed display options (auto-selected by server response, with manual override)
- **Ad Positioning**: Control ad placement (header, footer, sidebar, above/below fold)
- **Consent Management**: Built-in GDPR and CCPA compliance
- **Video flavors**: The **fullVideo** SDK flavor supports VAST video playback and **OpenRTB-like podded response** parsing (pod metadata in SSP JSON + VAST `adm`). This is **not** a full OpenRTB bid-request/auction client — the SDK still uses the legacy `GET` ad tag; see [OpenRTB podded video (internal)](docs/internal/openrtb-2.6-podded-video.md). **liteNoVideo** does not include video dependencies.

## Documentation

- [Custom ad rendering guide](docs/guide.md)
- [Video SDK verification checklist (Android / iOS / Unity)](docs/video-sdk-verification.md)
- [Android TV + interstitial vs rewarded](docs/android-tv-interstitial-rewarded.md) — Leanback/TV fullscreen & remote UX; interstitial Skip schedule; rewarded no-Skip / Back confirm / reward-once rules
- [Privacy, consent, and AAID](docs/privacy-aaid.md) — CMP reading, GDPR vs consent, when the advertising id is omitted

## Quick Start

### 1. Add Dependency

You can consume the SDK as an AAR in several ways — pick the one that matches your workflow.

A) From a Maven repository (preferred when published to a Maven repo)

- If the artifact is published to Maven Central or your Maven repository as an AAR you can add it directly. If you need to force Gradle to treat it as an AAR, append `@aar` to the coordinate.

Kotlin DSL (build.gradle.kts):

```kotlin
repositories {
    google()
    mavenCentral()
}

dependencies {
    // Published Maven artifacts (see sdk/build.gradle.kts):
    implementation("com.bidinfluence:bidinfluence-sdk-full-video:1.0.0@aar")
    // Image/native/banner only — no Media3/IMA:
    // implementation("com.bidinfluence:bidinfluence-sdk-lite-no-video:1.0.0@aar")
}
```

**Artifacts:**

| Artifact | Flavor | Video |
|----------|--------|-------|
| `com.bidinfluence:bidinfluence-sdk-full-video` | `fullVideo` | VAST via Media3, IMA for wrapper tags, OpenRTB-like podded response parsing |
| `com.bidinfluence:bidinfluence-sdk-lite-no-video` | `liteNoVideo` | No video stack — banner/image/native only |

Set `SDKConfig.Builder.videoAdsEnabled(true)` for video when using **full-video**. Default is `false`.

Legacy coordinates (`bidinfluence-sdk`, `bidinfluence-sdk-lite`, `withIma` / `noIma`) are **deprecated** — use the artifact IDs above.

Groovy DSL (build.gradle):

```groovy
repositories {
    google()
    mavenCentral()
}

dependencies {
    implementation 'com.bidinfluence:bidinfluence-sdk-full-video:1.0.0'
}
```

B) Use the prebuilt AAR locally (useful for testing before publishing)

- Build the SDK (`./gradlew :sdk:assembleFullVideoRelease`) and copy `sdk-fullVideo-release.aar` into your app `libs/`.

**Maven vs manual AAR:** When consuming via Maven coordinates, transitive dependencies resolve automatically. When copying a local **fullVideo** AAR manually, the host app must also include required runtime dependencies, for example:

```groovy
implementation 'com.google.ads.interactivemedia.v3:interactivemedia:3.37.0'
implementation 'androidx.media3:media3-common:1.4.1'
implementation 'androidx.media3:media3-exoplayer:1.4.1'
implementation 'androidx.media3:media3-ui:1.4.1'
// Glide, Material, CardView as required by the SDK
```

For **`liteNoVideo`**, no Media3/IMA video stack is included.

Groovy DSL (app/build.gradle):

```groovy
// put sdk-release.aar into app/libs/
repositories {
    flatDir { dirs 'libs' }
}

dependencies {
    implementation(name: 'sdk-fullVideo-release', ext: 'aar')
}
```

Kotlin DSL (app/build.gradle.kts):

```kotlin
repositories {
    flatDir {
        dirs("libs")
    }
}

dependencies {
    implementation(files("libs/sdk-fullVideo-release.aar"))
}
```

C) Include the `sdk` module from this project (if you want to build it as part of your app)

- Add the module to your `settings.gradle` (or `settings.gradle.kts`) and add a project dependency.

settings.gradle (Groovy):

```groovy
include ':app', ':sdk'
```

settings.gradle.kts (Kotlin):

```kotlin
include(":app", ":sdk")
```

app/build.gradle (Groovy):

```groovy
dependencies {
    implementation project(':sdk')
}
```

app/build.gradle.kts (Kotlin):

```kotlin
dependencies {
    implementation(project(":sdk"))
}
```

Notes:
- If you use option B (local AAR) remember to rebuild the SDK (`./gradlew :sdk:assembleFullVideoRelease`) whenever you change SDK code and refresh the AAR in `app/libs/`.
- Option C lets you develop SDK and app together (recommended for iterative development).
- Version source of truth: `version.properties` (`bidinfluence.version`). CI uses tag `v*`, then `version.properties`, then `gradle.properties.example`. Do not commit `gradle.properties`.

### 2. Initialize SDK

```java
import com.bidinfluence.sdk.BidinfluenceSDK;
import com.bidinfluence.sdk.config.SDKConfig;

SDKConfig config = new SDKConfig.Builder(this)
        .enableLogging(true)
        .enableDebugMode(false)
        .videoAdsEnabled(true)
        .userId("YOUR_USER_ID") // optional — sent as user_id for server postbacks
        .defaultAdTimeout(30000)
        .defaultAdPosition("UNKNOWN")
        .build();

BidinfluenceSDK.initialize(this, config);
```

**OpenRTB-like podded video** (full-video flavor only): optional pod behavior via `SDKConfig.Builder`:

```java
import com.bidinfluence.sdk.openrtb.PodDurationValidationMode;
import com.bidinfluence.sdk.video.PodSkipPolicy;

SDKConfig config = new SDKConfig.Builder(this)
        .videoAdsEnabled(true)
        .openRtbPodMetadataEnabled(true)
        .videoPodDurationValidationMode(PodDurationValidationMode.LENIENT)
        .videoPodSkipPolicy(PodSkipPolicy.SKIP_CURRENT_AND_CONTINUE)
        .videoPodContinueOnSlotError(true)
        .videoPodShowCounter(true)
        .build();
```

Automatic App Detection: The SDK automatically detects your app's ID, name, version, language, and user agent from the Android manifest and system.

### 3. Show Your First Ad

```java
import com.bidinfluence.sdk.interfaces.AdCallback;

AdCallback callback = new AdCallback() {
    @Override
    public void onAdLoaded(String placementId) {}

    @Override
    public void onAdFailed(String placementId, int errorCode, String errorMessage) {}
};

// Display mode is determined by server response position
BidinfluenceSDK.showImageAd("20212", callback);
```

## Ad Types

### Image Ads

```java
BidinfluenceSDK.showImageAd("20212", callback);

// Or get a View to embed in your layout
View imageView = BidinfluenceSDK.getImageAdView("19481", callback);
```

### Video Ads

```java
// Generic video (from bid URL)
BidinfluenceSDK.showVideoAd("20213", callback);

// Non-rewarded interstitial video
BidinfluenceSDK.showInterstitialVideoAd("20213", callback);

// Rewarded — onUserRewarded only after full video/pod completion
BidinfluenceSDK.showRewardedVideoAd("20213", callback);

// Embeddable video view
View videoView = BidinfluenceSDK.getVideoAdView("20213", callback);

// In-feed / outstream video
View outstreamView = BidinfluenceSDK.getOutstreamVideoAdView("20213", callback);

// Deprecated test-helper style (no custom CTA overload)
BidinfluenceSDK.showSkippableVideoAd("20213", callback);
```

### Video callbacks (`AdCallback`)

Legacy single-video callbacks fire for the whole session. Indexed callbacks fire per pod slot. OpenRTB pod callbacks fire only for OpenRTB-enriched plans (`plan.isOpenRtbPodded()`).

| Callback | When |
|----------|------|
| `onVideoAdStarted(placementId)` | Playback started (once per session) |
| `onVideoAdCompleted` / `onVideoAdSkipped` | Whole session complete / skip |
| `onVideoAdSkippable` | IMA skippable state |
| `onEndCardShown` | Companion preview shown |
| `onUserRewarded` | Rewarded only — full video/pod complete; never on skip/close/error |
| `onVideoAdStarted(…, adIndex, totalAds, adId)` | Per slot |
| `onVideoPodStarted` / `onVideoPodSlot*` / `onVideoPodCompleted` | OpenRTB-enriched pods only |

Interstitial video never calls `onUserRewarded`. Rewarded pod must complete all slots without skip to reward.

**Interstitial Skip:** when VAST omits `skipoffset`, Skip arms after **15s**; `0`/`00:00:00` → immediate; otherwise VAST time/percent. Rewarded never shows Skip.

**Android TV:** Leanback devices open video dialogs fullscreen by default (`FullscreenPolicy.AUTO`). Override with:

```java
BidinfluenceSDK.setVideoFullscreenPolicy(VideoUiDefaults.FullscreenPolicy.AUTO);
// BidinfluenceSDK.setVideoFullscreenPolicy(VideoUiDefaults.FullscreenPolicy.FORCE_WINDOWED); // QA
```

Full rules (TV remote, interstitial vs rewarded, stall timeout): [docs/android-tv-interstitial-rewarded.md](docs/android-tv-interstitial-rewarded.md).

### Native Ads

```java
BidinfluenceSDK.showNativeAd("20214", callback);

// Or get a View to embed
View nativeView = BidinfluenceSDK.getNativeAdView("20214", callback);
```

## Ad Positioning

The SDK supports automatic ad positioning based on server response, with manual override capability:

### Response-Based Positioning (Automatic)

Ads are automatically positioned based on the `position` field in the server response:

```java
BidinfluenceSDK.showImageAd("20212", callback);
BidinfluenceSDK.showVideoAd("20213", callback);
BidinfluenceSDK.showNativeAd("20214", callback);
```

Response Position Values:
- `0` - Unknown (natural display)
- `1` - Above the fold (top portion of screen)
- `2` - Maybe depending on screen size (smart positioning)
- `3` - Below the fold (bottom portion of screen)
- `4` - Header (top of screen)
- `5` - Footer (bottom of screen)
- `6` - Sidebar (left/right side)
- `7` - Full screen

### Manual Override (Optional)

You can manually override the response position:

```java
import com.bidinfluence.sdk.models.enums.AdPosition;

BidinfluenceSDK.setAdPosition(AdPosition.HEADER);
BidinfluenceSDK.setAdPosition(AdPosition.FOOTER);
BidinfluenceSDK.setAdPosition(AdPosition.SIDEBAR);
BidinfluenceSDK.setAdPosition(AdPosition.ABOVE_THE_FOLD);
BidinfluenceSDK.setAdPosition(AdPosition.BELOW_THE_FOLD);
BidinfluenceSDK.setAdPosition(AdPosition.UNKNOWN);

BidinfluenceSDK.showImageAd("20212", callback);
```

### Smart Positioning (Position 2)

When the response indicates position `2` (maybe depending on screen size):
- **Portrait mode**: Center positioning
- **Landscape mode**: Right side positioning

### Get Current Position

```java
import com.bidinfluence.sdk.models.enums.AdPosition;

AdPosition effectivePosition = BidinfluenceSDK.getEffectiveAdPosition();
AdPosition manualPosition = BidinfluenceSDK.getCurrentAdPosition();
AdPosition responsePosition = BidinfluenceSDK.getResponseAdPosition();
```

## Consent Management

### Basic Consent Handling

```java
import com.bidinfluence.sdk.interfaces.ConsentCallback;

BidinfluenceSDK.requestConsentInfoUpdate(new ConsentCallback() {
    @Override
    public void onConsentInfoUpdated() {
        if (BidinfluenceSDK.isConsentRequired()) {
            // Within this callback, `this` is a ConsentCallback
            BidinfluenceSDK.showConsentForm(this);
        } else {
            showAds();
        }
    }

    @Override
    public void onConsentGranted() {
        showAds();
    }

    @Override
    public void onConsentDenied() {
        showAlternativeContent();
    }
});
```

## Override SDK rendering

`AdCallback` exposes `onAdRenderOverride` which receives the ADM payload, resolved ad position, and the SDK render type. Return `true` to prevent the SDK from showing its default dialogs/views and handle rendering yourself:

```kotlin
val callback = object : AdCallback {
    override fun onAdRenderOverride(context: AdRenderContext): Boolean {
        if (context.renderType == AdRenderType.NATIVE) {
            renderMyNativeCard(context.adm, context.position)
            return true
        }
        return false
    }
}
```

### Check Consent Status

```java
boolean isRequired = BidinfluenceSDK.isConsentRequired();
boolean hasAdsConsent = BidinfluenceSDK.hasAdsConsent();
boolean hasAnalyticsConsent = BidinfluenceSDK.hasAnalyticsConsent();
String summary = BidinfluenceSDK.getConsentStatusSummary();
```

### Debug Mode

```java
BidinfluenceSDK.enableConsentDebugMode("your_test_device_id");
BidinfluenceSDK.resetConsent();
```

## Customization

### Video player provider (IMA path)

```java
SDKConfig.Builder()
    .videoPlayerProvider(context -> new VideoView(context))
    .videoAdsEnabled(true)
    .build();
```

Used by `IMAPlayerHandler` when a custom surface is needed. Inline MediaFile playback uses Media3 (`Media3VideoAdPlayer`).

### Native Ad Styling

```java
import com.bidinfluence.sdk.view.NativeAdView;

NativeAdView nativeAdView = new NativeAdView(context);

nativeAdView.setCTAText("Shop Now");

nativeAdView.setCustomStyle(
        Color.WHITE,
        Color.BLACK,
        Color.parseColor("#FF5722")
);

        nativeAdView.setCTAButton("Install Now", Color.BLUE, Color.WHITE);
```

## Complete Example

```java
public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        SDKConfig config = new SDKConfig.Builder(this)
                .enableLogging(true)
                .enableDebugMode(false)
                .build();

        BidinfluenceSDK.initialize(this, config);
        setupConsent();
    }

    private void setupConsent() {
        if (!BidinfluenceSDK.isInitialized()) return;

        BidinfluenceSDK.requestConsentInfoUpdate(new ConsentCallback() {
            @Override
            public void onConsentInfoUpdated() {
                if (BidinfluenceSDK.isConsentRequired()) {
                    BidinfluenceSDK.showConsentForm(this);
                } else {
                    showAds();
                }
            }

            @Override
            public void onConsentGranted() {
                showAds();
            }

            @Override
            public void onConsentDenied() {
                showAlternativeContent();
            }
        });
    }

    private void showAds() {
        if (!BidinfluenceSDK.hasAdsConsent()) return;

        AdCallback callback = new AdCallback() {
            @Override public void onAdLoaded(String placementId) {}
            @Override public void onAdFailed(String placementId, int errorCode, String errorMessage) {}
        };

        BidinfluenceSDK.showImageAd("20212", callback);
        BidinfluenceSDK.showVideoAd("20213", callback);
        BidinfluenceSDK.showNativeAd("20214", callback);
    }

    private void showAlternativeContent() {}

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (BidinfluenceSDK.isInitialized()) {
            BidinfluenceSDK.cleanup();
        }
    }
}
```

## Configuration Options

### SDKConfig Builder

```java
SDKConfig config = new SDKConfig.Builder(this)
        .enableLogging(true)
        .enableDebugMode(false)
        .defaultAdTimeout(30000)
        .defaultAdPosition("UNKNOWN")
        .build();
```

Automatic Detection: The SDK automatically detects:
- **App ID**: Package name from manifest
- **App Name**: Application label from manifest
- **App Version**: Version name/code from manifest
- **Language**: Device language setting
- **User Agent**: SDK version + device info

## Ad Position Options

- `UNKNOWN` - No position regulation, natural display
- `ABOVE_THE_FOLD` - Position above the fold
- `DEPEND ON SCREEN SIZE` - Depending on the screen size
- `BELOW_THE_FOLD` - Position below the fold
- `HEADER` - Position at top of screen
- `FOOTER` - Position at bottom of screen
- `SIDEBAR` - Position on side of screen
- `FULL_SCREEN` - Full screen ad

## Callback Methods

### AdCallback Interface

```java
public interface AdCallback {
    void onAdLoading(String placementId);
    void onAdLoaded(String placementId);
    void onAdDisplayed(String placementId);
    void onAdClicked(String placementId);
    void onAdClosed(String placementId);
    void onAdFailed(String placementId, int errorCode, String errorMessage);

    default void onVideoAdStarted(String placementId) {}
    default void onVideoAdCompleted(String placementId) {}
    default void onVideoAdSkipped(String placementId) {}
    default void onVideoAdSkippable(String placementId) {}
    default void onInstallButtonClicked(String placementId, String buttonText) {}
}
```

### ConsentCallback Interface

```java
public interface ConsentCallback {
    void onConsentInfoUpdated();
    void onConsentInfoUpdateFailed(Exception error);
    void onConsentFormShown();
    void onConsentFormError(Exception formError);
    void onConsentGranted();
    void onConsentDenied();
    void onConsentNotRequired();
    void onConsentStatusChanged(boolean hasConsent);
}
```

## Testing

### Test Activities

The SDK includes several test activities for development:

- `SDKTestActivity` - Basic SDK functionality testing
- `ConsentTestActivity` - Consent management testing
- `WindowedAdTestActivity` - Windowed ad positioning testing

### Debug Mode

```java
BidinfluenceSDK.enableConsentDebugMode("test_device_123");

        boolean isReady = BidinfluenceSDK.isInitialized();

import com.bidinfluence.sdk.models.enums.AdPosition;
AdPosition position = BidinfluenceSDK.getCurrentAdPosition();
```

## Error Handling

### Common Error Scenarios

```java
try {
        BidinfluenceSDK.showImageAd("19481", callback);
} catch (IllegalStateException e) {
        // SDK not initialized
        } catch (Exception e) {
        // Unexpected error
        }
```

### Error Codes

- `-1` - General failure
- `-2` - Network error
- `-3` - Parsing error
- `-4` - Invalid placement ID

## Platform Requirements

- **Minimum SDK**: API 24 (Android 7.0)
- **Target/Compile SDK**: API 36
- **Java Version**: 11+
- **Kotlin**: 2.0+

## Permissions

Add these permissions to your `AndroidManifest.xml`:

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
```

## Additional Resources

- **Test Activities**: Use the test activities for development and debugging
- **VAST Support**: Full VAST XML parsing for video ads
- **Native Ad Models**: Complete OpenRTB Native Ads specification support

## Support

For support and questions:
- Check the example code and test activities
- Review the comprehensive logging output
- Ensure proper initialization and consent handling

## License

This SDK is protected under the MIT License. For full license terms, please refer to the LICENSE file included with this distribution.

## Version

This README and examples are updated for Bidinfluence SDK version 1.0.0.

## What's new in 1.0.0 (user-facing)

- First release under Bidinfluence. The public package is `com.bidinfluence.sdk` and the entry point is `BidinfluenceSDK`.
- Maven coordinates are `com.bidinfluence:bidinfluence-sdk-full-video:1.0.0` and `com.bidinfluence:bidinfluence-sdk-lite-no-video:1.0.0`.

## What's new in 1.2.15 (user-facing)

- Video interstitial and rewarded dialogs open on the activity that is currently on screen. They no longer attach to the activity that called `initialize()` if the user has since opened another screen.
- `showInterstitialVideoAd` and `showRewardedVideoAd` stay separate flows: interstitial can show Skip, rewarded never does and rewards only after full completion.

## What's new in 1.2.14 (user-facing)

- The advertising id is fetched and sent only when `hasUserConsent` is explicitly true, GDPR applicability is `0`, CMP does not say GDPR applies, and COPPA / do-not-sell are not set. A TC string is not treated as consent.
- CMP values come from the default IAB preferences. GPP and Additional Consent are read and not sent. `doNotSell` does not synthesize a US Privacy string.
- A queued request refreshes `gdpr`, consent, `us_privacy`, `coppa`, `dnt`, and `ifa` before the connection opens, so a revoked consent cannot send a cached advertising id.
- Logging stays off by default. Diagnostics do not print the advertising id, `user_id`, or consent strings.
- Details: [Privacy, consent, and AAID](docs/privacy-aaid.md).

## What's new in 1.2.13 (user-facing)

- HTTP 204 is a normal no-fill, not a network failure. Ad requests use explicit connect and read timeouts.
- Advertising ID is read off the main thread and skipped when COPPA, missing GDPR consent, or limit-ad-tracking applies.
- Banner and playable WebViews are torn down fully. Full-screen skip/close controls respect system bars and display cutout.
- `liteNoVideo` still has no Media3 or IMA. `fullVideo` keeps those dependencies.

## What's new in 1.2.12 (user-facing)

- **Android TV / Leanback:** video dialogs default to fullscreen (`FullscreenPolicy.AUTO`); D-pad focus on Skip / Close / rewarded confirm; TV detection helpers.
- **Rewarded:** Skip never shown (format policy wins over VAST/IMA); Back shows leave-confirm (leave → no reward); `onUserRewarded` once on full complete only.
- **Interstitial Skip:** unchanged omit policy (**15s** when `skipoffset` absent; `0` → immediate); stall timeout **15s** if playback never starts.
- **Publisher override:** `BidinfluenceSDK.setVideoFullscreenPolicy(...)` (`AUTO` / `FORCE_FULLSCREEN` / `FORCE_WINDOWED`).
- **Docs:** [Android TV + interstitial vs rewarded](docs/android-tv-interstitial-rewarded.md).

## What's new in 1.2.11 (user-facing)

- **Skip UI:** default skip countdown is **15s** only when VAST omits `skipoffset`; if VAST sends e.g. `00:00:05`, that value is used.

## What's new in 1.2.10 (user-facing)

- Skip countdown shown during playback (`Skip in N`).

## What's new in 1.2.9 (user-facing)

- **`autoClose`:** `SDKConfig.Builder.autoClose(boolean)` (default `false`) — after video complete/skip, either auto-dismiss or keep Companion end card / last frame with manual close.
- **VAST Companion end cards:** Static / HTML / IFrame + click/view tracking (priority HTML > IFrame > Static).
- **Defaults:** video position default `FULL_SCREEN`; skip countdown default **15s** when VAST has no `skipoffset`; close (✕) works after skip countdown.

## What's new in 1.2.8 (user-facing)

- **Publisher `userId`:** `SDKConfig.Builder.userId(String)` — sent on video/image/native ad requests as query parameter `user_id` for server-side postbacks. Optional; omit or blank to skip.

## What's new in 1.2.7 (user-facing)

- **OpenRTB-like podded response parsing** (full-video): pod metadata in SSP JSON + VAST `adm` playback (not a full OpenRTB bid client).
- Published artifacts: `com.bidinfluence:bidinfluence-sdk-full-video` and `com.bidinfluence:bidinfluence-sdk-lite-no-video`.
- `SDKConfig.Builder` pod options: duration validation, skip policy, continue-on-slot-error, pod counter.
- Security/release hygiene: secrets removed from git history; use `version.properties` + `gradle.properties.example`.

## What's new in 1.2.6 (user-facing)

- **Inline MP4 VAST:** `VideoAdPlayerFactory` routes InLine `<MediaFile type="video/mp4">` to `Media3VideoAdPlayer` (Media3 ExoPlayer via `VideoSlotPlayer`) — **no Google IMA required** for DoorDash-style creatives. IMA is used only for wrapper VAST / ad tag URLs.
- **Video interstitial end card:** app-store style preview (rounded image, title, rating, Price/FREE, blue CTA). Shown only when VAST contains a companion image; skipped otherwise.
- **Custom skip UI:** top-right countdown (`Skip in N` → `Skip`) with optional masking of native IMA skip during IMA-backed ads.
- **Callbacks:** `onEndCardShown`, `onVideoAdSkippable`.
- **Docs:** English video SDK verification checklist (`docs/video-sdk-verification.md`).

## What's new in 1.2.5 (user-facing)

- Version bump: `version.properties`, BOM, `SDKConfig` default aligned to **1.2.5**.

## What's new in 1.2.4 (user-facing)

- Version bump and release hygiene: `version.properties`, `bom/pom.xml`, and runtime default in `SDKConfig` aligned to **1.2.4**.
- CI publish step aligned with Gradle: use `publishAllPublicationsToDistRepository` (lite + full-video AARs to `build/maven-repo`).

## What's new in 1.2.3 (user-facing)

- Maven: published artifacts `bidinfluence-sdk-full-video` and `bidinfluence-sdk-lite-no-video` (see `sdk/build.gradle.kts`). Local publish output goes to `build/maven-repo/` — **do not commit** build outputs.
- Optional `SDKConfig.Builder.videoPlayerProvider(VideoPlayerProvider)` supplies a fallback view for the IMA video path (wrapper/ad tag). Inline MP4 uses Media3 and does not require a custom `VideoView`.
- Optional `SDKConfig.Builder.videoAdsEnabled(false)` disables VAST/IMA playback; image and native flows are unchanged. Direct AndroidX Media3 dependencies were removed from the SDK module.

## Changes from 1.2.2

- Unified rendering hook: a single API `AdCallback.onAdRenderOverride(AdRenderContext)` lets hosts fully control rendering for ALL ad types (image/HTML ADM, video, native) — return true to take over rendering and skip the SDK default UI.
- Native rendering compatibility: the SDK provides helpers so you can render OpenRTB-style native ads with either the provided banner layout or with your custom layout.
- Banner normalization: creatives returned as ADM are cleaned and rendered to fit device width, while maintaining aspect ratio; banners are shown as static overlays (not scrollable) and anchored to header/footer/sidebar according to the ad position.
- Native banner behavior: for compact banner placements the SDK skips loading very large main images to save bandwidth and memory; it will show title/subtitle and a small icon instead.
- Customization: native banner background color, disclosure icon, image scale behavior and text ellipsizing are configurable via binder helpers.
- Test activity UX: the sample `SDKTestActivity` initializes the SDK with a minimal onCreate; additional controls (placement input, position spinner, width/height) are created after initialization so you can experiment safely.

## User-facing features and how to use them

This section summarizes the APIs and behaviour relevant to SDK integrators. It intentionally excludes repository, build and CI details.

1) Unified render override

- API point: implement `AdCallback` and override `onAdRenderOverride(AdRenderContext context)`.
- Return value: return `true` if you handled rendering and want the SDK to skip its default UI.
- What `AdRenderContext` provides:
    - `getPlacementId()` — placement id string
    - `getAdm()` — sanitized ADM (wrapper like document.write removed when possible)
    - `getPosition()` — `AdPosition` enum (HEADER/FOOTER/SIDEBAR/FULL_SCREEN/UNKNOWN)
    - `getRenderType()` — ad type (IMAGE, VIDEO, NATIVE)
    - `getNativeAd()` — parsed native model (nullable) when SDK was able to parse OpenRTB native

- Recommended approach:
    - If `getNativeAd()` is non-null, render using that typed model (safer and easier).
    - Otherwise use `getAdm()` and load into a `WebView` or reuse the SDK `BannerViewFactory` to create a responsive banner view.

Example (pseudo):

```java
AdCallback cb = new AdCallback() {
    @Override
    public boolean onAdRenderOverride(AdRenderContext ctx) {
        if (ctx.getNativeAd() != null) {
            // render using typed model
            renderMyNative(ctx.getNativeAd());
            return true;
        }
        String adm = ctx.getAdm();
        if (adm != null && !adm.isEmpty()) {
            // render adm in your WebView or use SDK helper
            myWebView.loadData(adm, "text/html", "utf-8");
            return true;
        }
        return false; // let SDK fallback to default rendering
    }
};
```

2) Native ad rendering helpers

- `NativeAdBinder.bind(...)` and `NativeAdBinder.bindToView(...)` — populate simple custom layouts (title, body, cta, icon, main image).
    - Use these when you inflate your own layout and want the SDK to populate it without adopting the SDK's built-in banner view.
- `NativeAdBinder.createBannerView(...)` and `NativeAdBinder.attachBannerToContainer(...)` — convenient helpers to create a compact full-width banner view from a parsed `NativeAd` model. Accepts:
    - widthPx, heightPx: desired pixel size (the SDK will respect reasonable limits for header/footer)
    - backgroundColor: pass a color to change default white background
    - showAdDisclosure: toggle the small ad-info icon shown in the corner
    - main image scale type and text ellipsizing options

Examples (pseudo):

```java
// Bind to an already-inflated host layout
NativeAdBinder.bindToView(nativeAd, context, myRootView, R.id.title, R.id.body, R.id.cta, R.id.icon, R.id.mainImage);

// Attach SDK-provided banner into your container with white bg
NativeAdBinder.attachBannerToContainer(context, nativeAd, container, screenWidthPx, bannerHeightPx, Color.WHITE);

// Create a banner view with custom background
View banner = NativeAdBinder.createBannerView(context, nativeAd, screenWidthPx, bannerHeightPx, Color.parseColor("#FFFFFF"));
container.addView(banner);
```

Notes:
- For non-fullscreen native placements the binder will avoid loading extremely large main images. If the banner height is small it will show icon + title + subtitle instead.
- The binder does not substitute the Android app icon for missing native assets — it uses only assets present in the native response.

3) Banner rendering and sizing

- Use `BannerViewFactory.createBanner(context, adm)` to get a WebView configured for responsive banner rendering.
- The factory injects CSS/JS to normalize sizes, removes common tracking beacons and computes content height so the WebView is sized to the creative.
- Banners are displayed as overlays attached to the Activity root and are static (not scrollable). When placed in HEADER or FOOTER the overlay will be anchored to top/bottom respectively.

4) Placement selection and defaults

- The SDK test UI uses three default placements (for convenience):
    - Image default: 20212
    - Video default: 20213
    - Native default: 20214
- When integrating into your app you can pass any placement id. If a host input field exists (as in the sample test activity) the non-empty value overrides the default.
- Programmatic override: use `BidinfluenceSDK.setAdPosition(AdPosition position)` to set a manual position; an explicit manual position is honored over response position when provided.

5) Showing ads (behavior summary)

- Call the SDK show methods with a placement id and an `AdCallback`:
    - `BidinfluenceSDK.showImageAd(String placementId, AdCallback callback)`
    - `BidinfluenceSDK.showVideoAd(String placementId, AdCallback callback)`
    - `BidinfluenceSDK.showInterstitialVideoAd(String placementId, AdCallback callback)`
    - `BidinfluenceSDK.showRewardedVideoAd(String placementId, AdCallback callback)`
    - `BidinfluenceSDK.getVideoAdView` / `getOutstreamVideoAdView` for embedded video
    - `BidinfluenceSDK.showNativeAd(String placementId, AdCallback callback)`

- If you implement `onAdRenderOverride` in your `AdCallback` and return `true` you are responsible for creating and attaching views and handling click behavior.

6) Test activity notes (SDKTestActivity)

- The sample `SDKTestActivity` keeps `onCreate` minimal and only shows initialization controls initially. After `BidinfluenceSDK.initialize(...)` completes it creates the placement inputs and buttons so you can interactively test placements and positions without rebuilding.
- The activity demonstrates the recommended patterns: placement input override, optional width/height for overlays, and an example `AdCallback` that uses `onAdRenderOverride`.

7) Troubleshooting & tips

- If a banner creative appears cropped or not full-width in your integration, make sure the container you attach it to allows MATCH_PARENT width and no extra outer padding/margin is constraining it.
- For native banners: if you want the full main image to appear, request a larger banner height (>= ~200dp). For small banners the binder will prefer icon + text.
- Prefer rendering parsed `NativeAd` models from `AdRenderContext.getNativeAd()` when available — it's more reliable than trying to parse ADM HTML in-host.

