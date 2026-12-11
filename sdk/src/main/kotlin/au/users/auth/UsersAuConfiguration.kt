package au.users.auth

import java.net.URI

class UsersAuConfiguration(
    issuer: String,
    val clientId: String,
    redirectUri: String,
    scopes: List<String> = listOf("openid", "profile", "email"),
) {
    val issuer: URI
    val redirectUri: URI
    val scopes: List<String> = scopes.toList()

    init {
        val origin = URI(issuer)
        require(origin.scheme == "https" && !origin.host.isNullOrEmpty() &&
            origin.rawUserInfo == null && origin.rawQuery == null && origin.rawFragment == null &&
            origin.rawPath in listOf("", "/")) { "Use your tenant's primary HTTPS origin." }
        require(clientId.isNotBlank()) { "Use a registered OAuth client ID." }
        require("openid" in this.scopes && this.scopes.all { scope ->
            scope.isNotEmpty() && scope.none(Char::isWhitespace)
        }) { "Include openid and use a separate item for each scope." }

        val callback = URI(redirectUri)
        require(callback.rawUserInfo == null && callback.rawQuery == null && callback.rawFragment == null &&
            callback.rawPath?.let { path ->
                path.startsWith("/") && path.length > 1 && path == callback.path &&
                    path == callback.normalize().rawPath
            } == true && validRedirect(callback)) { "Use a registered HTTPS or reverse-domain callback." }

        this.issuer = URI(issuer.removeSuffix("/"))
        this.redirectUri = callback
    }

    internal val authorizationUri: URI get() = issuer.resolve("/oauth/authorize")
    internal val tokenUri: URI get() = issuer.resolve("/oauth/token")
    internal val userInfoUri: URI get() = issuer.resolve("/api/user")

    /** Open in the system browser. The app should also remove its own stored tokens. */
    val browserLogoutUri: URI get() = issuer.resolve("/logout")

    internal fun matchesCallback(callback: URI): Boolean =
        callback.scheme == redirectUri.scheme && callback.rawFragment == null &&
            callback.rawSchemeSpecificPart.substringBefore('?') == redirectUri.rawSchemeSpecificPart

    private fun validRedirect(callback: URI): Boolean {
        if (callback.scheme == "https") return !callback.host.isNullOrEmpty() && callback.port == -1
        val scheme = callback.scheme ?: return false
        val labels = scheme.split('.')
        return labels.size >= 3 && labels.none(String::isEmpty) && callback.rawAuthority == null &&
            callback.rawSchemeSpecificPart.startsWith("/") && !callback.rawSchemeSpecificPart.startsWith("//")
    }
}
