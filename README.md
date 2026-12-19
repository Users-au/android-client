<div align="center">

# Users.au Android SDK

**Hosted sign-in for Kotlin apps.**

[Install](#install) · [Register the app](#register-the-app) · [Sign in](#sign-in) · [Preview](#usersau-in-action) · [English docs](https://docs.users.au/integrations/android-client) · [简体中文](https://docs.users.au/zh/integrations/android-client)

[![CI](https://img.shields.io/github/actions/workflow/status/Users-au/android-client/ci.yml?branch=main&style=flat-square)](https://github.com/Users-au/android-client/actions/workflows/ci.yml) [![MIT license](https://img.shields.io/badge/license-MIT-blue?style=flat-square)](LICENSE)

</div>

The SDK opens a browser Custom Tab when available and returns to your app when sign-in finishes.
Use Gradle to add the SDK to an Android 6.0 or later app.

| OAuth 2.0 with PKCE | Session renewal | User profiles |
| --- | --- | --- |
| S256 authorization code flow for public clients. | Refresh tokens when your app needs a new access token. | Read typed identity claims from UserInfo. |

> [!IMPORTANT]
> Use a public authorization-code client with the exact callback registered for your app.

## Install

### Build from source

Clone this repository and use JDK 17 with Android SDK Platform 35. Publish the SDK to your local Maven cache with the included Gradle wrapper.

```sh
./gradlew :sdk:publishReleasePublicationToMavenLocal
```

Add `mavenLocal()`, `google()` and `mavenCentral()` to your app's dependency repositories.

### Install a tagged release

For a [tagged GitHub Release](https://github.com/Users-au/android-client/releases), extract its Maven ZIP into `vendor/users-au-maven` next to your app project's `settings.gradle.kts`. Add the following repository alongside `google()` and `mavenCentral()`.

```kotlin
maven { url = uri("vendor/users-au-maven") }
```

Use the version you built or downloaded in your app's dependencies.

```kotlin
dependencies {
    implementation("au.users:auth-android:0.1.0")
}
```

To build an AAR directly, run `./gradlew :sdk:assembleRelease`.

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

## Manage users from your backend

The [User Management API](https://docs.users.au/guide/server-user-management) needs a server application's secret, so this SDK does not include it. Never put that secret in an app: anyone can extract it from the app package and use it on every user in the project. To let staff block, sign out or delete users from the app, send the request to your own backend. Check that the signed-in person is allowed to do it, then call Users.au with the [Node.js](https://github.com/Users-au/frontend-client#user-management-api-on-nodejs) or [Laravel](https://github.com/Users-au/laravel-client#user-management-api) SDK.

## Users.au in action

Users.au presents your project's hosted sign-in and verification screens in the system browser. These examples show the hosted experience. Your project settings determine which sign-in methods appear.

<table>
  <tr><th>Hosted sign-in</th><th>Verification step</th></tr>
  <tr>
    <td width="50%"><img src="https://raw.githubusercontent.com/Users-au/frontend-client/4725269718010c1f4a123c1ae23b9cb23cd2ea79/docs/images/usersau-social.png" alt="Users.au sign-in with email and configured social providers" width="420"></td>
    <td width="50%"><img src="https://raw.githubusercontent.com/Users-au/frontend-client/4725269718010c1f4a123c1ae23b9cb23cd2ea79/docs/images/usersau-mfa.png" alt="Users.au authenticator-code challenge and recovery-code option" width="420"></td>
  </tr>
</table>

[Users.au website](https://www.users.au) · [Image sources](https://github.com/Users-au/frontend-client/blob/4725269718010c1f4a123c1ae23b9cb23cd2ea79/docs/images/README.md)

## Development

Run `./gradlew :sdk:testDebugUnitTest :sdk:assembleRelease`. With a sandbox tenant, verify sign-in, cancellation, loading UserInfo, refreshing tokens, and signing in as a different user after sign-out on an Android device or emulator.

GitHub Actions runs unit tests and Android Lint, then builds the Maven publication for pull requests and pushes to `main`. To publish a version, push a stable tag such as `v0.1.0` on a commit already on `main`. Actions takes the package version from the tag and attaches the Maven ZIP, the AAR, and their SHA-256 checksums to the GitHub Release.

[MIT license](LICENSE)
