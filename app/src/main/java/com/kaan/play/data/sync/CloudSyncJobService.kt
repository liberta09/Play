package com.kaan.play.data.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.kaan.play.PlayApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Uygulama arka plana geçtikten sonra yüklenemeyen değişiklikler için yedek: sistem süreci dondursa ya da kapatsa da bir
 * dakika sonra ve internet varken bir kez eşitler. Arka plandaki eşitleme zaten başarılı olduysa iptal edilir.
 */
class CloudSyncJobService : JobService() {

    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val container = (application as? PlayApp)?.containerOrNull ?: return false
        if (container.cloudSync.account.value == null) return false
        work = container.appScope.launch {
            val result = container.cloudSync.synchronize(auto = true)
            Log.i("PlayCloud", "arka plan eşitlemesi: sonuç=${result.exceptionOrNull()?.javaClass?.simpleName ?: "tamam"}")
            jobFinished(params, result.isFailure)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val JOB_ID = 4102

        fun schedule(context: Context) {
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, CloudSyncJobService::class.java))
                .setMinimumLatency(AutoSyncRules.MIN_INTERVAL_MS + 5_000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .build()
            runCatching { context.getSystemService(JobScheduler::class.java)?.schedule(job) }
        }

        fun cancel(context: Context) {
            runCatching { context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID) }
        }
    }
}
