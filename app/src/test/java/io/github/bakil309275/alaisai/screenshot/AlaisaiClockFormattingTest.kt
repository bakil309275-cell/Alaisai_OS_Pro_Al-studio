package io.github.bakil309275.alaisai.screenshot

import io.github.bakil309275.alaisai.ui.formatAlaisaiClock
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure JVM tests confirming exact parity with `src/main.js` line 300:
 * `new Date().toLocaleTimeString('ar-SA', { hour: '2-digit', minute: '2-digit' })`
 */
class AlaisaiClockFormattingTest {

    private fun instant(hour24: Int, minute: Int, tzId: String = "Asia/Riyadh"): Long {
        val tz = TimeZone.getTimeZone(tzId)
        return Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 22, hour24, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun formatAlaisaiClock_formatsMidnightAs12AMArabicIndic() {
        val tz = TimeZone.getTimeZone("Asia/Riyadh")
        assertEquals("١٢:٢٩ ص", formatAlaisaiClock(instant(0, 29), tz))
        assertEquals("١٢:٠٠ ص", formatAlaisaiClock(instant(0, 0), tz))
    }

    @Test
    fun formatAlaisaiClock_formatsNoonAndAfternoonIn12HourArabicIndic() {
        val tz = TimeZone.getTimeZone("Asia/Riyadh")
        assertEquals("١٢:٠٠ م", formatAlaisaiClock(instant(12, 0), tz))
        assertEquals("٠٣:٠٥ م", formatAlaisaiClock(instant(15, 5), tz))
        assertEquals("١١:٥٩ م", formatAlaisaiClock(instant(23, 59), tz))
    }

    @Test
    fun formatAlaisaiClock_padsSingleDigitMorningHours() {
        val tz = TimeZone.getTimeZone("Asia/Riyadh")
        assertEquals("٠٧:٠٩ ص", formatAlaisaiClock(instant(7, 9), tz))
    }
}
