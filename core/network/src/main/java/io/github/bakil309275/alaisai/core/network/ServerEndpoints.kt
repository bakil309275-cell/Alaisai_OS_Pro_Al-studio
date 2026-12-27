package io.github.bakil309275.alaisai.core.network

/**
 * Verified server URLs extracted from `/control/channel.json` and `/src/cloud.js`.
 * Keep in sync with remote `channel.json` updates without modifying the Worker server.
 */
object ServerEndpoints {
    const val PRIMARY_API = "https://alaisai-pro-api.bakil309275.workers.dev/"
    const val FALLBACK_RELAY = "https://alaisai-relay-vercel-v2-6hoz.vercel.app/"
    const val ALAISAI_CLOUD_API = "https://alaisai-cloud.bakil309275.workers.dev/api/"

    val apiFailoverList: List<String> = listOf(PRIMARY_API, FALLBACK_RELAY)

    fun avatarUrl(userId: Int, avatarVersion: Long, baseUrl: String = PRIMARY_API): String {
        val cleanBase = baseUrl.trimEnd('/')
        return "$cleanBase/v1/u/$userId/av?v=$avatarVersion"
    }

    fun fileStreamUrl(fileId: String, baseUrl: String = PRIMARY_API): String {
        val cleanBase = baseUrl.trimEnd('/')
        return "$cleanBase/v1/files/$fileId"
    }

    fun fileChunkUrl(fileId: String, chunkIndex: Int, baseUrl: String = PRIMARY_API): String {
        val cleanBase = baseUrl.trimEnd('/')
        return "$cleanBase/v1/files/$fileId/$chunkIndex"
    }

    fun fileMetaUrl(fileId: String, baseUrl: String = PRIMARY_API): String {
        val cleanBase = baseUrl.trimEnd('/')
        return "$cleanBase/v1/files/$fileId?meta=1"
    }
}
