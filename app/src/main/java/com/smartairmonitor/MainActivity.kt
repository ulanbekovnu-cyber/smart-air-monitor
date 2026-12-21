
package com.smartairmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AirMonitorScreen()
            }
        }
    }
}

private val httpClient = OkHttpClient.Builder()
    .connectTimeout(4, TimeUnit.SECONDS)
    .readTimeout(4, TimeUnit.SECONDS)
    .build()

private suspend fun getJson(url: String): JSONObject =
    withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}")
            }
            JSONObject(response.body?.string() ?: "{}")
        }
    }

private suspend fun sendCommand(url: String) {
    withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
        }
    }
}

@Composable
fun AirMonitorScreen() {
    var sensorIp by remember { mutableStateOf("192.168.0.105") }
    var purifierIp by remember { mutableStateOf("192.168.0.101") }

    var pm1 by remember { mutableStateOf("--") }
    var pm25 by remember { mutableStateOf("--") }
    var pm10 by remember { mutableStateOf("--") }
    var temp by remember { mutableStateOf("--") }
    var humidity by remember { mutableStateOf("--") }
    var pressure by remember { mutableStateOf("--") }

    var connection by remember { mutableStateOf("Ожидание подключения") }
    var purifierStatus by remember { mutableStateOf("Неизвестно") }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(sensorIp) {
        while (true) {
            try {
                val data = getJson("http://$sensorIp/data")
                pm1 = data.optString("pm1", "--")
                pm25 = data.optString("pm25", "--")
                pm10 = data.optString("pm10", "--")
                temp = data.optString("temp", "--")
                humidity = data.optString("hum", "--")
                pressure = data.optString("pressure", "--")
                connection = "Подключено"
            } catch (e: Exception) {
                connection = "Нет связи с датчиком"
            }
            delay(5000)
        }
    }

    LaunchedEffect(purifierIp) {
        while (true) {
            try {
                val data = getJson("http://$purifierIp/status")
                purifierStatus = data.optString("mode", "Подключено")
            } catch (e: Exception) {
                purifierStatus = "Нет связи"
            }
            delay(7000)
        }
    }

    val pmValue = pm25.toFloatOrNull()
    val airQuality = when {
        pmValue == null -> "Нет данных"
        pmValue <= 12f -> "Хороший воздух"
        pmValue <= 35.4f -> "Умеренное загрязнение"
        pmValue <= 55.4f -> "Повышенное загрязнение"
        pmValue <= 150.4f -> "Плохой воздух"
        else -> "Очень плохой воздух"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Smart Air Monitor",
            style = MaterialTheme.typography.headlineMedium
        )

        Text("Датчик воздуха: $connection")

        OutlinedTextField(
            value = sensorIp,
            onValueChange = { sensorIp = it },
            label = { Text("IP основного датчика") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Качество воздуха", style = MaterialTheme.typography.titleLarge)
                Text(airQuality, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text("PM2.5: $pm25 µg/m³")
            }
        }

        Text("Показатели датчика", style = MaterialTheme.typography.titleLarge)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ValueCard("PM1.0", pm1, Modifier.weight(1f))
            ValueCard("PM2.5", pm25, Modifier.weight(1f))
            ValueCard("PM10", pm10, Modifier.weight(1f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ValueCard("Температура", "$temp °C", Modifier.weight(1f))
            ValueCard("Влажность", "$humidity %", Modifier.weight(1f))
        }

        ValueCard("Давление", "$pressure hPa", Modifier.fillMaxWidth())

        Divider()

        Text("Очиститель воздуха", style = MaterialTheme.typography.titleLarge)
        Text("Состояние: $purifierStatus")

        OutlinedTextField(
            value = purifierIp,
            onValueChange = { purifierIp = it },
            label = { Text("IP очистителя") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                message = "Отправка команды..."
                kotlinx.coroutines.GlobalScope.launch(Dispatchers.Main) {
                    try {
                        sendCommand("http://$purifierIp/fan?mode=auto")
                        message = "Включён автоматический режим"
                    } catch (e: Exception) {
                        message = "Ошибка: ${e.message}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Автоматический режим")
        }

        Button(
            onClick = {
                message = "Отправка команды..."
                kotlinx.coroutines.GlobalScope.launch(Dispatchers.Main) {
                    try {
                        sendCommand("http://$purifierIp/fan?mode=off")
                        message = "Очиститель выключен"
                    } catch (e: Exception) {
                        message = "Ошибка: ${e.message}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Выключить очиститель")
        }

        Text(message)
        Text(
            "Обновление данных каждые 5 секунд",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun ValueCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}
