package io.github.bakil309275.alaisai

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import io.github.bakil309275.alaisai.data.ApiClient
import io.github.bakil309275.alaisai.data.ApiException
import io.github.bakil309275.alaisai.data.AuthResult
import io.github.bakil309275.alaisai.data.Challenge
import io.github.bakil309275.alaisai.data.Post
import io.github.bakil309275.alaisai.data.Session
import io.github.bakil309275.alaisai.data.User
import io.github.bakil309275.alaisai.data.Wallet
import kotlinx.coroutines.launch

data class AuthUi(val loading: Boolean = false, val error: String? = null, val challenge: Challenge? = null, val info: String? = null)
data class FeedUi(val loading: Boolean = false, val posts: List<Post> = emptyList(), val error: String? = null, val end: Boolean = false)
data class WalletUi(val loading: Boolean = false, val wallet: Wallet? = null, val error: String? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val session = Session(app)
    val api = ApiClient(BuildConfig.API_BASE, { session.token }, { session.deviceId })

    var user by mutableStateOf<User?>(null); private set
    var checkingSession by mutableStateOf(session.token != null); private set
    var auth by mutableStateOf(AuthUi()); private set
    var feed by mutableStateOf(FeedUi()); private set
    var wallet by mutableStateOf(WalletUi()); private set
    var message by mutableStateOf<String?>(null)
    var emailUnverified by mutableStateOf(false); private set

    init {
        if (session.token != null) viewModelScope.launch {
            try { user = api.me(); afterLogin() }
            catch (e: Exception) { if ((e as? ApiException)?.code == 401) session.clear() else message = fail(e) }
            checkingSession = false
        }
    }

    private fun fail(e: Throwable): String = (e as? ApiException)?.message ?: "حدث خطأ غير متوقع"

    // ---------- الدخول ----------
    fun login(ident: String, password: String) = authCall { api.login(ident.trim(), password) }

    fun register(name: String, ident: String, password: String) = authCall { api.register(name.trim(), ident.trim(), password) }

    fun requestCode(method: String) {
        val c = auth.challenge ?: return
        viewModelScope.launch {
            auth = auth.copy(loading = true, error = null)
            try { api.sendChallengeCode(c, method); auth = auth.copy(loading = false, info = "أُرسل الرمز. أدخله أدناه.") }
            catch (e: Exception) { auth = auth.copy(loading = false, error = fail(e)) }
        }
    }

    fun verifyCode(code: String) {
        val c = auth.challenge ?: return
        authCall { api.verifyChallenge(c, code.trim()) }
    }

    fun cancelChallenge() { auth = AuthUi() }

    private fun authCall(block: suspend () -> AuthResult) {
        viewModelScope.launch {
            auth = auth.copy(loading = true, error = null, info = null)
            try {
                when (val r = block()) {
                    is AuthResult.Success -> {
                        session.token = r.token; user = r.user; emailUnverified = r.verifyEmail; auth = AuthUi(); afterLogin()
                    }
                    is AuthResult.NeedsDeviceCheck -> auth = AuthUi(challenge = r.challenge, info = "هذا جهاز جديد: اطلب رمز التحقق لتأكيد أنك صاحب الحساب.")
                }
            } catch (e: Exception) { auth = auth.copy(loading = false, error = fail(e)) }
        }
    }

    private fun afterLogin() {
        loadFeed(reset = true); loadWallet(); syncPush()
    }

    fun logout() {
        session.clear(); user = null; feed = FeedUi(); wallet = WalletUi(); auth = AuthUi(); emailUnverified = false
    }

    fun deleteAccount(password: String, onDone: () -> Unit) {
        viewModelScope.launch {
            try { api.deleteAccount(password); logout(); message = "تم حذف حسابك وبياناتك نهائياً."; onDone() }
            catch (e: Exception) { message = fail(e) }
        }
    }

    // ---------- الإشعارات ----------
    /** يسجّل رمز FCM لدى الخادم (إن كان Firebase مفعّلاً في هذا البناء). */
    fun syncPush() {
        val ctx = getApplication<Application>()
        if (FirebaseApp.getApps(ctx).isEmpty()) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { t ->
            session.pushToken = t
            viewModelScope.launch { try { api.registerPush(t) } catch (_: Exception) { /* يُعاد عند الفتح التالي */ } }
        }
    }

    // ---------- المنشورات ----------
    fun loadFeed(reset: Boolean = false) {
        if (feed.loading || (feed.end && !reset)) return
        viewModelScope.launch {
            feed = feed.copy(loading = true, error = null)
            try {
                val before = if (reset) 0L else feed.posts.lastOrNull()?.id ?: 0L
                val page = api.posts(before)
                feed = feed.copy(loading = false, posts = if (reset) page else feed.posts + page, end = page.size < 20)
            } catch (e: Exception) { feed = feed.copy(loading = false, error = fail(e)) }
        }
    }

    fun publish(text: String, onDone: () -> Unit) {
        viewModelScope.launch {
            try { api.publish(text.trim()); message = "تم النشر"; onDone(); loadFeed(reset = true) }
            catch (e: Exception) { message = fail(e) }
        }
    }

    // ---------- المحفظة ----------
    fun loadWallet() {
        viewModelScope.launch {
            wallet = wallet.copy(loading = true, error = null)
            try { wallet = WalletUi(wallet = api.wallet()) } catch (e: Exception) { wallet = wallet.copy(loading = false, error = fail(e)) }
        }
    }

    /** يتحقق من رقم المحفظة ويعيد اسم المستلم للتأكيد، أو null مع رسالة خطأ. */
    suspend fun lookup(id: Long): String? = try { api.lookupWallet(id) } catch (e: Exception) { message = fail(e); null }

    fun transfer(to: Long, amount: Double, onDone: () -> Unit) {
        viewModelScope.launch {
            try { api.transfer(to, amount); message = "تم التحويل بنجاح"; onDone(); loadWallet() }
            catch (e: Exception) { message = fail(e) }
        }
    }

    fun redeem(pin: String, onDone: () -> Unit) {
        viewModelScope.launch {
            try { api.redeem(pin.filter { it.isDigit() }); message = "تم شحن الكرت"; onDone(); loadWallet() }
            catch (e: Exception) { message = fail(e) }
        }
    }
}
