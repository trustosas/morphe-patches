package app.template.patches.niagara

import app.morphe.patcher.Fingerprint

/**
 * Niagara's weather repository method that decides whether a refresh is needed and starts it.
 * Its only (boolean, long) signature is the "force" flag and the current time, and it reads the
 * "weather_refresh_interval_high" setting. The repository class is found through this method.
 */
internal object WeatherRefreshFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Z", "J"),
    strings = listOf("weather_refresh_interval_high"),
)

/**
 * The coroutine body that fetches the forecast from Niagara's own weather backend
 * (an account bound "st" token, then the "weather2" endpoint) and stores the result.
 */
internal object WeatherFetchFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
    strings = listOf("weather2", "st missing"),
)
