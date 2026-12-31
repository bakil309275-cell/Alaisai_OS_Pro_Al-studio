package io.github.bakil309275.alaisai.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-process event bus forwarding validated Android OAuth2 PKCE redirect URIs
 * from [io.github.bakil309275.alaisai.MainActivity] to [AlaisaiWorkspaceViewModel].
 */
object OAuthRedirectBus {
    private val _redirects = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val redirects: SharedFlow<String> = _redirects.asSharedFlow()

    fun emit(callbackUri: String) {
        if (callbackUri.startsWith("io.github.bakil309275.alaisai:/oauth2redirect", ignoreCase = true)) {
            _redirects.tryEmit(callbackUri)
        }
    }
}
