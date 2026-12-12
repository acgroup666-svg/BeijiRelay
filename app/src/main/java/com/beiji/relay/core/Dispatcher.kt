package com.beiji.relay.core

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.beiji.relay.data.EventLog
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card
import com.beiji.relay.feishu.FeishuClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 发送调度：先在进程内立即直发（延迟最低），失败则落盘进入 WorkManager 队列，
 * 等网络恢复后自动指数退避重试，保证消息不丢。
 */
object Dispatcher {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class Ticket(val id: Long, val job: Job)

    fun send(ctx: Context, type: String, card: Card, force: Boolean = false): Ticket {
        val app = ctx.applicationContext
        card.hr().note(DeviceStatus.footer(app))
        val id = EventLog.add(type, card.title, card.summary)
        val done = Job().apply { complete() }

        if (!force && !Prefs.enabled) {
            EventLog.update(id, EventLog.SKIPPED, "总开关已关闭")
            return Ticket(id, done)
        }
        if (Prefs.webhook.isBlank()) {
            EventLog.update(id, EventLog.SKIPPED, "未配置飞书 Webhook")
            return Ticket(id, done)
        }

        val json = card.build().toString()
        val job = scope.launch {
            when (val r = FeishuClient.post(json)) {
                is FeishuClient.Res.Ok -> EventLog.update(id, EventLog.SENT)
                is FeishuClient.Res.Retry -> {
                    EventLog.update(id, EventLog.RETRY, "${r.msg}，已加入重发队列")
                    SendWorker.enqueue(app, id, json)
                }
                is FeishuClient.Res.Fail -> EventLog.update(id, EventLog.FAILED, r.msg)
            }
        }
        return Ticket(id, job)
    }

    /** 让 BroadcastReceiver 在发送完成（或超时）后再结束 */
    fun finishAfter(pending: BroadcastReceiver.PendingResult, jobs: List<Job>) {
        scope.launch {
            withTimeoutOrNull(9_000) { jobs.joinAll() }
            runCatching { pending.finish() }
        }
    }
}

class SendWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, 0)
        val f = file(applicationContext, id)
        if (!f.exists()) return Result.success()
        val json = f.readText()
        return when (val r = FeishuClient.post(json)) {
            is FeishuClient.Res.Ok -> {
                f.delete(); EventLog.update(id, EventLog.SENT, null); Result.success()
            }
            is FeishuClient.Res.Retry -> if (runAttemptCount >= MAX_ATTEMPTS) {
                f.delete(); EventLog.update(id, EventLog.FAILED, "多次重试仍失败：${r.msg}"); Result.failure()
            } else {
                EventLog.update(id, EventLog.RETRY, "${r.msg}（第 ${runAttemptCount + 1} 次重试）")
                Result.retry()
            }
            is FeishuClient.Res.Fail -> {
                f.delete(); EventLog.update(id, EventLog.FAILED, r.msg); Result.failure()
            }
        }
    }

    companion object {
        private const val KEY_ID = "id"
        private const val MAX_ATTEMPTS = 25

        private fun file(ctx: Context, id: Long) = File(File(ctx.filesDir, "queue").apply { mkdirs() }, "$id.json")

        fun enqueue(ctx: Context, id: Long, json: String) {
            try {
                file(ctx, id).writeText(json)
                val req = OneTimeWorkRequestBuilder<SendWorker>()
                    .setInputData(workDataOf(KEY_ID to id))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .addTag("send")
                    .build()
                WorkManager.getInstance(ctx).enqueue(req)
            } catch (e: Exception) {
                Log.e("Beiji", "enqueue failed", e)
                EventLog.update(id, EventLog.FAILED, "加入队列失败：$e")
            }
        }
    }
}
