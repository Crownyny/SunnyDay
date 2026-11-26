package com.apppao.couplecanvas

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.apppao.couplecanvas.widget.PaoWidgetWorker
import java.util.concurrent.TimeUnit

class PaoApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        val request = PeriodicWorkRequestBuilder<PaoWidgetWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "pao-widget-refresh",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
