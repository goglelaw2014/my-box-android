package app.mybox.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Thread-safe in-memory ring buffer of recent VPN & Xray logs. */
object AppLog {
    private const val MAX_LINES = 200
    private val lock = Any()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines

    fun add(tag: String, msg: String) {
        val text = msg.trim()
        if (text.isEmpty()) return
        val ts = synchronized(lock) { fmt.format(Date()) }
        val entry = "[$ts] [$tag] $text"
        synchronized(lock) {
            val next = (_lines.value + entry).let {
                if (it.size > MAX_LINES) it.subList(it.size - MAX_LINES, it.size) else it
            }
            _lines.value = next
        }
    }

    fun clear() {
        synchronized(lock) { _lines.value = emptyList() }
    }
}
