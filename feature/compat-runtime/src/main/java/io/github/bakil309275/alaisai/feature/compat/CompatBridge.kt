package io.github.bakil309275.alaisai.feature.compat

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

/**
 * Typed JSON RPC protocol used over `WebViewCompat.addWebMessageListener` (zero `@JavascriptInterface`).
 *
 * Strictly exposes only the 7 legacy add-on API methods from `src/addons.js`:
 * `file`, `files`, `get`, `set`, `remove`, `keys`, `toast`.
 */
object CompatBridgeProtocol {
    const val JS_PORT_NAME = "__alaisaiBridgePort"

    val ALLOWED_METHODS = setOf("file", "files", "get", "set", "remove", "keys", "toast")
    val VALID_KEY_RE = Regex("^[\\w.:-]{1,64}$")

    @Serializable
    data class BridgeRequest(
        val id: String = "",
        val method: String = "",
        val path: String? = null,
        val key: String? = null,
        val value: String? = null,
        val message: String? = null,
    )

    @Serializable
    data class BridgeResponse(
        val id: String,
        val ok: Boolean,
        val result: JsonElement = JsonNull,
        val error: String? = null,
    )

    /**
     * Generates the hardened `window.Alaisai` JavaScript shim communicating strictly over [JS_PORT_NAME].
     */
    fun buildClientShimJs(): String = """
        <script>(function(){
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
            toast: function(msg) { return call({ method: 'toast', message: String(msg || '').slice(0, 240) }); }
          };
          Object.freeze(api);
          Object.defineProperty(window, 'Alaisai', { value: api, writable: false, configurable: false });
        })();</script>
    """.trimIndent()
}

/**
 * Pure JVM dispatcher enforcing origin verification, method allowlisting, path confinement,
 * key/size limits, and strict per-add-on storage isolation.
 */
class CompatBridgeDispatcher(
    private val bundle: CompatSandboxBundle,
    private val kvStore: CompatKvStore,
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
            else -> encodeError(req.id, "method-not-allowed")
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
