package com.billasradio.app.data.repository

import android.content.Context
import com.billasradio.app.data.model.Station
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** Hand-picked stations bundled in assets/stations.json, used when the radio database is unreachable. */
object CuratedStations {
    @Volatile
    var stations: List<Station> = emptyList()
        private set

    fun load(context: Context) {
        if (stations.isNotEmpty()) return
        val type = object : TypeToken<List<Station>>() {}.type
        stations = runCatching {
            context.assets.open("stations.json").bufferedReader().use { reader ->
                Gson().fromJson<List<Station>>(reader, type)
            }
        }.getOrDefault(emptyList())
    }
}
