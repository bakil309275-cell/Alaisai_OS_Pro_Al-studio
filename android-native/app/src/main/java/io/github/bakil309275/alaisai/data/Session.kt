package io.github.bakil309275.alaisai.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom

/** تخزين مشفّر للرمز ومعرّف الجهاز العشوائي (لا يرتبط بهويتك). */
class Session(context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "alaisai_session",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    var token: String?
        get() = prefs.getString("token", null)
        set(v) { prefs.edit().apply { if (v == null) remove("token") else putString("token", v) }.apply() }

    var pushToken: String?
        get() = prefs.getString("push", null)
        set(v) { prefs.edit().apply { if (v == null) remove("push") else putString("push", v) }.apply() }

    /** معرّف جهاز عشوائي 24 حرفاً من [A-Za-z0-9_-] (يطلب الخادم 16–64). */
    val deviceId: String
        get() {
            prefs.getString("did", null)?.let { return it }
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-"
            val r = SecureRandom()
            val id = buildString { repeat(24) { append(alphabet[r.nextInt(alphabet.length)]) } }
            prefs.edit().putString("did", id).apply()
            return id
        }

    fun clear() { prefs.edit().remove("token").apply() }
}
