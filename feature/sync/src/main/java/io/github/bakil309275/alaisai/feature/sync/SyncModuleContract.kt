package io.github.bakil309275.alaisai.feature.sync

/**
 * Module skeleton for `:feature:sync` (Step 2).
 *
 * Planned parity scope (see `/android-native/PARITY_MATRIX.md`):
 * - `src/sync.js`: encrypted GitHub Contents sync (`alaisai-cloud` v1 wrapping `alaisai-backup` v2)
 *   with SHA conflict detection and WorkManager scheduling
 * - `src/gitflash.js`: atomic Git Data API commits (`trees`/`blobs`/`commits`/`refs`)
 * - `src/repo-addons.js`: opt-in unencrypted `addons/` mirroring with explicit user warning
 * - `src/mirror.js`: primary/mirror storage policy across local vault, Alaisai Cloud, WebDAV, GDrive, SAF
 *
 * No implementation logic is placed here yet; full implementation starts in Step 3.
 */
object SyncModuleContract {
    const val MODULE_NAME = ":feature:sync"
    const val STATUS = "phase-8-sync-gitflash-mirror"
    const val CLOUD_FORMAT = "alaisai-cloud"
    const val CLOUD_VERSION = 1
    const val BASELINE_APP_VERSION = "2.33.2"
    const val GITHUB_API_BASE = "https://api.github.com"
    const val GITHUB_API_VERSION = "2022-11-28"
}
