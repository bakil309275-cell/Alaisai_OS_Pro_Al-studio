package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class AlaisaiErrorFormatterTest {

    @Test
    fun formatsCommonNetworkExceptionsInArabic() {
        assertEquals(
            AlaisaiErrorFormatter.MSG_OFFLINE,
            AlaisaiErrorFormatter.formatThrowable(UnknownHostException("alaisai-pro-api.workers.dev")),
        )
        assertEquals(
            AlaisaiErrorFormatter.MSG_TIMEOUT,
            AlaisaiErrorFormatter.formatThrowable(SocketTimeoutException("timeout")),
        )
        assertEquals(
            AlaisaiErrorFormatter.MSG_CONNECT,
            AlaisaiErrorFormatter.formatThrowable(ConnectException("refused")),
        )
        assertEquals(
            AlaisaiErrorFormatter.MSG_SSL,
            AlaisaiErrorFormatter.formatThrowable(SSLException("handshake failed")),
        )
    }

    @Test
    fun unwrapsNestedCauseAndMapsDnsText() {
        val wrapped = RuntimeException("wrapper", UnknownHostException("no host"))
        assertEquals(AlaisaiErrorFormatter.MSG_OFFLINE, AlaisaiErrorFormatter.formatThrowable(wrapped))
        assertEquals(
            AlaisaiErrorFormatter.MSG_OFFLINE,
            AlaisaiErrorFormatter.formatMessage("Unable to resolve host \"alaisai-pro-api.bakil309275.workers.dev\": No address associated with hostname"),
        )
        assertEquals(
            AlaisaiErrorFormatter.MSG_TIMEOUT,
            AlaisaiErrorFormatter.formatMessage("Read timed out"),
        )
        assertEquals(
            AlaisaiErrorFormatter.MSG_CONNECT,
            AlaisaiErrorFormatter.formatMessage("Failed to connect to /127.0.0.1:443"),
        )
    }

    @Test
    fun respectsFallbackForBlankMessageAndIsolatesLtr() {
        assertEquals(
            "تعذّر التحميل",
            AlaisaiErrorFormatter.formatThrowable(IOException(""), "تعذّر التحميل"),
        )
        assertEquals("رسالة عربية واضحة", AlaisaiErrorFormatter.formatMessage("رسالة عربية واضحة"))
        val isolated = AlaisaiErrorFormatter.isolateLtr("113233.mp4")
        assertEquals("\u2066113233.mp4\u2069", isolated)
        assertTrue(isolated.contains("113233.mp4"))
        assertEquals("", AlaisaiErrorFormatter.isolateLtr(""))
    }
}
