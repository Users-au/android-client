package au.users.auth

/** Persist with app-private storage encrypted with a key from the Android Keystore. */
class UsersAuTokens(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtMillis: Long?,
) {
    override fun toString() = "UsersAuTokens(redacted)"
}

/** Only [sub] is used as the account identifier. Scope-dependent fields may be absent. */
data class UsersAuUser(
    val sub: String,
    val name: String?,
    val preferredUsername: String?,
    val email: String?,
    val emailVerified: Boolean?,
    val picture: String?,
)

class UsersAuException internal constructor(
    val reason: Reason,
    val httpStatus: Int? = null,
) : Exception(reason.name) {
    enum class Reason {
        NO_BROWSER,
        CANCELLED,
        AUTHORIZATION_FAILED,
        INVALID_CALLBACK,
        TOKEN_REQUEST_FAILED,
        MISSING_REFRESH_TOKEN,
        INVALID_RESPONSE,
        USER_INFO_REQUEST_FAILED,
    }
}
