package io.github.bakil309275.alaisai.feature.explorer

/**
 * Module contract for `:feature:explorer` (Batch 9).
 *
 * Parity scope (see `/android-native/PARITY_MATRIX.md`):
 * - `src/explorer.js`: [ExplorerModels], [ExplorerController], [ExplorerScreen] over Vault (`filesDir/vault/` + Room v3) and SAF
 * - `src/tree.js`: [TreeOperations] + collapsible 5-level hierarchy Composable
 * - `src/unzip.js`: [SafeZipExtractor] (`ZipInputStream` with Zip Slip and zip-bomb limits)
 * - `src/vault.js`: consumes `VaultStorageEngine` from `:feature:addons` without duplicating storage logic
 */
object ExplorerModuleContract {
    const val MODULE_NAME = ":feature:explorer"
    const val STATUS = "implemented"
}
