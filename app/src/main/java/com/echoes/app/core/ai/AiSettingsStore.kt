package com.echoes.app.core.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AiConnection(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
) {
    val isValid: Boolean get() = name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
}

data class AiSettings(
    val connections: List<AiConnection> = emptyList(),
    val selectedId: String? = null,
) {
    val selected: AiConnection?
        get() = connections.firstOrNull { it.id == selectedId } ?: connections.firstOrNull()

    val isConfigured: Boolean
        get() = selected?.apiKey?.isNotBlank() == true

    companion object {
        const val DEFAULT_BASE_URL = "https://polza.ai/api/v1"
        const val DEFAULT_MODEL = "openai/gpt-4o"
    }
}

interface AiSettingsRepository {
    fun read(): AiSettings

    fun add(connection: AiConnection)

    fun update(connection: AiConnection)

    fun remove(id: String)

    fun select(id: String)
}

class AiSettingsStore(
    context: Context,
    prefsName: String = PREFS_NAME,
    private val keyAlias: String = KEY_ALIAS,
) : AiSettingsRepository {
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun read(): AiSettings {
        val encoded = prefs.getString(KEY_SETTINGS, null)
        if (!encoded.isNullOrBlank()) {
            parse(decrypt(encoded))?.let { return it }
        }
        migrateLegacy()?.let { return it }
        return AiSettings()
    }

    override fun add(connection: AiConnection) {
        val current = read()
        val next = current.copy(
            connections = current.connections + connection,
            selectedId = current.selectedId ?: connection.id,
        )
        persist(next)
    }

    override fun update(connection: AiConnection) {
        val current = read()
        val next = current.copy(
            connections = current.connections.map {
                if (it.id == connection.id) connection else it
            },
        )
        persist(next)
    }

    override fun remove(id: String) {
        val current = read()
        val remaining = current.connections.filterNot { it.id == id }
        val selected = when {
            current.selectedId == id -> remaining.firstOrNull()?.id
            else -> current.selectedId
        }
        persist(current.copy(connections = remaining, selectedId = selected))
    }

    override fun select(id: String) {
        val current = read()
        if (current.connections.any { it.id == id }) {
            persist(current.copy(selectedId = id))
        }
    }

    private fun persist(settings: AiSettings) {
        val json = settings.toJson().toString()
        prefs.edit().putString(KEY_SETTINGS, encrypt(json)).apply()
    }

    private fun migrateLegacy(): AiSettings? {
        val legacyCipher = prefs.getString(KEY_LEGACY_CIPHER, null) ?: return null
        val key = decrypt(legacyCipher)
        if (key.isBlank()) return null
        val model = prefs.getString(KEY_LEGACY_MODEL, null) ?: AiSettings.DEFAULT_MODEL
        val connection = AiConnection(
            id = UUID.randomUUID().toString(),
            name = "Polza AI",
            baseUrl = AiSettings.DEFAULT_BASE_URL,
            apiKey = key,
            model = model,
        )
        val settings = AiSettings(listOf(connection), connection.id)
        persist(settings)
        prefs.edit().remove(KEY_LEGACY_CIPHER).remove(KEY_LEGACY_MODEL).apply()
        return settings
    }

    private fun parse(json: String): AiSettings? = runCatching {
        val root = JSONObject(json)
        val array = root.optJSONArray("connections") ?: JSONArray()
        val connections = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isBlank()) continue
                add(
                    AiConnection(
                        id = id,
                        name = item.optString("name", "AI"),
                        baseUrl = item.optString("baseUrl", AiSettings.DEFAULT_BASE_URL),
                        apiKey = item.optString("apiKey"),
                        model = item.optString("model", AiSettings.DEFAULT_MODEL),
                    ),
                )
            }
        }
        val selected = root.optString("selected").takeIf { value ->
            value.isNotBlank() && connections.any { it.id == value }
        }
        AiSettings(connections = connections, selectedId = selected)
    }.getOrNull()

    private fun AiSettings.toJson(): JSONObject {
        val array = JSONArray()
        connections.forEach { connection ->
            array.put(
                JSONObject()
                    .put("id", connection.id)
                    .put("name", connection.name)
                    .put("baseUrl", connection.baseUrl)
                    .put("apiKey", connection.apiKey)
                    .put("model", connection.model),
            )
        }
        return JSONObject()
            .put("selected", selectedId ?: "")
            .put("connections", array)
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = combined.copyOfRange(0, IV_SIZE)
            val encrypted = combined.copyOfRange(IV_SIZE, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrElse {
            prefs.edit().remove(KEY_SETTINGS).apply()
            ""
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        private const val PREFS_NAME = "echoes_ai"
        private const val KEY_SETTINGS = "ai_settings_cipher"
        private const val KEY_LEGACY_CIPHER = "api_key_cipher"
        private const val KEY_LEGACY_MODEL = "model"
        private const val KEY_ALIAS = "echoes_ai_key"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
    }
}
