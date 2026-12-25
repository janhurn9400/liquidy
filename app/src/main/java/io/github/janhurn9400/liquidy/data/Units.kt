package io.github.janhurn9400.liquidy.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlin.math.roundToInt

/** Units for temperature and wind speed (Settings > General). Weather is kept in °C and km/h and converted when shown. */
object Units {
    enum class Temperature { Auto, Celsius, Fahrenheit }
    enum class Speed { Auto, KilometresPerHour, MilesPerHour, MetresPerSecond }

    private const val PREFS = "units"

    var temperature by mutableStateOf(Temperature.Auto)
        private set
    var speed by mutableStateOf(Speed.Auto)
        private set
    private var loaded = false

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        temperature = Temperature.entries.firstOrNull { it.name == p.getString("temperature", null) } ?: Temperature.Auto
        speed = Speed.entries.firstOrNull { it.name == p.getString("speed", null) } ?: Speed.Auto
    }

    fun set(c: Context, value: Temperature) {
        load(c); temperature = value
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("temperature", value.name).apply()
    }

    fun set(c: Context, value: Speed) {
        load(c); speed = value
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("speed", value.name).apply()
    }

    /** What "Automatic" means: the temperature choice in Android's regional settings (14+), else the region's habit. */
    fun automaticTemperature(locale: Locale = Locale.getDefault(Locale.Category.FORMAT)): Temperature {
        val chosen = locale.getUnicodeLocaleType("mu")
        return when {
            chosen == "celsius" -> Temperature.Celsius
            chosen != null && chosen.startsWith("fahr") -> Temperature.Fahrenheit
            locale.country in FAHRENHEIT -> Temperature.Fahrenheit
            else -> Temperature.Celsius
        }
    }

    fun automaticSpeed(locale: Locale = Locale.getDefault(Locale.Category.FORMAT)): Speed =
        if (locale.country in MILES) Speed.MilesPerHour else Speed.KilometresPerHour

    private val FAHRENHEIT = setOf("US", "BS", "BZ", "KY", "PW", "PR", "GU", "VI")
    private val MILES = setOf("US", "GB", "PR", "GU", "VI", "LR")

    /** [celsius] as the number to show. */
    fun degrees(celsius: Double): Int {
        val unit = temperature.takeIf { it != Temperature.Auto } ?: automaticTemperature()
        return (if (unit == Temperature.Fahrenheit) celsius * 9 / 5 + 32 else celsius).roundToInt()
    }

    /** [kmh] as number and unit. */
    fun wind(kmh: Double): Pair<Int, String> = when (speed.takeIf { it != Speed.Auto } ?: automaticSpeed()) {
        Speed.MilesPerHour -> (kmh / 1.609344).roundToInt() to "mph"
        Speed.MetresPerSecond -> (kmh / 3.6).roundToInt() to "m/s"
        else -> kmh.roundToInt() to "km/h"
    }
}
