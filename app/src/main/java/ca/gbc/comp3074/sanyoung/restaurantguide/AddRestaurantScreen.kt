package ca.gbc.comp3074.sanyoung.restaurantguide

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL
import java.net.HttpURLConnection
import org.json.JSONObject
import java.util.UUID

data class NewRestaurant(
    val name: String,
    val cuisines: List<String>,
    val rating: Int,
    val address: String,
    val phone: String,
    val notes: String,
    val photo: String,
    val id: String = UUID.randomUUID().toString(),
    val latitude: Double? = null,
    val longitude: Double? = null
)

object AddedRestaurants {
    val restaurants = mutableStateListOf<NewRestaurant>()
}

private data class LocationSuggestion(
    val address: String,
    val latitude: Double,
    val longitude: Double
)

private suspend fun findOntarioAddresses(query: String): List<LocationSuggestion> {
    return withContext(Dispatchers.IO) {
        val url = URL(
            "https://photon.komoot.io/api/?q=" +
                    Uri.encode("$query Ontario Canada") +
                    "&limit=10&bbox=-95.2,41.6,-74.3,57.0"
        )
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        try {
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            val features = JSONObject(response).getJSONArray("features")
            val results = mutableListOf<LocationSuggestion>()
            for (i in 0 until features.length()) {
                val feature = features.getJSONObject(i)
                val place = feature.getJSONObject("properties")
                if (place.optString("countrycode") != "CA" ||
                    !place.optString("state").equals("Ontario", true)) continue

                val street = listOf(
                    place.optString("housenumber"), place.optString("street")
                ).filter { it.isNotBlank() }.joinToString(" ")
                val address = listOf(
                    place.optString("name"), street, place.optString("city"),
                    "Ontario", place.optString("postcode"), "Canada"
                ).filter { it.isNotBlank() }.distinct().joinToString(", ")
                val coordinates = feature.getJSONObject("geometry").getJSONArray("coordinates")
                results.add(LocationSuggestion(address, coordinates.getDouble(1), coordinates.getDouble(0)))
            }
            results.distinctBy { it.address }.take(5)
        } finally {
            connection.disconnect()
        }
    }
}

private fun validRestaurantPhone(phone: String): Boolean {
    if (phone.any {
            !it.isDigit() &&
                    !it.isWhitespace() &&
                    it !in "+()-."
        }
    ) {
        return false
    }

    val digits = phone.filter { it.isDigit() }

    val number = when {
        digits.length == 10 -> digits
        digits.length == 11 && digits.startsWith("1") ->
            digits.drop(1)
        else -> return false
    }

    return number[0] in '2'..'9' && number[3] in '2'..'9'
}

@Composable
fun AddRestaurantScreen(
    onNavigate: (String) -> Unit,
    onSave: (NewRestaurant) -> Unit,
    restaurantToEdit: NewRestaurant? = null,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val green = Color(0xFF60AD65)
    val editing = restaurantToEdit != null
    val formKey = restaurantToEdit?.id ?: "new"

    val restaurantId = rememberSaveable(formKey) {
        restaurantToEdit?.id ?: UUID.randomUUID().toString()
    }

    var name by rememberSaveable(formKey) {
        mutableStateOf(restaurantToEdit?.name.orEmpty())
    }
    var address by rememberSaveable(formKey) {
        mutableStateOf(restaurantToEdit?.address.orEmpty())
    }
    var phone by rememberSaveable(formKey) {
        mutableStateOf(restaurantToEdit?.phone.orEmpty())
    }
    var notes by rememberSaveable(formKey) {
        mutableStateOf(restaurantToEdit?.notes.orEmpty())
    }
    var photo by rememberSaveable(formKey) {
        mutableStateOf(restaurantToEdit?.photo.orEmpty())
    }
    var rating by rememberSaveable(formKey) {
        mutableStateOf(restaurantToEdit?.rating ?: 0)
    }
    var selectedCuisines by rememberSaveable(formKey) {
        mutableStateOf(
            ArrayList(restaurantToEdit?.cuisines.orEmpty())
        )
    }
    var latitude by rememberSaveable(formKey) {
        mutableStateOf(restaurantToEdit?.latitude)
    }
    var longitude by rememberSaveable(formKey) {
        mutableStateOf(restaurantToEdit?.longitude)
    }
    var locationSelected by rememberSaveable(formKey) {
        mutableStateOf(
            restaurantToEdit?.latitude != null &&
                    restaurantToEdit?.longitude != null
        )
    }
    var showErrors by rememberSaveable(formKey) {
        mutableStateOf(false)
    }
    var showDiscardDialog by remember {
        mutableStateOf(false)
    }
    var searchResults by remember {
        mutableStateOf<List<LocationSuggestion>>(emptyList())
    }
    var searching by remember {
        mutableStateOf(false)
    }
    var locationMessage by remember {
        mutableStateOf("")
    }
    var retrySearch by remember {
        mutableIntStateOf(0)
    }

    val cuisines = listOf(
        "Italian", "Japanese", "Cafe", "Thai",
        "Vegan", "Sweets", "Other"
    )

    val hasChanges =
        name != restaurantToEdit?.name.orEmpty() ||
                address != restaurantToEdit?.address.orEmpty() ||
                phone != restaurantToEdit?.phone.orEmpty() ||
                notes != restaurantToEdit?.notes.orEmpty() ||
                photo != restaurantToEdit?.photo.orEmpty() ||
                rating != (restaurantToEdit?.rating ?: 0) ||
                selectedCuisines.toList() !=
                restaurantToEdit?.cuisines.orEmpty() ||
                latitude != restaurantToEdit?.latitude ||
                longitude != restaurantToEdit?.longitude

    LaunchedEffect(address, locationSelected, retrySearch) {
        searchResults = emptyList()
        locationMessage = ""
        searching = false

        if (!locationSelected && address.trim().length >= 3) {
            delay(1000)
            searching = true
            try {
                searchResults = findOntarioAddresses(address.trim())
                if (searchResults.isEmpty()) {
                    locationMessage = "No Ontario matches. Try a street and city."
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                locationMessage = "Could not search. Check your connection and retry."
            } finally {
                searching = false
            }
        }
    }

    fun leaveScreen() {
        val backAction = onBack
        if (backAction != null) {
            backAction()
        } else {
            onNavigate("Home")
        }
    }

    fun requestLeave() {
        focusManager.clearFocus()

        if (hasChanges) {
            showDiscardDialog = true
        } else {
            leaveScreen()
        }
    }

    fun validateForm(): Boolean {
        showErrors = true

        val valid =
            name.isNotBlank() &&
                    selectedCuisines.isNotEmpty() &&
                    locationSelected &&
                    address.isNotBlank() &&
                    latitude != null &&
                    longitude != null &&
                    validRestaurantPhone(phone)

        if (!valid) {
            Toast.makeText(
                context,
                "Check the required fields above.",
                Toast.LENGTH_LONG
            ).show()
        }

        return valid
    }

    fun saveRestaurant() {
        focusManager.clearFocus()

        if (!validateForm()) return

        onSave(
            NewRestaurant(
                name = name.trim(),
                cuisines = selectedCuisines.toList(),
                rating = rating,
                address = address.trim(),
                phone = phone.trim(),
                notes = notes.trim(),
                photo = photo,
                id = restaurantId,
                latitude = latitude,
                longitude = longitude
            )
        )
    }

    fun shareRestaurant() {
        if (!validateForm()) return

        val message = buildString {
            appendLine(name.trim())
            appendLine(selectedCuisines.joinToString(", "))
            appendLine(address.trim())
            appendLine("Phone: ${phone.trim()}")

            if (rating > 0) {
                appendLine("My rating: $rating/5")
            }

            appendLine(
                "https://www.google.com/maps/search/?api=1" +
                        "&query=$latitude,$longitude"
            )
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, name.trim())
            putExtra(Intent.EXTRA_TEXT, message)
        }

        try {
            context.startActivity(
                Intent.createChooser(intent, "Share Restaurant")
            )
        } catch (exception: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "No sharing app is available.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                photo = uri.toString()
            } catch (exception: SecurityException) {
                Toast.makeText(
                    context,
                    "Unable to keep this photo. Choose another image.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    BackHandler {
        requestLeave()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.White,
        contentColor = Color.Black
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { requestLeave() },
                    modifier = Modifier.width(44.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("‹", fontSize = 32.sp, color = Color.Black)
                }

                Text(
                    text = if (editing) {
                        "Edit Restaurant"
                    } else {
                        "Add Restaurant"
                    },
                    modifier = Modifier.weight(1f),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp
                )

                TextButton(
                    onClick = { shareRestaurant() }
                ) {
                    Text("Share", color = green)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Column {
                        RestaurantFieldLabel("Restaurant Name *")

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. Kinton Ramen") },
                            singleLine = true,
                            isError = showErrors && name.isBlank(),
                            shape = RoundedCornerShape(24.dp)
                        )

                        if (showErrors && name.isBlank()) {
                            RestaurantFieldError("Enter the restaurant name.")
                        }
                    }
                }

                item {
                    Column {
                        RestaurantFieldLabel("Add Photo (optional)")

                        Surface(
                            onClick = {
                                photoPicker.launch(arrayOf("image/*"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF2F2F2),
                            border = BorderStroke(1.dp, Color.LightGray)
                        ) {
                            if (photo.isBlank()) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text("+", fontSize = 28.sp)
                                    Text("Choose Photo", fontSize = 12.sp)
                                }
                            } else {
                                AndroidView(
                                    factory = { viewContext ->
                                        ImageView(viewContext).apply {
                                            scaleType =
                                                ImageView.ScaleType.CENTER_CROP
                                            contentDescription = "Restaurant photo"
                                        }
                                    },
                                    update = { imageView ->
                                        try {
                                            imageView.setImageURI(Uri.parse(photo))
                                            if (imageView.drawable == null) {
                                                imageView.setImageResource(
                                                    R.drawable.restaurant_logo
                                                )
                                            }
                                        } catch (exception: Exception) {
                                            imageView.setImageResource(
                                                R.drawable.restaurant_logo
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        if (photo.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = {
                                        photoPicker.launch(arrayOf("image/*"))
                                    }
                                ) {
                                    Text("Change Photo", color = green)
                                }

                                TextButton(onClick = { photo = "" }) {
                                    Text("Remove", color = Color.Red)
                                }
                            }
                        }
                    }
                }

                item {
                    Column {
                        RestaurantFieldLabel("Cuisine / Tag *")

                        cuisines.chunked(3).forEach { row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { cuisine ->
                                    val selected = cuisine in selectedCuisines

                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            selectedCuisines =
                                                ArrayList(selectedCuisines).apply {
                                                    if (selected) {
                                                        remove(cuisine)
                                                    } else {
                                                        add(cuisine)
                                                    }
                                                }
                                        },
                                        label = {
                                            Text(cuisine, fontSize = 12.sp)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = green,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }

                        if (showErrors && selectedCuisines.isEmpty()) {
                            RestaurantFieldError("Select at least one cuisine.")
                        }
                    }
                }

                item {
                    Column {
                        RestaurantFieldLabel("Your Rating")

                        Row {
                            for (star in 1..5) {
                                IconButton(
                                    onClick = { rating = star }
                                ) {
                                    Text(
                                        text = "★",
                                        fontSize = 30.sp,
                                        color = if (star <= rating) {
                                            Color(0xFF008000)
                                        } else {
                                            Color.LightGray
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RestaurantFieldLabel("Ontario Location *")

                        OutlinedTextField(
                            value = address,
                            onValueChange = {
                                address = it
                                locationSelected = false
                                latitude = null
                                longitude = null
                                searchResults = emptyList()
                                locationMessage = ""
                            },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text("Start typing a street address and city")
                            },
                            maxLines = 3,
                            isError = showErrors && !locationSelected,
                            shape = RoundedCornerShape(24.dp)
                        )

                        if (searching) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = green
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Finding addresses...", fontSize = 12.sp)
                            }
                        }

                        searchResults.forEach { result ->
                            val resultAddress = result.address

                            Surface(
                                onClick = {
                                    address = resultAddress
                                    latitude = result.latitude
                                    longitude = result.longitude
                                    locationSelected = true
                                    searchResults = emptyList()
                                    focusManager.clearFocus()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF0F7F0),
                                border = BorderStroke(
                                    1.dp,
                                    Color(0xFFD4E6D4)
                                )
                            ) {
                                Text(
                                    text = resultAddress,
                                    modifier = Modifier.padding(12.dp),
                                    fontSize = 13.sp
                                )
                            }
                        }

                        Text("Address data: © OpenStreetMap contributors (Photon)", fontSize = 11.sp, color = Color.Gray)

                        if (locationSelected) {
                            Text(
                                "✓ Ontario address selected",
                                color = Color(0xFF287D32),
                                fontSize = 12.sp
                            )
                        } else if (address.trim().length < 3) {
                            Text(
                                "Type at least 3 characters to see suggestions.",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }

                        if (locationMessage.isNotBlank()) {
                            Text(
                                locationMessage,
                                color = Color.DarkGray,
                                fontSize = 12.sp
                            )

                            TextButton(
                                onClick = { retrySearch += 1 }
                            ) {
                                Text("Retry Search", color = green)
                            }
                        }

                        if (showErrors && !locationSelected) {
                            RestaurantFieldError(
                                "Select an Ontario address from the suggestions."
                            )
                        }
                    }
                }

                item {
                    Column {
                        RestaurantFieldLabel("Phone Number *")

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. 416-555-0123") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone
                            ),
                            isError = showErrors &&
                                    !validRestaurantPhone(phone),
                            shape = RoundedCornerShape(24.dp)
                        )

                        if (showErrors && !validRestaurantPhone(phone)) {
                            RestaurantFieldError(
                                "Enter a valid 10-digit number, optionally with +1."
                            )
                        }
                    }
                }

                item {
                    Column {
                        RestaurantFieldLabel("Notes (optional)")

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text("What did you enjoy? What would you order again?")
                            },
                            minLines = 4,
                            maxLines = 6,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                }

                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { saveRestaurant() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = green,
                                contentColor = Color.White
                            )
                        ) {
                            Text(
                                if (editing) {
                                    "Save Changes"
                                } else {
                                    "Save Restaurant"
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = { requestLeave() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Text(
                                text = if (onBack != null) {
                                    "Go Back"
                                } else {
                                    "Back to Home"
                                },
                                color = green
                            )
                        }

                        if (showErrors) {
                            Text(
                                "If saving does not continue, check the highlighted fields above.",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard changes?") },
            text = { Text("Your changes have not been saved.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        leaveScreen()
                    }
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false }
                ) {
                    Text("Keep Editing")
                }
            }
        )
    }
}

@Composable
private fun RestaurantFieldLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(bottom = 6.dp),
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp
    )
}

@Composable
private fun RestaurantFieldError(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(top = 4.dp),
        color = MaterialTheme.colorScheme.error,
        fontSize = 12.sp
    )
}
