package app.zug.chess.core.data.secure

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Supplies the AES key used by [SecureKeyStore]; the Android implementation keeps it inside AndroidKeyStore. */
fun interface SecretKeyProvider {
    fun key(): SecretKey
}

/** AES-256 key generated in, and never leaving, the AndroidKeyStore. */
class AndroidKeyStoreKeyProvider(private val alias: String = KEY_ALIAS) : SecretKeyProvider {
    override fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "zug_coach_key"
        const val KEY_BITS = 256
    }
}

/**
 * Stores one secret (the AI coach API key): AES-GCM with a key from [SecretKeyProvider], ciphertext (IV +
 * encrypted bytes, Base64) in DataStore. The plain text is never logged and never written anywhere.
 */
@Singleton
class SecureKeyStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val keys: SecretKeyProvider,
) {
    @Inject
    constructor(dataStore: DataStore<Preferences>) : this(dataStore, AndroidKeyStoreKeyProvider())

    /** True when a coach key is stored. */
    val hasCoachKey: Flow<Boolean> = dataStore.data.map { it[COACH_KEY] != null }

    /** Encrypts and stores [apiKey] (trimmed). A blank key clears the stored one. */
    suspend fun saveCoachKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearCoachKey()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, keys.key()) }
        val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        dataStore.edit { it[COACH_KEY] = Base64.getEncoder().encodeToString(packed) }
    }

    /** The decrypted key, or null when none is stored or it can no longer be decrypted. */
    suspend fun coachKey(): String? {
        val packed = dataStore.data.first()[COACH_KEY] ?: return null
        return runCatching {
            val bytes = Base64.getDecoder().decode(packed)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keys.key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun clearCoachKey() {
        dataStore.edit { it.remove(COACH_KEY) }
    }

    private companion object {
        val COACH_KEY = stringPreferencesKey("coach_key_ciphertext")
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
