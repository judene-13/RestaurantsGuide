package ca.gbc.comp3074.sanyoung.restaurantguide

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import ca.gbc.comp3074.sanyoung.restaurantguide.ui.theme.RestaurantGuideTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            RestaurantGuideTheme {
                RestaurantGuideApp()
            }
        }
    }
}

@Composable
fun RestaurantGuideApp() {
    var screen by remember { mutableStateOf("Splash") }
    var selectedRestaurant by remember { mutableStateOf("Piano Piano") }
    var previousScreen by remember { mutableStateOf("Home") }
    var formPreviousScreen by remember { mutableStateOf("Home") }
    var restaurantToEdit by remember {
        mutableStateOf<NewRestaurant?>(null)
    }

    val context = LocalContext.current

    // Show Splash for 2 seconds, then open Home.
    LaunchedEffect(Unit) {
        delay(2000)
        screen = "Home"
    }

    // Prevent Back from closing the app during Splash.
    BackHandler(enabled = screen == "Splash") {
        // Wait until Home appears.
    }

    BackHandler(
        enabled = screen == "About" ||
                screen == "Map" ||
                screen == "List"
    ) {
        screen = "Home"
    }

    BackHandler(enabled = screen == "Details") {
        screen = previousScreen
    }

    val openAdd: () -> Unit = {
        formPreviousScreen = screen
        restaurantToEdit = null
        screen = "Add"
    }

    val navigate: (String) -> Unit = { destination ->
        when (destination) {
            "Home" -> screen = "Home"

            "Saved", "List" -> screen = "List"

            "Map" -> Toast.makeText(
                context, "Map screen is not available yet.", Toast.LENGTH_SHORT
            ).show()

            "About" -> screen = "About"

            "Add", "+" -> {
                if (screen != "Add") {
                    openAdd()
                }
            }

            "Edit" -> {
                val restaurant = AddedRestaurants.restaurants
                    .firstOrNull {
                        it.name == selectedRestaurant
                    }

                if (restaurant != null) {
                    formPreviousScreen = screen
                    restaurantToEdit = restaurant
                    screen = "Add"
                } else {
                    Toast.makeText(
                        context,
                        "This restaurant is not connected to the edit form yet.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            else -> {
                Toast.makeText(
                    context,
                    "$destination screen will be connected later.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val openRestaurant: (String) -> Unit = { name ->
        if (!DeletedRestaurants.isDeleted(name)) {
            selectedRestaurant = name
            previousScreen = screen
            screen = "Details"
        }
    }

    when (screen) {
        "Splash" -> {
            SplashScreen()
        }

        "Home" -> {
            HomeScreen(
                onSeeAll = {
                    screen = "List"
                },
                onAdd = openAdd,
                onRestaurantClick = openRestaurant,
                onNavigate = navigate
            )
        }

        "List" -> {
            RestaurantListScreen(
                onBack = {
                    screen = "Home"
                },
                onAdd = openAdd,
                onRestaurantClick = openRestaurant,
                onNavigate = navigate
            )
        }

        "About" -> {
            AboutScreen(
                onNavigate = navigate
            )
        }

        "Details" -> {
            RestaurantDetailScreen(
                restaurantName = selectedRestaurant,
                onNavigate = navigate,
                onDelete = {
                    screen = "Home"

                    Toast.makeText(
                        context,
                        "$selectedRestaurant deleted",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }

        "Add" -> {
            AddRestaurantScreen(
                onNavigate = navigate,
                restaurantToEdit = restaurantToEdit,
                onBack = {
                    screen = formPreviousScreen
                    restaurantToEdit = null
                },
                onSave = { restaurant ->
                    val existingIndex =
                        AddedRestaurants.restaurants.indexOfFirst {
                            it.id == restaurant.id
                        }

                    val wasEditing = restaurantToEdit != null

                    if (existingIndex >= 0) {
                        AddedRestaurants.restaurants[existingIndex] =
                            restaurant
                    } else {
                        AddedRestaurants.restaurants.add(restaurant)
                    }

                    if (wasEditing) {
                        val oldName = restaurantToEdit?.name.orEmpty()

                        if (oldName != restaurant.name) {
                            val wasSaved = SavedRestaurants.isSaved(oldName)
                            SavedRestaurants.restaurants.remove(oldName)

                            if (wasSaved && !SavedRestaurants.isSaved(restaurant.name)) {
                                SavedRestaurants.toggle(restaurant.name)
                            }
                        }

                        selectedRestaurant = restaurant.name
                    } else {
                        if (!SavedRestaurants.isSaved(restaurant.name)) {
                            SavedRestaurants.toggle(restaurant.name)
                        }
                    }

                    DeletedRestaurants.restaurants.remove(restaurant.name)

                    Toast.makeText(
                        context,
                        if (wasEditing) {
                            "${restaurant.name} updated in this session"
                        } else {
                            "${restaurant.name} saved in this session"
                        },
                        Toast.LENGTH_SHORT
                    ).show()

                    restaurantToEdit = null
                    screen = "Home"
                }
            )
        }
    }
}
