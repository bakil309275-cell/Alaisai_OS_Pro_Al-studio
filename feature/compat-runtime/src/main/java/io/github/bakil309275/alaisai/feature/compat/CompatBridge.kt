package io.github.bakil309275.alaisai.feature.compat

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

/**
 * Validated request to print sanitized HTML or plain text from an isolated add-on.
 * Always requires explicit user confirmation before launching Android's [android.print.PrintManager].
 */
data class CompatPrintRequest(
    val title: String,
    val content: String,
    val isHtml: Boolean,
)

/**
 * Validated request to share text or a sanitized cached file from an isolated add-on.
 * Always requires explicit user confirmation before launching Android's system share sheet.
 */
data class CompatShareRequest(
    val title: String,
    val text: String,
    val fileName: String? = null,
    val mimeType: String = "text/plain",
    val base64Bytes: String? = null,
)

/**
 * Isolated per-add-on vault port invoked only when [CompatSandboxBundle.allowVault] is `true`.
 * Implementations MUST strictly confine every entry inside [namespace] (`addon:<id>`).
 */
interface CompatVaultPort {
    suspend fun listKeys(namespace: String): List<String>
    suspend fun getText(namespace: String, key: String): String?
    suspend fun putText(namespace: String, key: String, name: String, value: String): Boolean
    suspend fun delete(namespace: String, key: String): Boolean
}

/**
 * Host callbacks for capability-gated `print` and `share` requests.
 */
interface CompatHostActionHandler {
    fun requestPrint(request: CompatPrintRequest)
    fun requestShare(request: CompatShareRequest)
}

/**
 * Typed JSON RPC protocol used over `WebViewCompat.addWebMessageListener` (zero `@JavascriptInterface`).
 *
 * Core methods (`file`, `files`, `get`, `set`, `remove`, `keys`, `toast`) are always available.
 * Extended capability methods (`print`, `share`, `vault`) are **strictly default-deny** and require
 * explicit per-bundle permission flags on [CompatSandboxBundle] plus strict payload validation.
 */
object CompatBridgeProtocol {
    const val JS_PORT_NAME = "__alaisaiBridgePort"

    val CORE_METHODS = setOf("file", "files", "get", "set", "remove", "keys", "toast")
    val EXTENDED_METHODS = setOf("print", "share", "vault")
    val ALLOWED_METHODS = CORE_METHODS + EXTENDED_METHODS
    val VALID_KEY_RE = Regex("^[\\w.:-]{1,64}$")

    const val MAX_PRINT_CHARS = 64 * 1024
    const val MAX_SHARE_TEXT_CHARS = 16 * 1024
    const val MAX_SHARE_FILE_BYTES = 2 * 1024 * 1024
    const val MAX_VAULT_TEXT_BYTES = 128 * 1024
    const val MAX_TITLE_CHARS = 80
    private val SAFE_SHARE_MIMES = setOf(
        "text/plain",
        "text/csv",
        "application/json",
        "application/pdf",
        "image/png",
        "image/jpeg",
    )
    private val UNSAFE_FILE_CHARS_RE = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")
    private val VAULT_OPS = setOf("list", "get", "put", "delete")

    @Serializable
    data class BridgeRequest(
        val id: String = "",
        val method: String = "",
        val path: String? = null,
        val key: String? = null,
        val value: String? = null,
        val message: String? = null,
        val title: String? = null,
        val content: String? = null,
        val isHtml: Boolean? = null,
        val fileName: String? = null,
        val mimeType: String? = null,
        val base64: String? = null,
        val op: String? = null,
    )

    @Serializable
    data class BridgeResponse(
        val id: String,
        val ok: Boolean,
        val result: JsonElement = JsonNull,
        val error: String? = null,
    )

    const val SHIM_ATTR_VALUE = "alaisai-sandbox-shim-v1"

    fun isAllowedShareMime(rawMime: String): Boolean =
        rawMime.trim().lowercase() in SAFE_SHARE_MIMES

    fun sanitizeShareFileName(rawName: String): String? {
        val clean = rawName.trim()
            .replace(UNSAFE_FILE_CHARS_RE, "_")
            .take(80)
        if (clean.isBlank() || clean == "." || clean == ".." || ".." in clean) return null
        return clean
    }

    fun isAllowedVaultOp(op: String): Boolean = op in VAULT_OPS

    /**
     * Generates the hardened `window.Alaisai` JavaScript shim communicating strictly over [JS_PORT_NAME].
     */
    fun buildClientShimJs(): String = """
        <script data-alaisai-shim="$SHIM_ATTR_VALUE">(function(){
          'use strict';
          if (window.Alaisai && window.Alaisai.__nativeSandbox) return;
          var seq = 0, pending = Object.create(null);
          var port = window.$JS_PORT_NAME;
          function call(payload) {
            return new Promise(function(resolve, reject) {
              if (!port || typeof port.postMessage !== 'function') {
                return reject(new Error('bridge-unavailable'));
              }
              var id = 'm' + (++seq);
              payload.id = id;
              pending[id] = { resolve: resolve, reject: reject };
              try { port.postMessage(JSON.stringify(payload)); }
              catch (e) { delete pending[id]; reject(e); }
            });
          }
          if (port && typeof port.addEventListener === 'function') {
            port.addEventListener('message', function(ev) {
              var msg;
              try { msg = JSON.parse(ev.data); } catch (_) { return; }
              if (!msg || !msg.id || !pending[msg.id]) return;
              var slot = pending[msg.id];
              delete pending[msg.id];
              if (msg.ok) slot.resolve(msg.result);
              else slot.reject(new Error(msg.error || 'bridge-error'));
            });
          }
          var api = {
            __nativeSandbox: true,
            file: function(p) { return call({ method: 'file', path: String(p || '') }); },
            files: function() { return call({ method: 'files' }); },
            get: function(k) { return call({ method: 'get', key: String(k || '') }); },
            set: function(k, v) { return call({ method: 'set', key: String(k || ''), value: typeof v === 'string' ? v : JSON.stringify(v) }); },
            remove: function(k) { return call({ method: 'remove', key: String(k || '') }); },
            keys: function() { return call({ method: 'keys' }); },
            toast: function(msg) { return call({ method: 'toast', message: String(msg || '').slice(0, 240) }); },
            print: function(opts) {
              var o = opts || {};
              return call({ method: 'print', title: String(o.title || ''), content: String(o.content || ''), isHtml: !!o.isHtml });
            },
            share: function(opts) {
              var o = opts || {};
              return call({ method: 'share', title: String(o.title || ''), content: String(o.text || o.content || ''), fileName: o.fileName ? String(o.fileName) : null, mimeType: o.mimeType ? String(o.mimeType) : null, base64: o.base64 ? String(o.base64) : null });
            },
            vault: {
              list: function() { return call({ method: 'vault', op: 'list' }); },
              get: function(k) { return call({ method: 'vault', op: 'get', key: String(k || '') }); },
              put: function(k, v, name) { return call({ method: 'vault', op: 'put', key: String(k || ''), value: typeof v === 'string' ? v : JSON.stringify(v), fileName: name ? String(name) : null }); },
              remove: function(k) { return call({ method: 'vault', op: 'delete', key: String(k || '') }); }
            }
          };
          Object.freeze(api.vault);
          Object.freeze(api);
          Object.defineProperty(window, 'Alaisai', { value: api, writable: false, configurable: false });
        })();</script>
    """.trimIndent()
}

/**
 * Pure JVM dispatcher enforcing origin verification, method allowlisting, per-bundle capability checks,
 * path confinement, key/size/MIME limits, and strict per-add-on storage isolation.
 */
class CompatBridgeDispatcher(
    private val bundle: CompatSandboxBundle,
    private val kvStore: CompatKvStore,
    private val hostActionHandler: CompatHostActionHandler? = null,
    private val vaultPort: CompatVaultPort? = null,
    private val onToast: (String) -> Unit,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
    }

    private val fileMap: Map<String, CompatSandboxFile> =
        bundle.files.associateBy { it.name }

    private val readableFileNames: List<String> =
        bundle.files
            .map { it.name }
            .filter { it != "manifest.json" && !it.endsWith("/.gitkeep") && it != ".gitkeep" }
            .sorted()

    init {
        bundle.requireVerified()
    }

    /**
     * Handles an incoming message from `WebMessageListener`.
     * Rejects any message from a mismatched origin, non-main frame, unknown method, or oversized payload.
     */
    suspend fun handleMessage(
        rawMessage: String,
        sourceOrigin: String,
        isMainFrame: Boolean,
    ): String {
        if (!isMainFrame) {
            return encodeError("", "subframe-blocked")
        }
        if (sourceOrigin.lowercase() != bundle.virtualOrigin.lowercase()) {
            return encodeError("", "origin-rejected")
        }
        if (rawMessage.length > CompatRuntimeContract.MAX_BRIDGE_MESSAGE_CHARS) {
            return encodeError("", "message-too-large")
        }
        val req = runCatching {
            json.decodeFromString(CompatBridgeProtocol.BridgeRequest.serializer(), rawMessage)
        }.getOrElse {
            return encodeError("", "invalid-request")
        }
        if (req.id.isBlank() || req.id.length > 32) {
            return encodeError("", "invalid-id")
        }
        if (req.method !in CompatBridgeProtocol.ALLOWED_METHODS) {
            return encodeError(req.id, "method-not-allowed")
        }

        val ns = bundle.storageNamespace
        return when (req.method) {
            "file" -> handleFile(req)
            "files" -> encodeOk(req.id, buildJsonArray { readableFileNames.forEach { add(JsonPrimitive(it)) } })
            "get" -> handleGet(req, ns)
            "set" -> handleSet(req, ns)
            "remove" -> handleRemove(req, ns)
            "keys" -> encodeOk(req.id, buildJsonArray { kvStore.keys(ns).forEach { add(JsonPrimitive(it)) } })
            "toast" -> {
                val clean = (req.message ?: "").trim().take(240)
                if (clean.isNotEmpty()) onToast(clean)
                encodeOk(req.id, JsonPrimitive(true))
            }
            "print" -> handlePrint(req)
            "share" -> handleShare(req)
            "vault" -> handleVault(req, ns)
            else -> encodeError(req.id, "method-not-allowed")
        }
    }

    private fun handlePrint(req: CompatBridgeProtocol.BridgeRequest): String {
        if (!bundle.allowPrint) return encodeError(req.id, "permission-denied")
        val handler = hostActionHandler ?: return encodeError(req.id, "print-unavailable")
        val content = req.content.orEmpty()
        if (content.isBlank()) return encodeError(req.id, "empty-content")
        if (content.length > CompatBridgeProtocol.MAX_PRINT_CHARS) {
            return encodeError(req.id, "content-too-large")
        }
        val title = req.title.orEmpty().trim()
            .ifBlank { bundle.manifest.name }
            .take(CompatBridgeProtocol.MAX_TITLE_CHARS)
        handler.requestPrint(
            CompatPrintRequest(
                title = title,
                content = content,
                isHtml = req.isHtml == true,
            ),
        )
        return encodeOk(req.id, JsonPrimitive(true))
    }

    private fun handleShare(req: CompatBridgeProtocol.BridgeRequest): String {
        if (!bundle.allowShare) return encodeError(req.id, "permission-denied")
        val handler = hostActionHandler ?: return encodeError(req.id, "share-unavailable")
        val title = req.title.orEmpty().trim()
            .ifBlank { bundle.manifest.name }
            .take(CompatBridgeProtocol.MAX_TITLE_CHARS)
        val text = req.content.orEmpty().take(CompatBridgeProtocol.MAX_SHARE_TEXT_CHARS)
        val rawB64 = req.base64?.trim()?.takeIf { it.isNotEmpty() }

        if (rawB64 != null) {
            val mime = req.mimeType?.trim()?.lowercase().orEmpty()
            if (!CompatBridgeProtocol.isAllowedShareMime(mime)) {
                return encodeError(req.id, "unsupported-mime-type")
            }
            val safeFileName = CompatBridgeProtocol.sanitizeShareFileName(req.fileName.orEmpty())
                ?: return encodeError(req.id, "invalid-file-name")
            // Fast upper-bound estimate before decoding base64 to guard RAM.
            val estimatedBytes = (rawB64.length.toLong() * 3L) / 4L
            if (estimatedBytes > CompatBridgeProtocol.MAX_SHARE_FILE_BYTES.toLong()) {
                return encodeError(req.id, "file-too-large")
            }
            handler.requestShare(
                CompatShareRequest(
                    title = title,
                    text = text,
                    fileName = safeFileName,
                    mimeType = mime,
                    base64Bytes = rawB64,
                ),
            )
            return encodeOk(req.id, JsonPrimitive(true))
        }

        if (text.isBlank()) return encodeError(req.id, "empty-content")
        handler.requestShare(
            CompatShareRequest(
                title = title,
                text = text,
                mimeType = "text/plain",
            ),
        )
        return encodeOk(req.id, JsonPrimitive(true))
    }

    private suspend fun handleVault(req: CompatBridgeProtocol.BridgeRequest, ns: String): String {
        if (!bundle.allowVault) return encodeError(req.id, "permission-denied")
        val port = vaultPort ?: return encodeError(req.id, "vault-unavailable")
        val op = req.op.orEmpty().trim().lowercase()
        if (!CompatBridgeProtocol.isAllowedVaultOp(op)) {
            return encodeError(req.id, "invalid-vault-op")
        }
        return when (op) {
            "list" -> {
                val keys = port.listKeys(ns)
                encodeOk(req.id, buildJsonArray { keys.forEach { add(JsonPrimitive(it)) } })
            }
            "get" -> {
                val key = req.key?.takeIf { CompatBridgeProtocol.VALID_KEY_RE.matches(it) }
                    ?: return encodeError(req.id, "invalid-key")
                val value = port.getText(ns, key)
                encodeOk(req.id, value?.let { JsonPrimitive(it) } ?: JsonNull)
            }
            "put" -> {
                val key = req.key?.takeIf { CompatBridgeProtocol.VALID_KEY_RE.matches(it) }
                    ?: return encodeError(req.id, "invalid-key")
                val value = req.value ?: ""
                if (value.toByteArray(Charsets.UTF_8).size > CompatBridgeProtocol.MAX_VAULT_TEXT_BYTES) {
                    return encodeError(req.id, "vault-entry-too-large")
                }
                val safeName = CompatBridgeProtocol.sanitizeShareFileName(req.fileName.orEmpty()) ?: key
                val ok = port.putText(ns, key, safeName, value)
                encodeOk(req.id, buildJsonObject { put("saved", JsonPrimitive(ok)) })
            }
            "delete" -> {
                val key = req.key?.takeIf { CompatBridgeProtocol.VALID_KEY_RE.matches(it) }
                    ?: return encodeError(req.id, "invalid-key")
                val ok = port.delete(ns, key)
                encodeOk(req.id, JsonPrimitive(ok))
            }
            else -> encodeError(req.id, "invalid-vault-op")
        }
    }

    private fun handleFile(req: CompatBridgeProtocol.BridgeRequest): String {
        val rawPath = req.path ?: return encodeError(req.id, "missing-path")
        val normalized = CompatSecurityPolicy.normalizeAndValidateAssetPath(rawPath)
            ?: return encodeError(req.id, "path-blocked")
        if (normalized == "manifest.json") {
            return encodeError(req.id, "file-restricted")
        }
        val file = fileMap[normalized] ?: return encodeOk(req.id, JsonNull)
        val payload = if (file.isBinary) {
            "data:${CompatSecurityPolicy.mimeTypeFor(file.name)};base64,${file.content}"
        } else {
            file.content
        }
        return encodeOk(req.id, JsonPrimitive(payload))
    }

    private suspend fun handleGet(req: CompatBridgeProtocol.BridgeRequest, ns: String): String {
        val key = req.key?.takeIf { CompatBridgeProtocol.VALID_KEY_RE.matches(it) }
            ?: return encodeError(req.id, "invalid-key")
        val value = kvStore.get(ns, key)
        return encodeOk(req.id, value?.let { JsonPrimitive(it) } ?: JsonNull)
    }

    private suspend fun handleSet(req: CompatBridgeProtocol.BridgeRequest, ns: String): String {
        val key = req.key?.takeIf { CompatBridgeProtocol.VALID_KEY_RE.matches(it) }
            ?: return encodeError(req.id, "invalid-key")
        val value = req.value ?: ""
        val existingKeys = kvStore.keys(ns)
        if (key !in existingKeys && existingKeys.size >= CompatRuntimeContract.MAX_KV_KEYS_PER_ADDON) {
            return encodeError(req.id, "kv-key-limit")
        }
        val currentBytes = existingKeys
            .filter { it != key }
            .sumOf { (kvStore.get(ns, it)?.toByteArray(Charsets.UTF_8)?.size ?: 0) }
        val nextBytes = currentBytes + value.toByteArray(Charsets.UTF_8).size
        if (nextBytes > CompatRuntimeContract.MAX_KV_BYTES_PER_ADDON) {
            return encodeError(req.id, "kv-quota-exceeded")
        }
        kvStore.set(ns, key, value)
        return encodeOk(req.id, JsonPrimitive(true))
    }

    private suspend fun handleRemove(req: CompatBridgeProtocol.BridgeRequest, ns: String): String {
        val key = req.key?.takeIf { CompatBridgeProtocol.VALID_KEY_RE.matches(it) }
            ?: return encodeError(req.id, "invalid-key")
        kvStore.remove(ns, key)
        return encodeOk(req.id, JsonPrimitive(true))
    }

    private fun encodeOk(id: String, result: JsonElement): String =
        json.encodeToString(CompatBridgeProtocol.BridgeResponse(id = id, ok = true, result = result))

    private fun encodeError(id: String, error: String): String =
        json.encodeToString(CompatBridgeProtocol.BridgeResponse(id = id, ok = false, error = error))
}
