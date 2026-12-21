package io.github.bakil309275.alaisai.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** عميل HTTP رفيع فوق OkHttp لواجهة الخادم الحالية (/v1/...). */
class ApiClient(
    private val base: String,
    private val token: () -> String?,
    private val deviceId: () -> String,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private suspend fun call(method: String, path: String, body: JsonObject? = null, auth: Boolean = true): JsonObject =
        withContext(Dispatchers.IO) {
            val rb = Request.Builder().url(base + path)
            if (auth) token()?.let { rb.header("Authorization", "Bearer $it") }
            if (method == "GET") rb.get() else rb.method(method, (body ?: JsonObject(emptyMap())).toString().toRequestBody(jsonType))
            try {
                http.newCall(rb.build()).execute().use { r ->
                    val text = r.body?.string().orEmpty()
                    val obj = try { json.parseToJsonElement(text) as? JsonObject } catch (e: Exception) { null } ?: JsonObject(emptyMap())
                    if (!r.isSuccessful) {
                        val msg = (obj["error"] as? JsonPrimitive)?.contentOrNull
                        throw ApiException(friendly(msg, r.code), r.code)
                    }
                    obj
                }
            } catch (e: IOException) {
                throw ApiException("تعذّر الاتصال بالخادم. تحقق من الإنترنت ثم أعد المحاولة.")
            }
        }

    private fun friendly(msg: String?, code: Int): String = when {
        msg == "rate" || code == 429 -> "محاولات كثيرة، انتظر قليلاً ثم أعد المحاولة."
        code == 401 && msg.isNullOrBlank() -> "انتهت الجلسة، سجّل الدخول من جديد."
        !msg.isNullOrBlank() -> msg
        else -> "حدث خطأ ($code)"
    }

    // ---------- الحساب ----------
    suspend fun login(ident: String, password: String): AuthResult = parseAuth(
        call("POST", "/v1/auth/login", buildJsonObject { put("ident", ident); put("password", password); put("did", deviceId()) }, auth = false)
    )

    suspend fun register(name: String, ident: String, password: String): AuthResult = parseAuth(
        call("POST", "/v1/auth/register", buildJsonObject { put("name", name); put("ident", ident); put("password", password); put("did", deviceId()) }, auth = false)
    )

    /** يطلب إرسال رمز التحقق للجهاز الجديد (method: email | sms). */
    suspend fun sendChallengeCode(c: Challenge, method: String) {
        call("POST", "/v1/auth/challenge/send", buildJsonObject { put("id", c.id); put("cs", c.cs); put("method", method) }, auth = false)
    }

    suspend fun verifyChallenge(c: Challenge, code: String): AuthResult = parseAuth(
        call("POST", "/v1/auth/verify", buildJsonObject { put("id", c.id); put("cs", c.cs); put("code", code) }, auth = false)
    )

    suspend fun me(): User = json.decodeFromJsonElement(User.serializer(), call("GET", "/v1/me").let { it["user"] ?: it })

    suspend fun deleteAccount(password: String) {
        call("POST", "/v1/me/delete", buildJsonObject { put("password", password) })
    }

    private fun parseAuth(o: JsonObject): AuthResult {
        val ch = o["challenge"]
        if (ch is JsonObject) return AuthResult.NeedsDeviceCheck(json.decodeFromJsonElement(Challenge.serializer(), ch))
        val tok = (o["token"] as? JsonPrimitive)?.contentOrNull ?: throw ApiException("استجابة غير متوقعة من الخادم")
        val user = json.decodeFromJsonElement(User.serializer(), o["user"] ?: throw ApiException("استجابة غير متوقعة من الخادم"))
        val needs = ((o["verify"] as? JsonObject)?.get("needed") as? JsonPrimitive)?.booleanOrNull == true
        return AuthResult.Success(tok, user, needs)
    }

    // ---------- المنشورات ----------
    suspend fun posts(before: Long = 0, scope: String = "platform"): List<Post> {
        val q = buildString { append("/v1/posts?scope=").append(scope).append("&limit=20"); if (before > 0) append("&before=").append(before) }
        val arr = call("GET", q)["posts"] as? JsonArray ?: return emptyList()
        return arr.map { json.decodeFromJsonElement(Post.serializer(), it) }
    }

    suspend fun publish(text: String) {
        call("POST", "/v1/posts", buildJsonObject { put("text", text) })
    }

    // ---------- المحفظة ----------
    suspend fun wallet(): Wallet = json.decodeFromJsonElement(Wallet.serializer(), call("GET", "/v1/eco/me"))

    /** يعيد اسم صاحب المحفظة الهدف للتأكيد قبل التحويل. */
    suspend fun lookupWallet(id: Long): String? {
        val o = call("GET", "/v1/eco/lookup?id=$id")
        return (o["name"] as? JsonPrimitive)?.contentOrNull
    }

    suspend fun transfer(to: Long, amount: Double) {
        call("POST", "/v1/eco/transfer", buildJsonObject { put("to", to); put("amount", amount) })
    }

    suspend fun redeem(pin: String) {
        call("POST", "/v1/eco/redeem", buildJsonObject { put("pin", pin) })
    }

    // ---------- الإشعارات ----------
    suspend fun registerPush(fcmToken: String) {
        call("POST", "/v1/push/register", buildJsonObject { put("token", fcmToken); put("did", deviceId()) })
    }
}
