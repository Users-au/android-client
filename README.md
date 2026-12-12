# Users.au Android Client

Add Users.au sign-in to an Android app using Kotlin. AppAuth uses a browser Custom Tab when available and a system browser otherwise. The SDK provides authorization code exchange with S256 PKCE, token refresh, and a typed Users.au user profile. Your tenant controls the sign-in methods and verification steps.

## Install

Requires Android 6.0 (API 23) or later. Download the Maven ZIP from a [GitHub Release](https://github.com/Users-au/android-client/releases), extract it into `vendor/users-au-maven` next to your app project's `settings.gradle.kts`, and add it to the project's dependency repositories alongside `google()` and `mavenCentral()`.

```kotlin
maven { url = uri("vendor/users-au-maven") }
```

Use the version from the downloaded release in your app's dependencies.

```kotlin
dependencies {
    implementation("au.users:auth-android:0.1.0")
}
```

To build from source, use JDK 17 and Android SDK Platform 35. Publish the SDK to your local Maven cache with the included Gradle wrapper.

```shell
./gradlew :sdk:publishReleasePublicationToMavenLocal
```

Use `mavenLocal()` as the repository when consuming that build. You can also build the AAR with `./gradlew :sdk:assembleRelease`.

## Register the app

Ask your tenant administrator for a **public authorization-code client ID** and register this app's exact callback URL. Use a separate client for each platform. The tenant's web application setup issues a confidential client by default. Users.au operators can provision the public client with the server's Laravel Passport tooling. Use the primary HTTPS URL shown in your tenant settings as the issuer.

For a custom scheme, choose a reverse-domain scheme you control and register the full `au.example.app:/oauth/callback` URL in Users.au. In the app's Gradle file, set AppAuth's manifest placeholder.

```kotlin
android {
    defaultConfig {
        manifestPlaceholders["appAuthRedirectScheme"] = "au.example.app"
    }
}
```

For verified Android App Links, register an exact HTTPS URL such as `https://app.example.au/oauth/callback` and publish the app's package and signing-certificate fingerprint in that host's `/.well-known/assetlinks.json`. Replace AppAuth's default redirect receiver declaration with a host-and-path-specific filter in your app manifest.

```xml
<activity
    android:name="net.openid.appauth.RedirectUriReceiverActivity"
    android:exported="true"
    tools:node="replace">
    <intent-filter android:autoVerify="true">
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data android:scheme="https" android:host="app.example.au" android:path="/oauth/callback" />
    </intent-filter>
</activity>
```

Declare `xmlns:tools="http://schemas.android.com/tools"` on the manifest if needed. [Android App Links](https://developer.android.com/training/app-links) · [AppAuth Android](https://github.com/openid/AppAuth-Android#capturing-the-authorization-redirect)

## Sign in

Register your Activity Result launcher when the Activity is created. Pass the callback from that launcher directly to the SDK. Retain the client while sign-in is in progress and call `close()` when its owner is disposed.

```kotlin
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import au.users.auth.UsersAuClient
import au.users.auth.UsersAuConfiguration
import au.users.auth.UsersAuException
import kotlinx.coroutines.launch

// Inside a ComponentActivity
private val auth by lazy {
    UsersAuClient(this, UsersAuConfiguration(
        issuer = "https://tenant.example.au",
        clientId = "your-public-client-id",
        redirectUri = "au.example.app:/oauth/callback",
    ))
}

private val signIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    lifecycleScope.launch {
        try {
            val tokens = auth.completeSignIn(result.resultCode, result.data)
            val user = auth.userInfo(tokens)
            // Update app session state and store tokens securely if needed.
        } catch (error: UsersAuException) {
            if (error.reason != UsersAuException.Reason.CANCELLED) {
                // Show a sign-in error and let the user retry.
            }
        }
    }
}

// In the sign-in button handler
signIn.launch(auth.signInIntent())
```

Treat `Reason.CANCELLED` as a normal dismissal. If the device has no compatible browser, `signInIntent()` throws `UsersAuException` with `Reason.NO_BROWSER`. Use the pair `(configuration.issuer, user.sub)` to identify an account. Optional profile fields depend on the scopes granted. The default scopes are `openid profile email`. Use the UserInfo result for account identity.

## Renew and sign out

Use app-private storage encrypted with a key from the Android Keystore if you need to keep the app signed in across launches. Call `auth.refresh(tokens)` before expiry and replace the stored token set with the returned value. Refresh one request at a time per session because the server may rotate the refresh token. If the session can no longer be renewed, sign in again.

To sign out, clear the app's tokens and any app session, then open `auth.configuration.browserLogoutUri` in the same system browser used for sign-in to end the Users.au browser session. To offer an explicit account switch, call `auth.signInIntent(forceLogin = true)`.

## Development

Run `./gradlew :sdk:testDebugUnitTest :sdk:assembleRelease`. With a sandbox tenant, verify sign-in, cancellation, loading UserInfo, refreshing tokens, and signing in as a different user after sign-out on an Android device or emulator.

GitHub Actions runs unit tests and Android Lint, then builds the Maven publication for pull requests and pushes to `main`. To publish a version, push a stable tag such as `v0.1.0` on a commit already on `main`. Actions takes the package version from the tag and attaches the Maven ZIP, the AAR, and their SHA-256 checksums to the GitHub Release.

[MIT license](LICENSE)
