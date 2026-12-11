package app.mnemo

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import app.mnemo.data.io.AutoBackup
import app.mnemo.platform.appContext
import app.mnemo.platform.logged
import app.mnemo.platform.runCatchingCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The daily backup on days the app is not opened. A broadcast receiver only gets about ten
 * seconds, too short for exporting a large collection; a job gets minutes and is not killed
 * half-way through writing the file.
 */
class BackupJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        appContext = applicationContext
        work =
            CoroutineScope(Dispatchers.IO).launch {
                runCatchingCancellable { AutoBackup.runIfDue(GraphHolder.get(applicationContext)) }
                    .logged("Background backup")
                jobFinished(params, false)
            }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true // Try again later: the backup did not finish.
    }

    companion object {
        private const val ID = 4201

        fun schedule(context: Context) {
            val info =
                JobInfo
                    .Builder(ID, ComponentName(context, BackupJob::class.java))
                    .setOverrideDeadline(60_000L)
                    .build()
            runCatching { context.getSystemService(JobScheduler::class.java)?.schedule(info) }
        }
    }
}
