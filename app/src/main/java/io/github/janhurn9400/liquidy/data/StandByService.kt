package io.github.janhurn9400.liquidy.data

import android.app.AlarmManager
import android.graphics.Color
import android.graphics.Typeface
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import java.util.Calendar
import java.util.Date

/**
 * StandBy: Android's screen saver is the counterpart (it starts while charging). Big clock, the date and the next alarm
 * on black, red at night like the original. Chosen once in Android's Settings › Display › Screen saver.
 */
class StandByService : DreamService() {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        setContentView(view(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)))
    }

    private fun view(hour: Int): LinearLayout {
        val night = hour >= NIGHT_FROM || hour < NIGHT_TO
        val ink = if (night) NIGHT_INK else Color.WHITE
        val dm = resources.displayMetrics
        val wide = dm.widthPixels > dm.heightPixels
        val clock = TextClock(this).apply {
            format12Hour = "h:mm"; format24Hour = "HH:mm"
            setTextColor(ink); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = (dm.widthPixels / dm.density) * (if (wide) WIDE_SHARE else TALL_SHARE)
            gravity = Gravity.CENTER; includeFontPadding = false
        }
        val alarm = getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime
        val line = TextView(this).apply {
            text = listOfNotNull(java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEEdMMMM"),
                resources.configuration.locales[0]).format(Date()),
                alarm?.let { "⏰ " + DateFormat.getTimeFormat(context).format(Date(it)) }).joinToString("   ")
            setTextColor(ink); alpha = LINE_ALPHA; textSize = LINE_SP; gravity = Gravity.CENTER
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.BLACK)
            addView(clock); addView(line)
        }
    }

    private companion object {
        const val NIGHT_FROM = 22
        const val NIGHT_TO = 6
        val NIGHT_INK = Color.rgb(255, 59, 48)
        const val WIDE_SHARE = 0.22f   // clock size ÷ screen width [ESTIMATED]
        const val TALL_SHARE = 0.28f
        const val LINE_ALPHA = 0.75f
        const val LINE_SP = 20f
    }
}
