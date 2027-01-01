package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.FlarmNmea
import com.paraglidingatlas.garud.data.FlarmOwn
import com.paraglidingatlas.garud.data.Settings
import com.paraglidingatlas.garud.data.TrafficList
import com.paraglidingatlas.garud.data.TrafficNow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Step 15: the aircraft a carried FLARM or FANET device reports, live. Fed by [ExtVario] with every line the
 * device sends; read by the maps, the "Nearest aircraft" box and [SafetyFeed]. Nothing is stored or sent on.
 */
object TrafficFeed {
    private val list = TrafficList()
    private val _now = MutableStateFlow(TrafficNow())
    val now: StateFlow<TrafficNow> = _now
    private var publishedMs = 0L

    /** One line from the device. True when it was a traffic sentence. Called on the Bluetooth thread, under [ExtVario]'s lock. */
    fun onLine(line: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (line.length < 7 || line[0] != '$') return false
        val s = FlarmNmea.parse(line) ?: return false
        if (!Settings.state.value.traffic) return s !is FlarmNmea.Own
        val rec = FlightRecorder.state.value
        val phone = if (rec.hasFix && !rec.demo) FlarmOwn(rec.lat, rec.lon, if (rec.altMsl) rec.altM else null) else null
        synchronized(list) {
            list.on(s, nowMs, phone)
            // A status sentence closes each second's batch; an urgent one is never held back.
            val urgent = s is FlarmNmea.Status && s.status.alarm > 0
            if (urgent || nowMs - publishedMs >= 500) { publishedMs = nowMs; _now.value = list.now(nowMs) }
        }
        return s !is FlarmNmea.Own
    }

    /** Drops what has gone quiet; called about once a second by whoever is showing or watching the list. */
    fun tick(nowMs: Long = System.currentTimeMillis()) {
        synchronized(list) {
            val cur = _now.value
            if (cur.items.isEmpty() && cur.status == null && !cur.linked) return
            val next = list.now(nowMs)
            if (next != cur) _now.value = next
        }
    }

    /** The link was closed. */
    fun clear() { synchronized(list) { list.clear(); publishedMs = 0; _now.value = TrafficNow() } }
}
