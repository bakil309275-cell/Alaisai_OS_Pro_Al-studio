package io.github.bakil309275.alaisai

import io.github.bakil309275.alaisai.data.Post
import io.github.bakil309275.alaisai.data.Wallet
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }

    @Test fun postDecodesAndIgnoresUnknownFields() {
        val p = json.decodeFromString(
            Post.serializer(),
            """{"id":7,"ts":1700000000000,"text":"مرحبا","link":"","media":[{"t":"img"}],"pin":true,"official":false,
               "author":{"id":3,"name":"سالم","av":0,"kind":"person","extra":1},"scopes":["platform"],"mine":false,"comments":2,"future":"x"}""",
        )
        assertEquals(7L, p.id); assertEquals("سالم", p.author.name); assertEquals(1, p.media.size); assertTrue(p.pin)
    }

    @Test fun walletDecodesDollars() {
        val w = json.decodeFromString(
            Wallet.serializer(),
            """{"uid":5,"bal":12.5,"earn":3,"ledger":[{"id":1,"ts":1,"kind":"redeem","bal":10,"earn":0,"meta":null}],"payouts":[],"inventory":[],"owned":[]}""",
        )
        assertEquals(12.5, w.bal, 0.0); assertEquals("redeem", w.ledger[0].kind); assertEquals("", w.ledger[0].meta)
    }
}
