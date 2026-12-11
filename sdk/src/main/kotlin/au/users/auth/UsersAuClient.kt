package au.users.auth

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import au.users.auth.UsersAuException.Reason
import java.io.Closeable
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.openid.appauth.AppAuthConfiguration
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.GrantTypeValues
import net.openid.appauth.NoClientAuthentication
import net.openid.appauth.ResponseTypeValues
import net.openid.appauth.TokenRequest
import org.json.JSONException
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reuse one instance per app registration. Release it with [close] when no longer needed. */
class UsersAuClient(context: Context, val configuration: UsersAuConfiguration) : Closeable {
    private val redirect = Uri.parse(configuration.redirectUri.toString())
    private val endpoints = AuthorizationServiceConfiguration(
        Uri.parse(configuration.authorizationUri.toString()),
        Uri.parse(configuration.tokenUri.toString()),
    )
    private val service = AuthorizationService(
        context.applicationContext,
        AppAuthConfiguration.Builder().setConnectionBuilder { uri ->
            openConnection(URI(uri.toString()))
        }.build(),
    )

    /** Launch this intent using StartActivityForResult. Set forceLogin to offer an account switch. */
    fun signInIntent(forceLogin: Boolean = false): Intent {
        val request = AuthorizationRequest.Builder(
            endpoints, configuration.clientId, ResponseTypeValues.CODE, redirect,
        ).setScopes(configuration.scopes)
            .setPromptValues(if (forceLogin) listOf("login") else emptyList())
            .build()

        check(request.codeVerifierChallengeMethod == "S256") { "S256 PKCE is required." }
        try {
            return service.getAuthorizationRequestIntent(request)
        } catch (_: ActivityNotFoundException) {
            throw UsersAuException(Reason.NO_BROWSER)
        }
    }

    /** Pass only the result received directly from the Activity Result launcher. */
    suspend fun completeSignIn(resultCode: Int, data: Intent?): UsersAuTokens {
        if (data == null && resultCode == Activity.RESULT_CANCELED) throw UsersAuException(Reason.CANCELLED)
        if (data == null) throw UsersAuException(Reason.INVALID_CALLBACK)
        val error = AuthorizationException.fromIntent(data)
        if (error == AuthorizationException.GeneralErrors.USER_CANCELED_AUTH_FLOW) {
            throw UsersAuException(Reason.CANCELLED)
        }
        if (resultCode != Activity.RESULT_OK || error != null) {
            throw UsersAuException(Reason.AUTHORIZATION_FAILED)
        }
        val reply = data.dataString?.let { runCatching { URI(it) }.getOrNull() }
        val response = AuthorizationResponse.fromIntent(data)
        if (reply == null || !configuration.matchesCallback(reply) || response == null ||
            response.request.clientId != configuration.clientId || response.request.redirectUri != redirect ||
            response.request.configuration.authorizationEndpoint != endpoints.authorizationEndpoint ||
            response.request.configuration.tokenEndpoint != endpoints.tokenEndpoint ||
            response.request.codeVerifierChallengeMethod != "S256" ||
            response.state.isNullOrEmpty() || response.state != response.request.state ||
            response.authorizationCode.isNullOrEmpty()) {
            throw UsersAuException(Reason.INVALID_CALLBACK)
        }
        return requestTokens(response.createTokenExchangeRequest(), previousRefreshToken = null)
    }

    /** Replace the stored token set with the result. Serialize refreshes for a session. */
    suspend fun refresh(tokens: UsersAuTokens): UsersAuTokens {
        val current = tokens.refreshToken ?: throw UsersAuException(Reason.MISSING_REFRESH_TOKEN)
        val request = TokenRequest.Builder(endpoints, configuration.clientId)
            .setGrantType(GrantTypeValues.REFRESH_TOKEN)
            .setRefreshToken(current)
            .build()
        return requestTokens(request, previousRefreshToken = current)
    }

    suspend fun userInfo(tokens: UsersAuTokens): UsersAuUser = withContext(Dispatchers.IO) {
        val connection = openConnection(configuration.userInfoUri)
        try {
            connection.setRequestProperty("Authorization", "Bearer ${tokens.accessToken}")
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                throw UsersAuException(Reason.USER_INFO_REQUEST_FAILED, status)
            }
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            val subject = json.optionalString("sub")?.takeIf(String::isNotEmpty)
                ?: throw UsersAuException(Reason.INVALID_RESPONSE)
            UsersAuUser(
                subject, json.optionalString("name"), json.optionalString("preferred_username"),
                json.optionalString("email"), json.opt("email_verified") as? Boolean,
                json.optionalString("picture"),
            )
        } catch (_: IOException) {
            throw UsersAuException(Reason.USER_INFO_REQUEST_FAILED)
        } catch (_: JSONException) {
            throw UsersAuException(Reason.INVALID_RESPONSE)
        } finally {
            connection.disconnect()
        }
    }

    override fun close() = service.dispose()

    private suspend fun requestTokens(request: TokenRequest, previousRefreshToken: String?): UsersAuTokens =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                service.performTokenRequest(request, NoClientAuthentication.INSTANCE) { response, _ ->
                    val accessToken = response?.accessToken
                    if (response == null) {
                        continuation.resumeWithException(UsersAuException(Reason.TOKEN_REQUEST_FAILED))
                    } else if (accessToken.isNullOrEmpty() || !"Bearer".equals(response.tokenType, ignoreCase = true)) {
                        continuation.resumeWithException(UsersAuException(Reason.INVALID_RESPONSE))
                    } else {
                        continuation.resume(UsersAuTokens(
                            accessToken, response.refreshToken ?: previousRefreshToken,
                            response.accessTokenExpirationTime,
                        ))
                    }
                }
            }
        }

    private fun openConnection(uri: URI): HttpURLConnection =
        (uri.toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 15_000
        }

    private fun JSONObject.optionalString(key: String): String? = opt(key) as? String
}
