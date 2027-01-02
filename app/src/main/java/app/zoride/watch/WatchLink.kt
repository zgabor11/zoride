package app.zoride.watch

import android.content.Context
import app.zoride.model.tr
import com.garmin.android.connectiq.ConnectIQ
import com.garmin.android.connectiq.IQDevice

/**
 * Egyetlen kapcsolat a Garmin Connect felé. Az SDK-t csak egyszer szabad felépíteni: a második
 * felépítés után a küldés elakadhat, ezért minden küldés és figyelés ezen megy át.
 */
object WatchLink {
    private class Job(val action: (ConnectIQ, IQDevice) -> Unit, val failed: (String) -> Unit)

    /** A Garmin Connect leállása után a feliratkozásokat újra kell kezdeni. */
    var shutDown: () -> Unit = {}

    private var link: ConnectIQ? = null
    private var ready = false
    private val waiting = mutableListOf<Job>()

    fun run(context: Context, failed: (String) -> Unit, action: (ConnectIQ, IQDevice) -> Unit) {
        LinkLog.init(context)
        val job = Job(action, failed)
        link?.let { if (ready) return perform(it, job) }
        waiting.add(job)
        if (link != null) return
        val app = context.applicationContext
        runCatching {
            val ciq = ConnectIQ.getInstance(app, ConnectIQ.IQConnectType.WIRELESS)
            link = ciq
            ciq.initialize(app, false, object : ConnectIQ.ConnectIQListener {
                override fun onSdkReady() {
                    LinkLog.add("Garmin Connect SDK: kész")
                    ready = true
                    waiting.toList().also { waiting.clear() }.forEach { perform(ciq, it) }
                }

                override fun onInitializeError(status: ConnectIQ.IQSdkErrorStatus) =
                    drop(tr("A Garmin Connect alkalmazás nem elérhető ($status).", "Garmin Connect is not available ($status)."))

                override fun onSdkShutDown() {
                    LinkLog.add("Garmin Connect SDK: leállt")
                    ready = false
                    link = null
                    shutDown()
                }
            })
        }.onFailure { drop(tr("A Garmin Connect nem érhető el: ${it.message}", "Garmin Connect is not available: ${it.message}")) }
    }

    private fun drop(reason: String) {
        LinkLog.add("kapcsolat hiba: $reason")
        link = null
        ready = false
        waiting.toList().also { waiting.clear() }.forEach { it.failed(reason) }
    }

    private fun perform(ciq: ConnectIQ, job: Job) {
        runCatching {
            // Több párosított óra esetén az éppen csatlakoztatottat, nem a lista elsőjét.
            val devices = ciq.knownDevices.orEmpty()
            val device = devices.firstOrNull { runCatching { ciq.getDeviceStatus(it) }.getOrNull() == IQDevice.IQDeviceStatus.CONNECTED }
                ?: devices.firstOrNull()
                ?: return job.failed(tr("A Garmin Connectben nincs párosított óra.", "No watch paired in Garmin Connect."))
            job.action(ciq, device)
        }.onFailure { LinkLog.add("művelet hiba: ${it.javaClass.simpleName} ${it.message}"); job.failed(tr("Az óra nem érhető el: ${it.message}", "The watch cannot be reached: ${it.message}")) }
    }
}
