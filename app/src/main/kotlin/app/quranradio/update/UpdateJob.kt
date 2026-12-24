// SPDX-License-Identifier: GPL-3.0-only
package app.quranradio.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import app.quranradio.graph
import kotlinx.coroutines.Job

/**
 * One check for a car start in which the radio does not run. Android waits for the Wi-Fi, not this app.
 * The job is not repeated and does not survive a restart of the car, so it can never go round in circles.
 */
class UpdateSchedule(private val context: Context) {
    private val scheduler = context.getSystemService(JobScheduler::class.java)

    fun once() {
        if (scheduler.getPendingJob(ID) != null) return
        val wifi = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()
        scheduler.schedule(
            JobInfo.Builder(ID, ComponentName(context, UpdateJob::class.java)).setRequiredNetwork(wifi).build()
        )
    }

    fun cancel() = scheduler.cancel(ID)

    companion object {
        const val ID = 1
    }
}

/** Reads update.json on the Wi-Fi that Android gives it, and ends. It never touches the radio. */
class UpdateJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val graph = applicationContext.graph
        val updates = graph.updates ?: return false
        work = graph.whenLoaded {
            params.network?.let { wifi -> updates.checkByItself { wifi.openConnection(it) }?.join() }
            jobFinished(params, false) // also after a failure: the next Wi-Fi or the next car start tries again
        }
        return true
    }

    /** The Wi-Fi went away in the middle, so this one check is still owed. */
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }
}
