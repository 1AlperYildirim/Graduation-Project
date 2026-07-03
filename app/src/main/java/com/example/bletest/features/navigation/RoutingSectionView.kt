package com.example.bletest.features.navigation

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bletest.core.state.AppState
import com.example.bletest.features.education.StepByStepInstructionsView
import com.example.bletest.sensors.core.BarometerManager
import com.example.bletest.sensors.core.GPSManager
import com.example.bletest.sensors.survivalmodes.EntombmentDetector
import com.example.bletest.theme.Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

// Update this every time you restart the server
private const val SERVER_BASE_URL = "https://e750-139-179-243-61.ngrok-free.app"

private fun httpPost(url: String, jsonBody: String): String {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod  = "POST"
        doOutput       = true
        connectTimeout = 15_000
        readTimeout    = 120_000
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Accept",       "application/json")
        setRequestProperty("ngrok-skip-browser-warning", "true")
    }
    OutputStreamWriter(connection.outputStream).use { it.write(jsonBody) }
    val code   = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
    val body   = BufferedReader(InputStreamReader(stream)).use { it.readText() }
    if (code !in 200..299) throw Exception("Server returned $code: $body")
    return body
}

private fun httpGetBitmap(url: String): android.graphics.Bitmap {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 120_000
        setRequestProperty("Accept", "image/*")
        setRequestProperty("ngrok-skip-browser-warning", "true")
    }

    connection.connect()

    if (connection.responseCode !in 200..299) {
        throw Exception("Image request failed: ${connection.responseCode}")
    }

    return connection.inputStream.use {
        BitmapFactory.decodeStream(it)
            ?: throw Exception("Failed to decode bitmap")
    }
}



/** Returns Pair(bitmap, steps list) */
private suspend fun fetchRouteResult(lat: Double, lon: Double): Pair<android.graphics.Bitmap, List<String>> {
    return withContext(Dispatchers.IO) {
        val json     = JSONObject().apply { put("lat", lat); put("lon", lon) }.toString()
        val response = httpPost("$SERVER_BASE_URL/analyze", json)
        val json2    = JSONObject(response)
        val imageUrl = json2.getString("image_url")
        val bitmap   = httpGetBitmap("$SERVER_BASE_URL$imageUrl")
        val stepsArr = json2.optJSONArray("steps") ?: JSONArray()
        val steps    = (0 until stepsArr.length()).map { stepsArr.getString(it) }
        Pair(bitmap, steps)
    }
}

@Composable
fun RoutingSectionView(
    appState: AppState,
    gpsManager: GPSManager,
    barometerManager: BarometerManager,
    entombmentDetector: EntombmentDetector,
    forceExpanded: Boolean = false
) {
    var showRouting  by remember { mutableStateOf(forceExpanded) }
    val assemblyPoints = AssemblyPointCatalog.ankara
    val selectedTarget = assemblyPoints.find { it.id == appState.selectedAssemblyPointID }
        ?: assemblyPoints.first()

    var mapImage     by remember { mutableStateOf<ImageBitmap?>(null) }
    var routeSteps   by remember { mutableStateOf<List<String>>(emptyList()) }
    var isAnalyzing  by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusText   by remember { mutableStateOf("") }

    val coroutineScope = rememberCoroutineScope()

    val snapLat = gpsManager.latitude
    val snapLon = gpsManager.longitude
    val gpsReady = snapLat != null && snapLat != 0.0 &&
            snapLon != null && snapLon != 0.0

    fun onAnalyzeClicked() {
        if (isAnalyzing) return
        isAnalyzing  = true
        errorMessage = null
        mapImage     = null
        routeSteps   = emptyList()
        statusText   = "Getting your location…"

        gpsManager.getCurrentLocationNow(
            onResult = { lat, lon ->
                statusText = "Sending (%.5f, %.5f) to server…".format(lat, lon)
                coroutineScope.launch {
                    try {
                        val (bitmap, steps) = fetchRouteResult(lat, lon)
                        mapImage   = bitmap.asImageBitmap()
                        routeSteps = steps
                        statusText = "Route for (%.5f, %.5f)".format(lat, lon)
                    } catch (e: Exception) {
                        errorMessage = "Server error: ${e.message}"
                        statusText   = ""
                    } finally {
                        isAnalyzing = false
                    }
                }
            },
            onFail = { reason ->
                errorMessage = reason
                statusText   = ""
                isAnalyzing  = false
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
            .background(Theme.surface, shape = RoundedCornerShape(16.dp))
    ) {
        // Header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showRouting = !showRouting }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.LocationOn, contentDescription = "Map",
                tint = Theme.gold, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text("AI Safe Route", fontSize = 16.sp,
                fontWeight = FontWeight.Medium, color = Theme.textPrimary)
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                if (showRouting) Icons.Default.KeyboardArrowDown
                else             Icons.Default.KeyboardArrowRight,
                contentDescription = "Expand",
                tint = Theme.textSecondary, modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(visible = showRouting) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // GPS status line
                Text(
                    if (gpsReady) "GPS: (%.5f, %.5f)".format(snapLat, snapLon)
                    else          "GPS acquiring… (this is normal, tap Analyze anyway)",
                    fontSize = 11.sp,
                    color = if (gpsReady) Theme.green else Theme.orange
                )

                // Analyze button
                Button(
                    onClick  = { onAnalyzeClicked() },
                    enabled  = !isAnalyzing,
                    modifier = Modifier.fillMaxWidth(),
                    colors   = ButtonDefaults.buttonColors(containerColor = Theme.blue)
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null,
                        modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (isAnalyzing) "Analyzing…" else "Analyze My Location",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (statusText.isNotBlank()) {
                    Text(statusText, fontSize = 11.sp, color = Theme.textSecondary)
                }

                // Map image or placeholder
                if (mapImage != null) {
                    Image(
                        bitmap = mapImage!!,
                        contentDescription = "AI Safe Route Map",
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight()
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.FillWidth
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isAnalyzing) 160.dp else 80.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFE5E5EA)),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isAnalyzing -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(color = Theme.gold)
                                Text("Fetching satellite map & running AI…",
                                    fontSize = 14.sp, color = Theme.textSecondary)
                                Text("Takes 20–60 seconds",
                                    fontSize = 11.sp,
                                    color = Theme.textSecondary.copy(alpha = 0.6f))
                            }
                            errorMessage != null -> Text(
                                errorMessage!!,
                                color = Theme.red,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(16.dp)
                            )
                            else -> Text(
                                "Tap 'Analyze My Location' above to start",
                                fontSize = 13.sp,
                                color = Theme.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                // Legend shown after result
                if (mapImage != null) {
                    Row {
                        Text("Target: ${selectedTarget.name}",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = Theme.textPrimary)
                        Spacer(modifier = Modifier.weight(1f))
                        Text("Server A* Analysis", fontSize = 12.sp, color = Theme.blue)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            Color(0xFF00C8FF) to "Your location (cyan dot)",
                            Color(0xFFFFDC00) to "Safe route (yellow line)",
                            Color(0xFF00DC50) to "Nearest safe area (green dot)"
                        ).forEach { (color, label) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier
                                    .size(12.dp).clip(CircleShape).background(color))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(label, fontSize = 12.sp, color = Theme.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    // Step-by-step instructions card — always shown, populated after analysis
    Spacer(modifier = Modifier.height(12.dp))
    StepByStepInstructionsView(steps = routeSteps)
}
