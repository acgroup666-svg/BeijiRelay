package com.beiji.relay.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

data class Event(
    val id: Long,
    val time: Long,
    val type: String,
    val title: String,
    val summary: String,
    val status: Int,
    val error: String? = null,
)

/** 转发记录（最近 300 条），持久化到 files/events.json，并以 StateFlow 暴露给界面。 */
object EventLog {
    const val PENDING = 0
    const val SENT = 1
    const val RETRY = 2
    const val FAILED = 3
    const val SKIPPED = 4

    private const val MAX = 300
    private val list = ArrayList<Event>()
    private val _flow = MutableStateFlow<List<Event>>(emptyList())
    val flow: StateFlow<List<Event>> = _flow
    private val io = Executors.newSingleThreadExecutor()
    private val seq = AtomicLong(System.currentTimeMillis())
    private var file: File? = null

    @Synchronized
    fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "events.json")
        file = f
        runCatching {
            if (f.exists()) {
                val arr = JSONArray(f.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        Event(
                            o.getLong("id"), o.getLong("time"), o.getString("type"),
                            o.getString("title"), o.optString("summary"), o.getInt("status"),
                            if (o.has("error")) o.getString("error") else null,
                        )
                    )
                }
            }
        }
        // 进程被杀时仍在发送中的条目，标记为待重试（WorkManager 会接手）
        list.replaceAll { if (it.status == PENDING) it.copy(status = RETRY) else it }
        publish()
    }

    @Synchronized
    fun add(type: String, title: String, summary: String, status: Int = PENDING): Long {
        val id = seq.incrementAndGet()
        list.add(0, Event(id, System.currentTimeMillis(), type, title, summary.take(200), status))
        while (list.size > MAX) list.removeAt(list.size - 1)
        publish()
        return id
    }

    @Synchronized
    fun update(id: Long, status: Int, error: String? = null) {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        list[i] = list[i].copy(status = status, error = error)
        publish()
    }

    @Synchronized
    fun get(id: Long): Event? = list.firstOrNull { it.id == id }

    @Synchronized
    fun clear() {
        list.clear()
        publish()
    }

    fun todayCount(): Int {
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return _flow.value.count { it.time >= start && it.status == SENT }
    }

    private fun publish() {
        val snapshot = ArrayList(list)
        _flow.value = snapshot
        val f = file ?: return
        io.execute {
            runCatching {
                val arr = JSONArray()
                snapshot.forEach {
                    arr.put(
                        JSONObject().put("id", it.id).put("time", it.time).put("type", it.type)
                            .put("title", it.title).put("summary", it.summary).put("status", it.status)
                            .apply { if (it.error != null) put("error", it.error) }
                    )
                }
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(arr.toString())
                tmp.renameTo(f)
            }
        }
    }
}
