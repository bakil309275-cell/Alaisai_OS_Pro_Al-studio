package io.github.bakil309275.alaisai.feature.compat

/**
 * Module skeleton for `:feature:compat-runtime` (Step 2).
 *
 * Dedicated sandboxed compatibility runtime for the 8 legacy HTML/CSS/JS/WOFF2 add-ons ONLY.
 * Core Alaisai OS Pro screens remain 100% native Jetpack Compose.
 *
 * Planned hardening (Phase 4):
 * - Virtual HTTPS origin via `WebViewAssetLoader`
 * - Typed `WebMessageListener` bridge (`Alaisai.file/files/get/set/remove/keys/toast`)
 * - Strict CSP, `allowFileAccess = false`, `allowContentAccess = false`, mixed content disabled
 * - Network blocking by default and isolated per-addon storage
 */
object CompatRuntimeContract {
    const val MODULE_NAME = ":feature:compat-runtime"
    const val STATUS = "phase-7b-sandbox-runtime"
    const val VIRTUAL_ORIGIN_HOST = "addons.alaisai.internal"
    const val MAX_BRIDGE_MESSAGE_CHARS = 300_000
    const val MAX_KV_BYTES_PER_ADDON = 256 * 1024
    const val MAX_KV_KEYS_PER_ADDON = 200
}
