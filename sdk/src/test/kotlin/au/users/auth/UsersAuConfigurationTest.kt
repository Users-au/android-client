package au.users.auth

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UsersAuConfigurationTest {
    @Test
    fun derivesTenantEndpointsAndPreservesRegisteredCallback() {
        listOf("au.example.app:/oauth/callback", "https://app.example.au/oauth/callback").forEach { callback ->
            val config = configuration(redirect = callback)
            assertEquals("https://tenant.example.au/oauth/authorize", config.authorizationUri.toString())
            assertEquals("https://tenant.example.au/oauth/token", config.tokenUri.toString())
            assertEquals("https://tenant.example.au/api/user", config.userInfoUri.toString())
            assertEquals("https://tenant.example.au/logout", config.browserLogoutUri.toString())
            assertEquals(callback, config.redirectUri.toString())
            assertEquals(listOf("openid", "profile", "email"), config.scopes)
        }
    }

    @Test
    fun rejectsInsecureIssuerAndAmbiguousRedirects() {
        listOf("http://tenant.example.au", "https://tenant.example.au/auth", "https://user@tenant.example.au")
            .forEach { assertThrows(IllegalArgumentException::class.java) { configuration(issuer = it) } }
        listOf(
            "au.example.app://host/oauth/callback", "app:/oauth/callback",
            "au.example.app:/oauth/callback?code=other", "https://app.example.au/callback#fragment",
        ).forEach { assertThrows(IllegalArgumentException::class.java) { configuration(redirect = it) } }
        assertThrows(IllegalArgumentException::class.java) {
            UsersAuConfiguration("https://tenant.example.au", "app-id", "au.example.app:/oauth/callback", listOf("profile"))
        }
    }

    @Test
    fun comparesExactCallbackLocationWhileAllowingResponseParameters() {
        val config = configuration(redirect = "https://app.example.au/oauth/callback")
        assertTrue(config.matchesCallback(URI("https://app.example.au/oauth/callback?code=123&state=456")))
        listOf(
            "https://other.example.au/oauth/callback?code=123",
            "https://app.example.au/oauth/callback/extra?code=123",
            "https://app.example.au/oauth/callback#code=123",
        ).forEach { assertFalse(config.matchesCallback(URI(it))) }
        assertFalse(configuration().matchesCallback(URI("au.example.app:///oauth/callback?code=123")))
    }

    @Test
    fun tokenDescriptionRedactsCredentials() {
        assertEquals("UsersAuTokens(redacted)", UsersAuTokens("access-marker", "refresh-marker", null).toString())
    }

    private fun configuration(
        issuer: String = "https://tenant.example.au/",
        redirect: String = "au.example.app:/oauth/callback",
    ) = UsersAuConfiguration(issuer, "app-id", redirect)
}
