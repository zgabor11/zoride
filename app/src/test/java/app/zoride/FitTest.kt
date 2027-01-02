package app.zoride

import app.zoride.data.parseFit
import app.zoride.data.walk
import app.zoride.model.Sport
import com.garmin.fit.BufferEncoder
import com.garmin.fit.DateTime
import com.garmin.fit.Fit
import com.garmin.fit.RecordMesg
import com.garmin.fit.SessionMesg
import com.garmin.fit.Sport as FitSport
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FitTest {
    private val start = Date(1_790_000_000_000)

    private fun run(): ByteArray {
        val encoder = BufferEncoder(Fit.ProtocolVersion.V2_0)
        encoder.write(RecordMesg().apply {
            timestamp = DateTime(start)
            heartRate = 150.toShort()
            speed = 3f
        })
        encoder.write(SessionMesg().apply {
            startTime = DateTime(start)
            sport = FitSport.RUNNING
            totalDistance = 5000f
            totalTimerTime = 1500f
            avgHeartRate = 148.toShort()
        })
        return encoder.close()
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, data) -> z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
        }
        return out.toByteArray()
    }

    @Test
    fun readsSummaryAndSamples() {
        val detail = parseFit(run())!!
        assertEquals(Sport.RUN, detail.workout.sport)
        assertEquals(start.time, detail.workout.start)
        assertEquals(5000.0, detail.workout.meters, 0.01)
        assertEquals(1500L, detail.workout.seconds)
        assertEquals(150f, detail.samples.single().heartRate!!, 0.01f)
        assertTrue(detail.fields.any { it.first == "avg heart rate" })
    }

    @Test
    fun ignoresGarbage() = assertNull(parseFit(byteArrayOf(1, 2, 3)))

    @Test
    fun walksNestedZips() {
        val inner = zip("a.fit" to run(), "b.fit" to run())
        val outer = zip("DI_CONNECT/UploadedFiles_1.zip" to inner, "x/notes.csv" to "a,b\n".toByteArray())
        var fits = 0
        walk("export.zip", ByteArrayInputStream(outer), onFit = { fits++ }, onCsv = { error("nem edzéslista") })
        assertEquals(2, fits)
    }
}
