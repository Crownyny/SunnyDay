package com.apppao.couplecanvas.widget

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class PaoWidgetWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        PaoWidgetProvider.updateAll(applicationContext)
        return Result.success()
    }
}
