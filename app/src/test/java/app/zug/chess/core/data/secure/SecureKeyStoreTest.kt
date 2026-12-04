package app.zug.chess.core.data.secure

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureKeyStoreTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private fun store(): Pair<SecureKeyStore, File> {
        val file = File.createTempFile("zugtest", ".preferences_pb").also { it.delete() }
        val ds = PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) { file }
        return SecureKeyStore(ds, SecretKeyProvider { key }) to file
    }

    @Test fun roundTripsAndDoesNotStorePlainText() = runBlocking {
        val (s, file) = store()
        assertNull(s.coachKey())
        s.saveCoachKey("  sk-secret-123 ")
        assertEquals("sk-secret-123", s.coachKey())
        assertTrue(s.hasCoachKey.first())
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("sk-secret-123"))
    }

    @Test fun blankClears() = runBlocking {
        val (s, _) = store()
        s.saveCoachKey("abc")
        s.saveCoachKey("  ")
        assertNull(s.coachKey())
        assertFalse(s.hasCoachKey.first())
    }
}
