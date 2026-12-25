package com.starception.submission.core.ui

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf

data class YaqeenProgress(
    val positionMs: Int,
    val durationMs: Int,
    val completed: Boolean,
    val updated: Long,
) {
    val resumeMs get() = if (completed || (durationMs > 0 && positionMs >= durationMs)) 0 else positionMs
    val fraction get() = when {
        completed -> 1f
        durationMs > 0 -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        else -> 0f
    }
}

/** Shared by the playback service and browser. Episode order changes whenever a feed updates. */
class YaqeenHistory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("yaqeen_listening_v1", Context.MODE_PRIVATE)
    val loadedUrl = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val entries = mutableStateMapOf<String, YaqeenProgress>()

    init {
        prefs.all.forEach { (url, value) ->
            val fields = (value as? String)?.split(',') ?: return@forEach
            if (fields.size == 4) runCatching {
                entries[url] = YaqeenProgress(fields[0].toInt(), fields[1].toInt(), fields[2] == "1", fields[3].toLong())
            }
        }
    }

    operator fun get(url: String) = entries[url]

    fun save(url: String, positionMs: Int, durationMs: Int, completed: Boolean = false) {
        if (!completed && positionMs <= 0) return
        val record = YaqeenProgress(positionMs.coerceAtLeast(0), durationMs.coerceAtLeast(0), completed, System.currentTimeMillis())
        entries[url] = record
        prefs.edit().putString(url, "${record.positionMs},${record.durationMs},${if (completed) 1 else 0},${record.updated}").apply()
    }

    companion object {
        private var instance: YaqeenHistory? = null
        @Synchronized fun getInstance(context: Context): YaqeenHistory =
            instance ?: YaqeenHistory(context).also { instance = it }
    }
}
