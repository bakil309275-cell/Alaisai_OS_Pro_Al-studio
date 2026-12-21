package io.github.bakil309275.alaisai.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** نماذج الاستجابة من خادم العيسائي برو (Cloudflare Worker). الحقول الجديدة غير المعروفة تُتجاهل. */

@Serializable
data class User(
    val id: Long = 0,
    val name: String = "",
    val av: Long = 0,
    val bio: String = "",
    val email: String = "",
    val phone: String = "",
    val ver: Int = 1,
    val kind: String = "person",
)

@Serializable
data class Author(val id: Long = 0, val name: String = "", val av: Long = 0, val kind: String = "person")

@Serializable
data class Post(
    val id: Long = 0,
    val ts: Long = 0,
    val text: String = "",
    val link: String = "",
    val media: List<JsonElement> = emptyList(),
    val pin: Boolean = false,
    val official: Boolean = false,
    val author: Author = Author(),
    val mine: Boolean = false,
    val comments: Int = 0,
)

@Serializable
data class Challenge(
    val id: String = "",
    val cs: String = "",
    val mail: String = "",
    val hasEmail: Boolean = false,
    val emailMask: String = "",
    val hasPhone: Boolean = false,
    val phoneMask: String = "",
)

@Serializable
data class LedgerRow(
    val id: Long = 0,
    val ts: Long = 0,
    val kind: String = "",
    val bal: Double = 0.0,
    val earn: Double = 0.0,
    val meta: String = "",
)

@Serializable
data class Payout(
    val id: Long = 0,
    val amt: Double = 0.0,
    val method: String = "",
    val st: String = "",
    val ts: Long = 0,
)

@Serializable
data class Wallet(
    val uid: Long = 0,
    val bal: Double = 0.0,
    val earn: Double = 0.0,
    val ledger: List<LedgerRow> = emptyList(),
    val payouts: List<Payout> = emptyList(),
)

/** نتيجة تسجيل الدخول: نجاح، أو طلب تحقق من جهاز جديد. */
sealed interface AuthResult {
    data class Success(val token: String, val user: User, val verifyEmail: Boolean) : AuthResult
    data class NeedsDeviceCheck(val challenge: Challenge) : AuthResult
}

class ApiException(message: String, val code: Int = 0) : Exception(message)
