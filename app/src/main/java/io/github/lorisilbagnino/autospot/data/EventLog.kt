package io.github.lorisilbagnino.autospot.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** DEBUG = dettagli tecnici per la diagnosi (in inglese), visibili nel registro completo e nei log condivisi. */
enum class LogLevel { DEBUG, INFO, SUCCESS, WARNING, ERROR }

data class LogEvent(val time: Long, val level: LogLevel, val message: String)

/** Registro eventi persistente (ultimi [MAX] eventi), utile per capire cosa è successo in auto. */
class EventLog(context: Context) {
    private val file = File(context.filesDir, "events.log")
    private val _events = MutableStateFlow(load())
    val events: StateFlow<List<LogEvent>> = _events.asStateFlow()

    fun detail(msg: String) = add(LogLevel.DEBUG, msg)
    fun info(msg: String) = add(LogLevel.INFO, msg)
    fun success(msg: String) = add(LogLevel.SUCCESS, msg)
    fun warn(msg: String) = add(LogLevel.WARNING, msg)
    fun error(msg: String) = add(LogLevel.ERROR, msg)

    @Synchronized
    fun add(level: LogLevel, message: String) {
        Log.println(
            when (level) {
                LogLevel.ERROR -> Log.ERROR
                LogLevel.WARNING -> Log.WARN
                LogLevel.DEBUG -> Log.DEBUG
                else -> Log.INFO
            }, "AutoHotspot", message
        )
        val list = (listOf(LogEvent(System.currentTimeMillis(), level, message)) + _events.value).take(MAX)
        _events.value = list
        save(list)
    }

    @Synchronized
    fun clear() {
        _events.value = emptyList()
        file.delete()
    }

    private fun save(list: List<LogEvent>) {
        runCatching {
            file.writeText(list.joinToString("\n") { "${it.time}|${it.level.name}|${it.message.replace('\n', ' ')}" })
        }
    }

    private fun load(): List<LogEvent> = runCatching {
        if (!file.exists()) return emptyList()
        file.readLines().mapNotNull { line ->
            val p = line.split('|', limit = 3)
            if (p.size < 3) null
            else LogEvent(p[0].toLongOrNull() ?: return@mapNotNull null, runCatching { LogLevel.valueOf(p[1]) }.getOrDefault(LogLevel.INFO), p[2])
        }
    }.getOrDefault(emptyList())

    companion object {
        private const val MAX = 1000
    }
}
