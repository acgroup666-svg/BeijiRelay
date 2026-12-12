package com.beiji.relay.core

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.beiji.relay.data.Prefs
import com.beiji.relay.service.RelayService
import java.util.concurrent.TimeUnit

/** 定时状态报告：让你在 iPhone 上定期看到备用机"还活着"以及电量情况 */
class HeartbeatWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Dispatcher.send(applicationContext, "system", DeviceStatus.statusCard(applicationContext)).job.join()
        return Result.success()
    }
}

/** 看门狗：每 15 分钟检查一次前台服务，被系统杀掉后自动拉起 */
class WatchdogWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!RelayService.running.value) KeepAlive.startService(applicationContext)
        return Result.success()
    }
}

object Workers {
    fun scheduleAll(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork(
            "watchdog", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build()
        )
        scheduleHeartbeat(ctx, replace = false)
    }

    fun scheduleHeartbeat(ctx: Context, replace: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        val h = Prefs.heartbeatHours
        if (h <= 0) {
            wm.cancelUniqueWork("heartbeat")
            return
        }
        wm.enqueueUniquePeriodicWork(
            "heartbeat",
            if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<HeartbeatWorker>(h.toLong(), TimeUnit.HOURS)
                .setInitialDelay(h.toLong(), TimeUnit.HOURS)
                .build()
        )
    }
}
