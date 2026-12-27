package io.github.bakil309275.alaisai.feature.explorer

import java.util.UUID

/**
 * Immutable 5-level hierarchy node matching `src/tree.js` (`{ id, name, c: [] }`).
 */
data class TreeNode(
    val id: String,
    val name: String,
    val children: List<TreeNode> = emptyList(),
)

data class FlatTreeRow(
    val node: TreeNode,
    val depth: Int,
    val parentId: String?,
    val indexInParent: Int,
    val pathNames: List<String>,
)

/**
 * Pure-JVM operations for managing collapsible trees up to 5 levels (`src/tree.js`).
 */
object TreeOperations {
    const val MAX_DEPTH = 5
    const val MAX_NAME_CHARS = 40
    const val MAX_SIBLINGS = 200
    private val VALID_ID_RE = Regex("^[\\w-]{1,32}$")

    fun generateId(): String = "t${UUID.randomUUID().toString().replace("-", "").take(10)}"

    fun clean(nodes: List<TreeNode>, depth: Int = 1, seen: MutableSet<String> = mutableSetOf()): List<TreeNode> {
        if (depth > MAX_DEPTH) return emptyList()
        val out = mutableListOf<TreeNode>()
        for (node in nodes.take(MAX_SIBLINGS)) {
            val trimmed = node.name.trim().take(MAX_NAME_CHARS)
            if (trimmed.isEmpty()) continue
            var id = if (VALID_ID_RE.matches(node.id)) node.id else generateId()
            while (!seen.add(id)) {
                id = generateId()
            }
            out.add(
                TreeNode(
                    id = id,
                    name = trimmed,
                    children = clean(node.children, depth + 1, seen),
                ),
            )
        }
        return out
    }

    fun flatten(
        nodes: List<TreeNode>,
        depth: Int = 1,
        parentId: String? = null,
        path: List<String> = emptyList(),
        out: MutableList<FlatTreeRow> = mutableListOf(),
    ): List<FlatTreeRow> {
        nodes.forEachIndexed { idx, node ->
            val nextPath = path + node.name
            out.add(FlatTreeRow(node = node, depth = depth, parentId = parentId, indexInParent = idx, pathNames = nextPath))
            if (node.children.isNotEmpty()) {
                flatten(node.children, depth + 1, node.id, nextPath, out)
            }
        }
        return out
    }

    fun find(nodes: List<TreeNode>, id: String): FlatTreeRow? =
        flatten(nodes).firstOrNull { it.node.id == id }

    fun descendantIds(node: TreeNode): List<String> =
        listOf(node.id) + node.children.flatMap { descendantIds(it) }

    fun label(nodes: List<TreeNode>, id: String): String =
        find(nodes, id)?.pathNames?.joinToString(" › ").orEmpty()

    fun addNode(
        nodes: List<TreeNode>,
        parentId: String?,
        rawName: String,
    ): Result<List<TreeNode>> {
        val cleanName = rawName.trim().take(MAX_NAME_CHARS)
        if (cleanName.isEmpty()) return Result.failure(ExplorerException("empty_name", "اكتب الاسم أولاً"))

        if (parentId == null) {
            if (nodes.any { it.name == cleanName }) {
                return Result.failure(ExplorerException("duplicate_name", "هذا الاسم موجود في نفس المستوى"))
            }
            if (nodes.size >= MAX_SIBLINGS) {
                return Result.failure(ExplorerException("max_siblings", "بلغت الحد الأقصى للعناصر"))
            }
            return Result.success(nodes + TreeNode(id = generateId(), name = cleanName))
        }

        val target = find(nodes, parentId)
            ?: return Result.failure(ExplorerException("not_found", "العنصر الأب غير موجود"))
        if (target.depth >= MAX_DEPTH) {
            return Result.failure(ExplorerException("max_depth", "بلغت الحد الأقصى: $MAX_DEPTH مستويات"))
        }
        if (target.node.children.any { it.name == cleanName }) {
            return Result.failure(ExplorerException("duplicate_name", "هذا الاسم موجود في نفس المستوى"))
        }
        val updated = mapNode(nodes, parentId) { node ->
            node.copy(children = node.children + TreeNode(id = generateId(), name = cleanName))
        }
        return Result.success(updated)
    }

    fun renameNode(nodes: List<TreeNode>, nodeId: String, rawName: String): Result<List<TreeNode>> {
        val cleanName = rawName.trim().take(MAX_NAME_CHARS)
        if (cleanName.isEmpty()) return Result.failure(ExplorerException("empty_name", "اكتب الاسم أولاً"))
        val row = find(nodes, nodeId)
            ?: return Result.failure(ExplorerException("not_found", "العنصر غير موجود"))
        val siblings = if (row.parentId == null) nodes else find(nodes, row.parentId)?.node?.children.orEmpty()
        if (siblings.any { it.id != nodeId && it.name == cleanName }) {
            return Result.failure(ExplorerException("duplicate_name", "هذا الاسم موجود في نفس المستوى"))
        }
        return Result.success(mapNode(nodes, nodeId) { it.copy(name = cleanName) })
    }

    fun deleteNode(nodes: List<TreeNode>, nodeId: String): List<TreeNode> =
        nodes.filterNot { it.id == nodeId }.map { node ->
            node.copy(children = deleteNode(node.children, nodeId))
        }

    fun moveNode(nodes: List<TreeNode>, nodeId: String, delta: Int): List<TreeNode> {
        val idx = nodes.indexOfFirst { it.id == nodeId }
        if (idx >= 0) {
            val targetIdx = idx + delta
            if (targetIdx !in nodes.indices) return nodes
            val mutable = nodes.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(targetIdx, item)
            return mutable
        }
        return nodes.map { it.copy(children = moveNode(it.children, nodeId, delta)) }
    }

    private fun mapNode(
        nodes: List<TreeNode>,
        targetId: String,
        transform: (TreeNode) -> TreeNode,
    ): List<TreeNode> = nodes.map { node ->
        if (node.id == targetId) transform(node)
        else node.copy(children = mapNode(node.children, targetId, transform))
    }
}
