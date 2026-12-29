package tv.seven.iptv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl

data class Day(val date: String, val code: Int, val max: Int, val min: Int)
data class Weather(val temp: Int, val code: Int, val days: List<Day>)

private val http = OkHttpClient()
private fun get(url: HttpUrl) = http.newCall(Request.Builder().url(url).build()).execute().use {
    check(it.isSuccessful) { "HTTP ${it.code}" }
    Json.parseToJsonElement(it.body!!.string()).jsonObject
}

/** Open-Meteo (sem chave; uso não comercial). */
suspend fun loadWeather(city: String): Weather = withContext(Dispatchers.IO) {
    val place = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=pt".toHttpUrl()
        .newBuilder().addQueryParameter("name", city).build())["results"]!!.jsonArray[0].jsonObject
    val json = get(("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto" +
        "&latitude=${place["latitude"]!!.jsonPrimitive.content}&longitude=${place["longitude"]!!.jsonPrimitive.content}").toHttpUrl())
    val now = json["current"]!!.jsonObject
    val daily = json["daily"]!!.jsonObject
    fun col(k: String) = daily[k]!!.jsonArray.map { it.jsonPrimitive.content }
    val codes = col("weather_code"); val max = col("temperature_2m_max"); val min = col("temperature_2m_min")
    Weather(now["temperature_2m"]!!.jsonPrimitive.float.toInt(), now["weather_code"]!!.jsonPrimitive.int,
        col("time").mapIndexed { i, d -> Day(d, codes[i].toInt(), max[i].toFloat().toInt(), min[i].toFloat().toInt()) })
}
