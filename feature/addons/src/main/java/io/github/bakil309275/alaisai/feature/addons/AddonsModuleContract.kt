package io.github.bakil309275.alaisai.feature.addons

/**
 * Module skeleton for `:feature:addons` (Step 2).
 *
 * Planned parity scope (see `/android-native/PARITY_MATRIX.md`):
 * - `src/addons.js`: `.alaisai-addon.json` package validator (`MAX_FILES=300`, `MAX_FILE=500KB`,
 *   `MAX_BIN=4.2MB`, `MAX_TOTAL=14MB`, `B64_RE`, path traversal guard) and package storage
 * - `src/catalog.js`: catalog download/install/update/uninstall pipeline
 * - Future Native Plugin SDK contract for new Kotlin/Compose add-ons
 *
 * Legacy HTML/CSS/JS/WOFF2 execution is delegated strictly to `:feature:compat-runtime`.
 */
object AddonsModuleContract {
    const val MODULE_NAME = ":feature:addons"
    const val STATUS = "phase-7c-native-plugin-sdk"
    const val NATIVE_PLUGIN_SDK_API_VERSION = 1
    const val MAX_FILES = 300
    const val MAX_FILE_CHARS = 500_000
    const val MAX_BIN_CHARS = 4_200_000
    const val MAX_TOTAL_CHARS = 14_000_000
}
