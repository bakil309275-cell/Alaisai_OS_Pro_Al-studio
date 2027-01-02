package io.github.bakil309275.alaisai

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.AndroidEntryPoint
import io.github.bakil309275.alaisai.core.database.prefs.UserPreferences
import io.github.bakil309275.alaisai.core.database.prefs.UserPreferencesDataStore
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiTheme
import io.github.bakil309275.alaisai.core.design.theme.ThemeMode
import io.github.bakil309275.alaisai.core.design.util.ProvideAlaisaiHostBarInsets
import io.github.bakil309275.alaisai.core.media.GlobalPipController
import io.github.bakil309275.alaisai.core.media.PipGeometryMath
import io.github.bakil309275.alaisai.core.media.VideoPlayerFactory
import io.github.bakil309275.alaisai.core.network.fcm.FcmTokenRegistrar
import androidx.annotation.RequiresApi
import io.github.bakil309275.alaisai.fcm.AlaisaiFirebaseMessagingService
import io.github.bakil309275.alaisai.fcm.NotificationPermissionPolicy
import io.github.bakil309275.alaisai.ui.AlaisaiMainShell
import io.github.bakil309275.alaisai.ui.AlaisaiSplashOverlay
import io.github.bakil309275.alaisai.ui.GlobalPipOverlay
import io.github.bakil309275.alaisai.ui.OAuthRedirectBus
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesDataStore: UserPreferencesDataStore

    @Inject
    lateinit var fcmTokenRegistrar: FcmTokenRegistrar

    @Inject
    lateinit var videoPlayerFactory: VideoPlayerFactory

    @Inject
    lateinit var globalPipController: GlobalPipController

    private var isInSystemPip by mutableStateOf(false)
    private var enterVerifiedTrigger by mutableStateOf(0)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* Handled gracefully */ }

    private val launchStartedAtMs = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        syncFcmTokenSafely()
        consumeDeviceActionIntent(intent)
        consumeOAuthRedirectIntent(intent)

        setContent {
            val prefs by preferencesDataStore.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            val pipState by globalPipController.state.collectAsStateWithLifecycle()
            var showSplash by rememberSaveable { mutableStateOf(true) }
            var showNotificationRationale by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(showSplash) {
                if (!showSplash) {
                    val uiPrefs = getSharedPreferences(NotificationPermissionPolicy.PREFS_NAME, MODE_PRIVATE)
                    val dismissed = uiPrefs.getBoolean(
                        NotificationPermissionPolicy.KEY_NOTIF_RATIONALE_DISMISSED,
                        false,
                    )
                    val action = NotificationPermissionPolicy.evaluate(
                        sdkInt = Build.VERSION.SDK_INT,
                        permissionGranted = hasNotificationPermission(),
                        rationaleDismissedByUser = dismissed,
                        splashFinished = true,
                    )
                    if (action == NotificationPermissionPolicy.PromptAction.SHOW_RATIONALE) {
                        showNotificationRationale = true
                    }
                }
            }

            LaunchedEffect(pipState.session, pipState.systemPipCandidate) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsSystemPip()) {
                    val active = globalPipController.resolveSessionForSystemPip()
                    runCatching {
                        setPictureInPictureParams(
                            buildSystemPipParams(
                                aspectRatio = active?.aspectRatio ?: PipGeometryMath.DEFAULT_ASPECT_RATIO,
                                autoEnter = active != null,
                            ),
                        )
                    }
                }
            }

            val themeMode = runCatching { ThemeMode.valueOf(prefs.themeMode) }
                .getOrDefault(ThemeMode.DARK)
            val layoutDirection = if (prefs.language == "en") {
                androidx.compose.ui.unit.LayoutDirection.Ltr
            } else {
                androidx.compose.ui.unit.LayoutDirection.Rtl
            }

            AlaisaiTheme(
                themeMode = themeMode,
                dynamicColor = prefs.dynamicColors,
                layoutDirection = layoutDirection,
            ) {
                val activePipSession = pipState.session
                ProvideAlaisaiHostBarInsets {
                    if (!(isInSystemPip && activePipSession != null)) {
                        AlaisaiMainShell(
                            prefs = prefs,
                            onEnterPip = { enterPipSafely() },
                            enterVerifiedTrigger = enterVerifiedTrigger,
                            onConsumeEnterVerified = { enterVerifiedTrigger = 0 },
                        )
                    }
                    if (activePipSession != null) {
                        GlobalPipOverlay(
                            session = activePipSession,
                            muted = pipState.muted,
                            isInSystemPip = isInSystemPip,
                            videoPlayerFactory = videoPlayerFactory,
                            onPlaybackChanged = globalPipController::updatePlayback,
                            onEnterSystemPip = { enterPipSafely() },
                            onClose = globalPipController::close,
                        )
                    }
                    if (showSplash && !isInSystemPip) {
                        AlaisaiSplashOverlay(
                            onFinished = {
                                showSplash = false
                                runCatching {
                                    (application as? AlaisaiApp)?.updateCoordinator?.markUiRenderedSafe(
                                        elapsedSinceStartMs = System.currentTimeMillis() - launchStartedAtMs,
                                        uiAnchorVisible = true,
                                    )
                                }
                            },
                        )
                    }
                    if (showNotificationRationale && !showSplash && !isInSystemPip) {
                        val isEnglish = prefs.language == "en"
                        AlertDialog(
                            onDismissRequest = {
                                showNotificationRationale = false
                                markNotificationRationaleDismissed()
                            },
                            title = {
                                Text(
                                    text = if (isEnglish) "Enable notifications" else "تفعيل الإشعارات",
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                            text = {
                                Text(
                                    text = if (isEnglish) {
                                        "Allow notifications to receive new device login alerts, owner review requests, and background sync conflict notices."
                                    } else {
                                        "اسمح بالإشعارات لتصلك تنبيهات الدخول من جهاز جديد، وطلبات اعتماد المالك، وإشعارات تعارض المزامنة في الخلفية."
                                    },
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        showNotificationRationale = false
                                        markNotificationRationaleDismissed()
                                        requestNotificationPermissionIfNeeded()
                                    },
                                ) {
                                    Text(
                                        text = if (isEnglish) "Enable" else "تفعيل",
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        showNotificationRationale = false
                                        markNotificationRationaleDismissed()
                                    },
                                ) {
                                    Text(text = if (isEnglish) "Later" else "لاحقاً")
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeDeviceActionIntent(intent)
        consumeOAuthRedirectIntent(intent)
    }

    private fun consumeOAuthRedirectIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme.equals("io.github.bakil309275.alaisai", ignoreCase = true) &&
            data.path == "/oauth2redirect"
        ) {
            OAuthRedirectBus.emit(data.toString())
            intent.data = null
        }
    }

    private fun consumeDeviceActionIntent(intent: Intent?) {
        val action = intent?.getStringExtra(AlaisaiFirebaseMessagingService.EXTRA_DEVICE_ACTION)
        if (action == AlaisaiFirebaseMessagingService.ACTION_ENTER_VERIFIED_DEVICE) {
            enterVerifiedTrigger += 1
            intent.removeExtra(AlaisaiFirebaseMessagingService.EXTRA_DEVICE_ACTION)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !supportsSystemPip()) return
        val active = globalPipController.promoteCandidateToPipIfNeeded() ?: return
        enterPipSafely(active.aspectRatio)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInSystemPip = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            globalPipController.promoteCandidateToPipIfNeeded()
        }
    }

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private fun markNotificationRationaleDismissed() {
        getSharedPreferences(NotificationPermissionPolicy.PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putBoolean(NotificationPermissionPolicy.KEY_NOTIF_RATIONALE_DISMISSED, true)
            .apply()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun syncFcmTokenSafely() {
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    lifecycleScope.launch {
                        fcmTokenRegistrar.registerToken(token)
                    }
                }
            }
        }
    }

    private fun supportsSystemPip(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildSystemPipParams(aspectRatio: Float, autoEnter: Boolean): PictureInPictureParams {
        val (num, den) = PipGeometryMath.clampAspectRatioForSystemPip(aspectRatio)
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(num, den))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }

    private fun enterPipSafely(explicitRatio: Float? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val session = globalPipController.promoteCandidateToPipIfNeeded()
        val ratio = explicitRatio ?: session?.aspectRatio ?: PipGeometryMath.DEFAULT_ASPECT_RATIO
        runCatching {
            enterPictureInPictureMode(buildSystemPipParams(ratio, autoEnter = session != null))
        }
    }
}
