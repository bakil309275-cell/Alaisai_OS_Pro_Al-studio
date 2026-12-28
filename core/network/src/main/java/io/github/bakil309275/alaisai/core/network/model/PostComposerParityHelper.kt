package io.github.bakil309275.alaisai.core.network.model

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin helper matching `src/community.js` post composer destinations (`platform`, `addon:*`,
 * `group:*`, `page:*`) and external share pages (`PAGE_T`, max 8 HTTPS links).
 */
@Serializable
data class ExternalPageEntry(
    val id: String,
    val type: String,
    val name: String,
    val url: String,
)

data class PostDestinationOption(
    val key: String,
    val label: String,
    val kind: Kind,
    val url: String = "",
) {
    enum class Kind {
        PLATFORM,
        ADDON,
        GROUP,
        EXTERNAL_PAGE,
    }
}

object PostComposerParityHelper {
    const val KEY_PLATFORM = "platform"
    const val PREFIX_ADDON = "addon:"
    const val PREFIX_GROUP = "group:"
    const val PREFIX_PAGE = "page:"
    const val MAX_EXTERNAL_PAGES = 8
    const val MAX_PAGE_NAME_LEN = 30
    const val MAX_PAGE_URL_LEN = 300

    val EXTERNAL_PAGE_TYPES: List<Pair<String, String>> = listOf(
        "facebook" to "فيسبوك",
        "whatsapp" to "واتساب",
        "telegram" to "تلغرام",
        "instagram" to "انستغرام",
        "x" to "إكس",
        "youtube" to "يوتيوب",
        "tiktok" to "تيك توك",
        "site" to "موقع أو صفحة أخرى",
    )

    fun pageTypeLabel(type: String): String =
        EXTERNAL_PAGE_TYPES.firstOrNull { it.first == type }?.second ?: "صفحة"

    fun isValidHttpsUrl(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.length !in 10..MAX_PAGE_URL_LEN) return false
        return clean.startsWith("https://", ignoreCase = true) && !clean.any { it.isWhitespace() }
    }

    fun buildDestinations(
        addons: List<Pair<String, String>>,
        groups: List<Pair<Int, String>>,
        externalPages: List<ExternalPageEntry>,
    ): List<PostDestinationOption> = buildList {
        add(
            PostDestinationOption(
                key = KEY_PLATFORM,
                label = "🌐 منصة العيسائي برو",
                kind = PostDestinationOption.Kind.PLATFORM,
            ),
        )
        addons.distinctBy { it.first }.forEach { (id, name) ->
            val cleanId = id.trim()
            if (cleanId.isNotEmpty()) {
                add(
                    PostDestinationOption(
                        key = "$PREFIX_ADDON$cleanId",
                        label = name.trim().ifBlank { cleanId },
                        kind = PostDestinationOption.Kind.ADDON,
                    ),
                )
            }
        }
        groups.distinctBy { it.first }.forEach { (gid, name) ->
            if (gid > 0) {
                add(
                    PostDestinationOption(
                        key = "$PREFIX_GROUP$gid",
                        label = "🔒 ${name.trim().ifBlank { "#$gid" }}",
                        kind = PostDestinationOption.Kind.GROUP,
                    ),
                )
            }
        }
        externalPages.take(MAX_EXTERNAL_PAGES).forEach { page ->
            add(
                PostDestinationOption(
                    key = "$PREFIX_PAGE${page.id}",
                    label = "🔗 ${page.name.ifBlank { pageTypeLabel(page.type) }}",
                    kind = PostDestinationOption.Kind.EXTERNAL_PAGE,
                    url = page.url,
                ),
            )
        }
    }

    /**
     * Matches `src/community.js:419-421`: selecting a private group makes it exclusive
     * (cannot simultaneously post to platform/addons/external pages or another group).
     * Selecting a non-group scope automatically deselects any private group.
     */
    fun toggleDestination(
        current: Set<String>,
        key: String,
    ): Pair<Set<String>, Boolean> {
        if (key in current) {
            return (current - key) to false
        }
        val isGroup = key.startsWith(PREFIX_GROUP)
        return if (isGroup) {
            setOf(key) to true
        } else {
            (current.filterNot { it.startsWith(PREFIX_GROUP) }.toSet() + key) to false
        }
    }

    fun splitServerAndExternal(
        selectedKeys: Set<String>,
        externalPages: List<ExternalPageEntry>,
    ): Pair<List<String>, List<ExternalPageEntry>> {
        val serverScopes = selectedKeys.filter {
            it == KEY_PLATFORM || it.startsWith(PREFIX_ADDON) || it.startsWith(PREFIX_GROUP)
        }
        val selectedPages = externalPages.filter { "$PREFIX_PAGE${it.id}" in selectedKeys }
        return serverScopes to selectedPages
    }

    fun buildShareableText(text: String, link: String): String = buildString {
        val cleanText = text.trim()
        val cleanLink = link.trim()
        if (cleanText.isNotEmpty()) append(cleanText)
        if (cleanLink.isNotEmpty() && isValidHttpsUrl(cleanLink)) {
            if (isNotEmpty()) append("\n")
            append(cleanLink)
        }
    }
}
