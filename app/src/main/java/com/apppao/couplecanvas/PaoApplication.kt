package com.apppao.couplecanvas

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.apppao.couplecanvas.worker.PaoBackgroundWorker
import java.util.concurrent.TimeUnit

class PaoApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        WorkManager.getInstance(this).cancelUniqueWork("pao-widget-refresh")

        val request = PeriodicWorkRequestBuilder<PaoBackgroundWorker>(
            15,
            TimeUnit.MINUTES
        ).build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "pao-background-refresh",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
