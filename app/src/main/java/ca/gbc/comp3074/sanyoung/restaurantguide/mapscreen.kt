package ca.gbc.comp3074.sanyoung.restaurantguide

import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun MapScreen(onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val green = Color(0xFF60AD65)
    val restaurants = AddedRestaurants.restaurants.filter {
        !DeletedRestaurants.isDeleted(it.name)
    }
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = restaurants.firstOrNull { it.id == selectedId }
    val latitude = selected?.latitude ?: 43.6532
    val longitude = selected?.longitude ?: -79.3832
    val hasLocation = selected?.latitude != null && selected?.longitude != null

    // OpenStreetMap displays the selected coordinates.
    val mapUrl = "https://www.openstreetmap.org/export/embed.html?" +
            "bbox=${longitude - 0.025},${latitude - 0.015}," +
            "${longitude + 0.025},${latitude + 0.015}&layer=mapnik" +
            if (hasLocation) "&marker=$latitude,$longitude" else ""

    fun openMaps(directions: Boolean) {
        val query = if (hasLocation) "$latitude,$longitude"
        else selected?.address ?: "Restaurants in Toronto, Ontario"
        val url = if (directions) {
            "https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(query)
        } else {
            "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query)
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "No map app or browser available.", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = Color.White,
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("Home", "Map", "+", "Saved", "About").forEach { item ->
                    TextButton(onClick = { onNavigate(item) }, contentPadding = PaddingValues(0.dp)) {
                        Text(item, color = green)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Restaurant Map", style = MaterialTheme.typography.headlineSmall)
            Text(selected?.name ?: "Toronto, Ontario")
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(300.dp),
                factory = { WebView(it).apply {
                    webViewClient = WebViewClient()
                    settings.javaScriptEnabled = true
                } },
                update = { view ->
                    if (view.tag != mapUrl) {
                        view.tag = mapUrl
                        view.loadUrl(mapUrl)
                    }
                }
            )
            Text("© OpenStreetMap contributors")
            Button(onClick = { openMaps(false) }, colors = ButtonDefaults.buttonColors(containerColor = green)) {
                Text("Open in Google Maps")
            }
            if (selected != null) {
                Text(selected.address)
                if (!hasLocation) Text("No coordinates available. Use Google Maps to find this address.")
                Button(onClick = { openMaps(true) }) { Text("Directions") }
            }
            Text("Your restaurants", style = MaterialTheme.typography.titleMedium)
            if (restaurants.isEmpty()) Text("Add a restaurant to see its location here.")
            restaurants.forEach { restaurant ->
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { selectedId = restaurant.id }
                ) { Text(restaurant.name) }
            }
        }
    }
}
