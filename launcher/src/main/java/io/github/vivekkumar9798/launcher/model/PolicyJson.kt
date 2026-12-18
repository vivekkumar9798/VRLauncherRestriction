package io.github.vivekkumar9798.launcher.model

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * The JSON form of a [LockPolicy]:
 *
 * ```
 * {
 *   "version": 1,
 *   "allowedApps": ["com.google.android.calculator"],
 *   "helperApps": [],
 *   "features": { "camera": false, "sms": true, ... }
 * }
 * ```
 */
internal object PolicyJson {
    const val VERSION = 1

    private const val KEY_VERSION = "version"
    private const val KEY_ALLOWED = "allowedApps"
    private const val KEY_HELPERS = "helperApps"
    private const val KEY_FEATURES = "features"
    private val TOP_KEYS = setOf(KEY_VERSION, KEY_ALLOWED, KEY_HELPERS, KEY_FEATURES)

    fun write(policy: LockPolicy): String {
        val features = JSONObject()
        for (feature in PolicyFeature.entries) features.put(feature.key, feature.isOn(policy))
        return JSONObject()
            .put(KEY_VERSION, VERSION)
            .put(KEY_ALLOWED, JSONArray(policy.allowedApps.sorted()))
            .put(KEY_HELPERS, JSONArray(policy.helperApps.sorted()))
            .put(KEY_FEATURES, features)
            .toString(2)
    }

    fun read(json: String): LockPolicy {
        val root = try {
            JSONObject(json)
        } catch (error: JSONException) {
            throw IllegalArgumentException("Not a JSON object: ${error.message}", error)
        }
        refuseUnknown(root, TOP_KEYS, "")

        val version = root.opt(KEY_VERSION)
        require(version == VERSION) { "Unsupported policy version: $version (this library reads $VERSION)" }

        var policy = LockPolicy(
            allowedApps = names(root, KEY_ALLOWED),
            helperApps = names(root, KEY_HELPERS),
        )
        val features = root.opt(KEY_FEATURES) ?: return policy
        require(features is JSONObject) { "'$KEY_FEATURES' must be an object" }
        refuseUnknown(features, PolicyFeature.entries.mapTo(mutableSetOf()) { it.key }, "$KEY_FEATURES.")
        for (feature in PolicyFeature.entries) {
            val value = features.opt(feature.key) ?: continue
            require(value is Boolean) { "'$KEY_FEATURES.${feature.key}' must be true or false" }
            policy = feature.set(policy, value)
        }
        return policy
    }

    private fun names(root: JSONObject, key: String): Set<String> {
        val value = root.opt(key) ?: return emptySet()
        require(value is JSONArray) { "'$key' must be a list of package names" }
        return (0 until value.length()).mapTo(mutableSetOf()) { index ->
            val name = value.get(index)
            require(name is String) { "'$key' must hold only package names" }
            name
        }
    }

    private fun refuseUnknown(json: JSONObject, known: Set<String>, prefix: String) {
        val unknown = json.keys().asSequence().filterNot { it in known }.sorted().toList()
        require(unknown.isEmpty()) { "Unknown keys: ${unknown.joinToString { "'$prefix$it'" }}" }
    }
}
