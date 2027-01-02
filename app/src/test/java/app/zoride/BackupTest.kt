package app.zoride

import android.content.Context
import app.zoride.data.Backup
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun restoresFilesAndSettingsButNoKeys() {
        val file = File(context.filesDir, "fit/1.fit").apply { parentFile!!.mkdirs(); writeText("ride") }
        val settings = context.getSharedPreferences("garmin-zo", 0)
        val keys = context.getSharedPreferences("claude-api", 0)
        settings.edit().putInt("weight", 67).putStringSet("stars", setOf("a")).commit()
        keys.edit().putString("key", "secret").commit()

        val out = ByteArrayOutputStream().also { Backup.write(context, it) }
        file.delete()
        settings.edit().clear().commit()

        assertTrue(Backup.read(context, out.toByteArray().inputStream()))
        assertEquals("ride", file.readText())
        assertEquals(67, settings.getInt("weight", 0))
        assertEquals(setOf("a"), settings.getStringSet("stars", null))
        assertFalse(out.toByteArray().toString(Charsets.ISO_8859_1).contains("claude-api"))
        assertFalse(Backup.read(context, "not a zip".toByteArray().inputStream()))
    }
}
