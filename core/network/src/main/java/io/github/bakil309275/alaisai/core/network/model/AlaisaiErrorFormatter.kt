package io.github.bakil309275.alaisai.core.network.model

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Converts low-level network/JVM exceptions into clear, user-friendly Arabic messages
 * so raw English errors like `Unable to resolve host ...` are never shown in the UI.
 */
object AlaisaiErrorFormatter {

    const val MSG_OFFLINE = "لا يوجد اتصال بالإنترنت حالياً. تحقّق من الشبكة ثم أعد المحاولة."
    const val MSG_TIMEOUT = "انتهت مهلة الاتصال بالخادم. أعد المحاولة بعد لحظات."
    const val MSG_CONNECT = "تعذّر الاتصال بالخادم حالياً. قد يكون الخادم غير متاح مؤقتاً."
    const val MSG_SSL = "تعذّر إنشاء اتصال آمن بالخادم. تحقّق من تاريخ ووقت الجهاز."
    const val MSG_GENERIC = "تعذّر الاتصال بالخادم حالياً."

    fun formatThrowable(t: Throwable, fallback: String = MSG_GENERIC): String {
        val cause = generateSequence(t) { it.cause }.take(6).toList()
        for (item in cause) {
            when (item) {
                is UnknownHostException -> return MSG_OFFLINE
                is SocketTimeoutException -> return MSG_TIMEOUT
                is ConnectException -> return MSG_CONNECT
                is SSLException -> return MSG_SSL
            }
        }
        return formatMessage(t.message, fallback)
    }

    fun formatMessage(raw: String?, fallback: String = MSG_GENERIC): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return fallback
        val lower = text.lowercase()
        return when {
            lower.contains("unable to resolve host") ||
                lower.contains("no address associated with hostname") ||
                lower.contains("network is unreachable") ||
                lower.contains("enetunreach") ||
                lower.contains("unknownhost") -> MSG_OFFLINE
            lower.contains("timeout") ||
                lower.contains("timed out") -> MSG_TIMEOUT
            lower.contains("failed to connect") ||
                lower.contains("connection refused") ||
                lower.contains("connection reset") ||
                lower.contains("econnrefused") -> MSG_CONNECT
            lower.contains("ssl") ||
                lower.contains("certpath") ||
                lower.contains("handshake") -> MSG_SSL
            else -> text.take(180)
        }
    }

    /** Wraps Latin filenames/URLs in LTR Unicode isolates so BiDi RTL never reverses them (e.g. `113233.mp4`). */
    fun isolateLtr(value: String): String =
        if (value.isBlank()) value else "\u2066$value\u2069"
}
