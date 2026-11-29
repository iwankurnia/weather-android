package com.iwankurnia.weather.data.source

import com.iwankurnia.weather.data.OpenMeteoClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Open-Meteo forecast from five models (blended by [OpenMeteoParser]) plus the CAMS modelled air
 * quality, fetched in parallel. Times come back in the place's own zone (`timezone=auto`).
 *
 * Throws when the forecast fails. A failed air-quality call only leaves the AQI values empty.
 */
class OpenMeteoHttpClient(private val fetch: TextFetcher = ::getText) : OpenMeteoClient {
    override suspend fun forecast(lat: Double, lon: Double): OpenMeteoForecast = coroutineScope {
        val location = "latitude=${coord(lat)}&longitude=${coord(lon)}&timezone=auto"
        val air = async {
            catchingOrNull { fetch("$AIR_URL?$location&current=us_aqi&hourly=us_aqi&forecast_days=5") }
        }
        val forecast = fetch(
            "$FORECAST_URL?$location&hourly=$HOURLY&daily=$DAILY" +
                "&minutely_15=precipitation&$RANGE&models=$MODELS",
        )
        OpenMeteoParser.parse(forecast, air.await())
    }

    private companion object {
        const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
        const val AIR_URL = "https://air-quality-api.open-meteo.com/v1/air-quality"
        const val RANGE = "past_days=1&forecast_days=10&past_minutely_15=1&forecast_minutely_15=12"
        val MODELS = OpenMeteoParser.MODELS.joinToString(",")
        const val HOURLY = "temperature_2m,apparent_temperature,relative_humidity_2m,weather_code," +
            "precipitation_probability,precipitation,visibility,uv_index,dew_point_2m,wind_speed_10m," +
            "wind_direction_10m,wind_gusts_10m,is_day"
        const val DAILY = "temperature_2m_min,temperature_2m_max,weather_code,precipitation_probability_max," +
            "precipitation_sum,uv_index_max,sunrise,sunset"
    }
}
