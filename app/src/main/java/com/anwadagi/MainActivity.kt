package com.anwadagi

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AnwaTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    App()
                }
            }
        }
    }
}

/** Autorisations nécessaires au fonctionnement, demandées d'un coup. */
private val REQUIRED_PERMISSIONS: Array<String> = buildList {
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
}.toTypedArray()

@Composable
private fun App() {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var permMessage by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permMessage = if (results.values.all { it }) {
            "Autorisations accordées."
        } else {
            "Certaines autorisations sont refusées. Accordez-les dans les paramètres de l'application."
        }
    }

    fun requestAll() {
        val missing = REQUIRED_PERMISSIONS.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            permMessage = "Toutes les autorisations sont déjà accordées."
        } else {
            launcher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(Unit) { requestAll() }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = { requestAll() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text("Activer toutes les autorisations")
        }
        AnimatedVisibility(visible = permMessage.isNotEmpty()) {
            Text(permMessage, modifier = Modifier.padding(horizontal = 16.dp))
        }
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Appareils") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Vitesse") })
        }
        Crossfade(targetState = tab, label = "onglets") { current ->
            when (current) {
                0 -> DevicesScreen()
                else -> SpeedScreen()
            }
        }
    }
}

@Composable
private fun DevicesScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var network by remember { mutableStateOf<LocalNetwork?>(null) }
    var devices by remember { mutableStateOf<List<Device>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    // Le bouton « respire » pendant l'analyse.
    val pulse = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
        label = "echelle",
    )

    LaunchedEffect(Unit) { network = NetworkInfo.current(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Réseau : " + (network?.let { "${it.transport} · ${it.ip}/${it.prefixLength}" } ?: "non connecté"))

        Button(
            enabled = network != null && !scanning,
            onClick = {
                val current = network ?: return@Button
                scope.launch {
                    scanning = true
                    status = "Analyse du réseau…"
                    devices = DeviceScanner.scan(current)
                    status = "${devices.size} appareil(s) trouvé(s)."
                    scanning = false
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .scale(if (scanning) pulseScale else 1f),
        ) {
            Text(if (scanning) "Analyse en cours…" else "Analyser le réseau")
        }

        AnimatedVisibility(visible = scanning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (status.isNotEmpty()) Text(status)

        devices.forEachIndexed { index, device ->
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(300, delayMillis = index * 60)) +
                    slideInVertically(tween(300, delayMillis = index * 60)) { it / 3 },
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(device.hostname ?: "Appareil sans nom", style = MaterialTheme.typography.titleMedium)
                        Text("Adresse IP : ${device.ip}")
                        Text("Adresse MAC : ${device.mac ?: "masquée par Android"}")
                    }
                }
            }
        }

        Text(
            "Android 10 et plus récent masque souvent les adresses MAC des autres appareils. " +
                "Le nom affiché vient du réseau, quand il est disponible.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SpeedScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var network by remember { mutableStateOf<LocalNetwork?>(null) }
    var result by remember { mutableStateOf<SpeedResult?>(null) }
    var running by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    // Les valeurs montent en douceur jusqu'au résultat.
    val downAnimated by animateFloatAsState(
        targetValue = (result?.downloadMbps ?: 0.0).toFloat(),
        animationSpec = tween(1200),
        label = "telechargement",
    )
    val upAnimated by animateFloatAsState(
        targetValue = (result?.uploadMbps ?: 0.0).toFloat(),
        animationSpec = tween(1200),
        label = "envoi",
    )

    LaunchedEffect(Unit) { network = NetworkInfo.current(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        network?.let { n ->
            Text("Connexion : ${n.transport}")
            Text("Adresse IP : ${n.ip}")
            n.wifiLinkMbps?.let { Text("Débit du lien Wi-Fi : $it Mb/s") }
            n.wifiRssi?.let { Text("Signal Wi-Fi : $it dBm") }
            n.downstreamKbps?.let { Text("Débit théorique en réception : ${it / 1000} Mb/s") }
            n.upstreamKbps?.let { Text("Débit théorique en envoi : ${it / 1000} Mb/s") }
        }

        Button(
            enabled = !running,
            onClick = {
                running = true
                error = ""
                result = null
                scope.launch {
                    try {
                        network = NetworkInfo.current(context)
                        result = SpeedTester.run { step = it }
                    } catch (e: Exception) {
                        error = e.message ?: "Erreur pendant le test."
                    } finally {
                        running = false
                        step = ""
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (running) step else "Lancer le test")
        }

        AnimatedVisibility(visible = running) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (error.isNotEmpty()) Text(error)

        AnimatedVisibility(
            visible = result != null,
            enter = fadeIn(tween(400)) + slideInVertically(tween(400)) { it / 4 },
        ) {
            result?.let { r ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Téléchargement : ${"%.1f".format(downAnimated)} Mb/s",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "Envoi : ${"%.1f".format(upAnimated)} Mb/s",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text("Latence : ${"%.0f".format(r.latencyMs)} ms")
                        Text("Gigue : ${"%.1f".format(r.jitterMs)} ms")
                    }
                }
            }
        }
    }
}
