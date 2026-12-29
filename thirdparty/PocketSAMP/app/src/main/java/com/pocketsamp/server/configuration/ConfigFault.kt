package com.pocketsamp.server.configuration

/**
 * A readable `server.cfg` problem (an invalid port, maxplayers or sleep value).
 *
 * Used instead of `IllegalArgumentException`: these are expected user-input
 * errors whose message belongs in the console, not a programmer-error crash.
 */
class ConfigFault(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)
