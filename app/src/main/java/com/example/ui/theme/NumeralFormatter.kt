package com.example.ui.theme

import com.example.model.AppLanguage
import com.example.model.CalendarType
import com.example.model.NumeralStyle
import com.example.model.PressureUnit
import com.example.model.SpeedUnit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object NumeralFormatter {

    /**
     * Converts Arabic-Indic/Persian digits and Arabic numeric separators to the
     * canonical representation expected by numeric parsers.
     *
     * Call this only when validating, parsing or persisting a completed field value.
     * Do not apply it from a TextField onValueChange callback: replacing the text
     * during IME composition can cancel locale-specific keyboard composition/state.
     */
    fun normalizeInputDigits(input: String): String {
        val normalized = StringBuilder(input.length)
        input.forEach { character ->
            when (character) {
                in '\u0660'..'\u0669' -> normalized.append('0' + (character - '\u0660'))
                in '\u06F0'..'\u06F9' -> normalized.append('0' + (character - '\u06F0'))
                '\u066B' -> normalized.append('.')
                '\u066C' -> Unit
                '\u2212' -> normalized.append('-')
                else -> normalized.append(character)
            }
        }
        return normalized.toString()
    }

    /** Parse a completed integer field value without changing the text being edited. */
    fun parseInputInt(input: String): Int? =
        normalizeInputDigits(input).toIntOrNull()

    /** Parse a completed decimal field value without changing the text being edited. */
    fun parseInputDouble(input: String): Double? =
        normalizeInputDigits(input).toDoubleOrNull()

    fun formatDigits(input: String, style: NumeralStyle): String {
        val arabicIndic = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val digit = when (ch) {
                in '0'..'9' -> ch - '0'
                in '٠'..'٩' -> ch - '٠'
                in '۰'..'۹' -> ch - '۰'
                else -> -1
            }
            if (digit in 0..9) {
                sb.append(if (style == NumeralStyle.WESTERN) ('0' + digit) else arabicIndic[digit])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatSpeed(kmh: Int?, unit: SpeedUnit, numeralStyle: NumeralStyle): String {
        if (kmh == null) return "--"
        val v = if (unit == SpeedUnit.MPH) (kmh * 0.621371).toInt() else kmh
        return formatDigits(v.toString(), numeralStyle)
    }

    fun formatTemp(celsius: Double?, useFahrenheit: Boolean, numeralStyle: NumeralStyle): String {
        if (celsius == null) return "--"
        val v = if (useFahrenheit) (celsius * 9.0 / 5.0) + 32.0 else celsius
        val unit = if (useFahrenheit) "°F" else "°C"
        val txt = String.format(Locale.US, "%.0f%s", v, unit)
        return formatDigits(txt, numeralStyle)
    }

    fun formatPressure(bar: Double?, unit: PressureUnit, numeralStyle: NumeralStyle): String {
        if (bar == null) return "--"
        val txt = if (unit == PressureUnit.PSI) {
            String.format(Locale.US, "%.0f PSI", bar * 14.5038)
        } else {
            String.format(Locale.US, "%.1f bar", bar)
        }
        return formatDigits(txt, numeralStyle)
    }

    fun formatTime(nowMs: Long, use24h: Boolean, numeralStyle: NumeralStyle): String {
        val pattern = if (use24h) "HH:mm" else "hh:mm a"
        val fmt = SimpleDateFormat(pattern, Locale.US)
        return formatDigits(fmt.format(Date(nowMs)), numeralStyle)
    }

    fun formatDuration(seconds: Long, numeralStyle: NumeralStyle): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        val raw = if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
        return formatDigits(raw, numeralStyle)
    }

    fun formatDate(
        nowMs: Long,
        calendarType: CalendarType,
        language: AppLanguage,
        numeralStyle: NumeralStyle
    ): String {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = nowMs }
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)

        val raw = when (calendarType) {
            CalendarType.GREGORIAN -> {
                val loc = when (language) {
                    AppLanguage.AR -> Locale("ar")
                    AppLanguage.FA -> Locale("fa")
                    AppLanguage.EN -> Locale.US
                }
                SimpleDateFormat("EEE d MMM yyyy", loc).format(Date(nowMs))
            }
            CalendarType.SOLAR_HIJRI -> {
                val (jy, jm, jd) = gregorianToJalali(gy, gm, gd)
                val monthsFa = arrayOf(
                    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
                    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
                )
                "$jd ${monthsFa[(jm - 1).coerceIn(0, 11)]} $jy"
            }
            CalendarType.HIJRI -> {
                val (hy, hm, hd) = gregorianToHijriApprox(gy, gm, gd)
                val monthsAr = arrayOf(
                    "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
                    "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
                )
                "$hd ${monthsAr[(hm - 1).coerceIn(0, 11)]} $hy"
            }
        }
        return formatDigits(raw, numeralStyle)
    }

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gDm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gDm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val (jm, jd) = if (days < 186) {
            (1 + (days / 31)) to (1 + (days % 31))
        } else {
            (7 + ((days - 186) / 30)) to (1 + ((days - 186) % 30))
        }
        return Triple(jy, jm, jd)
    }

    private fun gregorianToHijriApprox(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val a = (14 - gm) / 12
        val y = gy + 4800 - a
        val m = gm + 12 * a - 3
        val jd = gd + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
        val l = jd - 1948440 + 10632
        val n = (l - 1) / 10631
        val l2 = l - 10631 * n + 354
        val j = ((10985 - l2) / 5316) * ((50 * l2) / 17719) + (l2 / 5670) * ((43 * l2) / 15238)
        val l3 = l2 - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val hm = (24 * l3) / 709
        val hd = l3 - (709 * hm) / 24
        val hy = 30 * n + j - 30
        return Triple(hy, hm, hd)
    }
}
