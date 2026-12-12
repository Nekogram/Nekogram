package tw.nekomimi.nekogram.helpers

import android.icu.text.DateFormatSymbols
import android.icu.util.Calendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import android.os.Build
import androidx.annotation.RequiresApi
import tw.nekomimi.nekogram.NekoConfig
import java.util.Locale

@RequiresApi(Build.VERSION_CODES.N)
object CalendarHelper {
    @JvmStatic
    val calendar: Calendar get() = getCalendar(null)

    private val dateFormatSymbols: DateFormatSymbols
        get() = DateFormatSymbols(calendar, Locale.getDefault())

    fun getCalendar(timezone: TimeZone?): Calendar {
        val locale = if (NekoConfig.calendarType != "gregorian")
            ULocale("@calendar=" + NekoConfig.calendarType)
        else null
        return Calendar.getInstance(timezone, locale)
    }

    @JvmStatic
    fun getCalendarTypes(): List<String> {
        return listOf(
            "gregorian",
            //"japanese",
            "islamic-civil",
            "islamic-umalqura",
            "hebrew",
            "persian",
            "buddhist",
            "roc"
        )
    }

    @JvmStatic
    val currentMonths: Array<String>
        get() = dateFormatSymbols.months

    @JvmStatic
    fun getLengthOfMonth(year: Int, month: Int): Int {
        calendar.set(Calendar.YEAR, year)
        calendar.set(Calendar.MONTH, month)
        return calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
}
