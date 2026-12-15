package com.example.foodresque

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.foodresque.data.AppDatabase
import com.example.foodresque.data.FoodItem
import com.example.foodresque.device.CameraHandler
import com.example.foodresque.device.DropOffLocation
import com.example.foodresque.device.FoodImageThumbnail
import kotlinx.coroutines.launch

class FoodInventoryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = AppDatabase.getDatabase(this)
        val foodDao = database.foodDao()
        val cameraHandler = CameraHandler(this)

        setContent {
            val foodItems by foodDao.getAllFoodItems()
                .collectAsState(initial = emptyList())

            val scope = rememberCoroutineScope()

            // The food item whose donation screen is currently open
            var donatingFood by remember { mutableStateOf<FoodItem?>(null) }

            // Opens LocationPickerActivity and saves its result (Core journey step 5)
            val donationLauncher = rememberLauncherForActivityResult(
                LocationPickerActivity.Contract()
            ) { result ->
                val food = donatingFood
                if (result != null && food != null) {
                    scope.launch {
                        foodDao.updateFood(
                            food.copy(
                                isDonatable = result.isDonated,
                                latitude = result.location?.latitude,
                                longitude = result.location?.longitude,
                                dropOffAddress = result.location?.address
                            )
                        )
                    }
                }
                donatingFood = null
            }

            FoodInventoryScreen(
                foodItems = foodItems,
                onIncrease = { food ->
                    scope.launch {
                        foodDao.updateQuantity(
                            food.id,
                            food.quantity + 1
                        )
                    }
                },
                onDecrease = { food ->
                    if (food.quantity > 1) {
                        scope.launch {
                            foodDao.updateQuantity(
                                food.id,
                                food.quantity - 1
                            )
                        }
                    }
                },
                onDelete = { food ->
                    scope.launch {
                        foodDao.deleteFood(food)
                        cameraHandler.deleteImage(food.imagePath)
                    }
                },
                onDonate = { food ->
                    donatingFood = food
                    val lat = food.latitude
                    val lng = food.longitude
                    donationLauncher.launch(
                        LocationPickerInput(
                            foodName = food.name,
                            isDonated = food.isDonatable,
                            currentLocation = if (lat != null && lng != null) {
                                DropOffLocation(lat, lng, food.dropOffAddress)
                            } else null
                        )
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodInventoryScreen(
    foodItems: List<FoodItem>,
    onIncrease: (FoodItem) -> Unit,
    onDecrease: (FoodItem) -> Unit,
    onDelete: (FoodItem) -> Unit,
    onDonate: (FoodItem) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Food Inventory") }
            )
        }
    ) { padding ->

        if (foodItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("No food items available yet.")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = foodItems,
                    key = { it.id }
                ) { food ->

                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Food photo (or a placeholder icon if no photo)
                                FoodImageThumbnail(
                                    imagePath = food.imagePath,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    Text(
                                        text = food.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Category: ${food.category}")
                                    Text("Expiry Date: ${food.expiryDate}")
                                }
                            }

                            // Donation status
                            if (food.isDonatable) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val lat = food.latitude
                                val lng = food.longitude
                                val place = food.dropOffAddress
                                    ?: if (lat != null && lng != null) {
                                        DropOffLocation(lat, lng).coordinatesText()
                                    } else "No location"
                                Text(
                                    text = "Donating at: $place",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Quantity: ${food.quantity}")

                                Spacer(modifier = Modifier.weight(1f))

                                OutlinedButton(
                                    onClick = { onDecrease(food) },
                                    enabled = food.quantity > 1
                                ) {
                                    Text("-")
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                OutlinedButton(
                                    onClick = { onIncrease(food) }
                                ) {
                                    Text("+")
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { onDelete(food) }
                                ) {
                                    Text(
                                        "Delete",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                Button(
                                    onClick = { onDonate(food) }
                                ) {
                                    Text(if (food.isDonatable) "Edit Donation" else "Donate")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}