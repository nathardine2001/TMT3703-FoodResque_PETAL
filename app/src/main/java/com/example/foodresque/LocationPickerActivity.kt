package com.example.foodresque

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.foodresque.device.DropOffLocation
import com.example.foodresque.device.LocationService
import kotlinx.coroutines.launch

/** Data sent INTO LocationPickerActivity (e.g. from FoodInventoryActivity). */
data class LocationPickerInput(
    val foodName: String? = null,
    val isDonated: Boolean = false,
    val currentLocation: DropOffLocation? = null
)

/** Data returned FROM LocationPickerActivity, ready to be saved by the repository. */
data class LocationPickerResult(
    val isDonated: Boolean,
    val location: DropOffLocation?
)

/**
 * LocationPickerActivity (Distinct activity - Device and Network Integrator)
 *
 * Core journey step 5 (Donation Tagging): the user toggles "Donate" and
 * captures the current GPS coordinates as the drop-off point.
 *
 * This screen does NOT write to the database. It returns a
 * LocationPickerResult, and the caller saves it through FoodItemRepository.
 * This keeps the data layer owned by the repository/DAO.
 *
 * Usage from another Compose screen:
 *   val picker = rememberLauncherForActivityResult(LocationPickerActivity.Contract()) { result ->
 *       if (result != null) {
 *           // save result.isDonated and result.location via the repository
 *       }
 *   }
 *   picker.launch(LocationPickerInput(foodName = item.name, isDonated = item.isDonated))
 */
class LocationPickerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val input = readInput(intent)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    LocationPickerScreen(
                        input = input,
                        onSave = { result ->
                            setResult(Activity.RESULT_OK, buildResultIntent(result))
                            finish()
                        },
                        onCancel = {
                            setResult(Activity.RESULT_CANCELED)
                            finish()
                        }
                    )
                }
            }
        }
    }

    /** Lets other screens launch this activity and receive a typed result. */
    class Contract : ActivityResultContract<LocationPickerInput, LocationPickerResult?>() {
        override fun createIntent(context: Context, input: LocationPickerInput): Intent =
            Intent(context, LocationPickerActivity::class.java).apply {
                putExtra(EXTRA_FOOD_NAME, input.foodName)
                putExtra(EXTRA_IS_DONATED, input.isDonated)
                input.currentLocation?.let { putLocation(this, it) }
            }

        override fun parseResult(resultCode: Int, intent: Intent?): LocationPickerResult? {
            if (resultCode != Activity.RESULT_OK || intent == null) return null
            return LocationPickerResult(
                isDonated = intent.getBooleanExtra(EXTRA_IS_DONATED, false),
                location = readLocation(intent)
            )
        }
    }

    companion object {
        const val EXTRA_FOOD_NAME = "extra_food_name"
        const val EXTRA_IS_DONATED = "extra_is_donated"
        const val EXTRA_LATITUDE = "extra_latitude"
        const val EXTRA_LONGITUDE = "extra_longitude"
        const val EXTRA_ADDRESS = "extra_address"

        private fun putLocation(intent: Intent, location: DropOffLocation) {
            intent.putExtra(EXTRA_LATITUDE, location.latitude)
            intent.putExtra(EXTRA_LONGITUDE, location.longitude)
            intent.putExtra(EXTRA_ADDRESS, location.address)
        }

        private fun readLocation(intent: Intent): DropOffLocation? {
            if (!intent.hasExtra(EXTRA_LATITUDE) || !intent.hasExtra(EXTRA_LONGITUDE)) return null
            return DropOffLocation(
                latitude = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0),
                longitude = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0),
                address = intent.getStringExtra(EXTRA_ADDRESS)
            )
        }

        private fun readInput(intent: Intent): LocationPickerInput = LocationPickerInput(
            foodName = intent.getStringExtra(EXTRA_FOOD_NAME),
            isDonated = intent.getBooleanExtra(EXTRA_IS_DONATED, false),
            currentLocation = readLocation(intent)
        )

        private fun buildResultIntent(result: LocationPickerResult): Intent =
            Intent().apply {
                putExtra(EXTRA_IS_DONATED, result.isDonated)
                result.location?.let { putLocation(this, it) }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationPickerScreen(
    input: LocationPickerInput,
    onSave: (LocationPickerResult) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val locationService = remember { LocationService(context) }
    val scope = rememberCoroutineScope()

    var isDonated by remember { mutableStateOf(input.isDonated) }
    var location by remember { mutableStateOf(input.currentLocation) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    fun fetchLocation() {
        if (!locationService.isLocationEnabled()) {
            statusMessage = "Location is turned off. Please enable GPS in your phone settings."
            return
        }
        scope.launch {
            isLoading = true
            statusMessage = null
            try {
                val current = locationService.getCurrentLocation()
                if (current == null) {
                    statusMessage = "Could not get your location. Try again in an open area."
                } else {
                    location = current
                    val address = locationService.getAddress(current.latitude, current.longitude)
                    if (address != null) {
                        location = current.copy(address = address)
                    } else {
                        statusMessage = "Coordinates saved. Address not available (offline)."
                    }
                }
            } catch (e: SecurityException) {
                statusMessage = "Location permission is required to tag a drop-off point."
            } finally {
                isLoading = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            fetchLocation()
        } else {
            statusMessage = "Location permission denied. Please allow it to tag a drop-off point."
        }
    }

    fun onUseCurrentLocation() {
        if (locationService.hasLocationPermission()) {
            fetchLocation()
        } else {
            permissionLauncher.launch(LocationService.LOCATION_PERMISSIONS)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Donation Drop-off") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            input.foodName?.let {
                Text(text = it, style = MaterialTheme.typography.headlineSmall)
            }

            // Donate toggle
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Donate this item", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Mark as surplus food available for pickup",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = isDonated, onCheckedChange = { isDonated = it })
                }
            }

            // Location section (only when donating)
            if (isDonated) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Place, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Drop-off location", style = MaterialTheme.typography.titleMedium)
                        }

                        val current = location
                        if (current == null) {
                            Text("No location captured yet.")
                        } else {
                            current.address?.let { Text(it) }
                            Text(
                                text = "Coordinates: ${current.coordinatesText()}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Button(
                            onClick = { onUseCurrentLocation() },
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Getting location...")
                            } else {
                                Icon(Icons.Default.MyLocation, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Use Current Location (GPS)")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                location?.let {
                                    if (!locationService.openInMaps(it)) {
                                        Toast.makeText(
                                            context,
                                            "No map app available",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            enabled = location != null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("View on Map")
                        }

                        Text(
                            text = "GPS coordinates are captured without internet. " +
                                    "The address and map need a connection.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            statusMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }

            Button(
                onClick = {
                    onSave(
                        LocationPickerResult(
                            isDonated = isDonated,
                            location = if (isDonated) location else null
                        )
                    )
                },
                enabled = !isLoading && (!isDonated || location != null),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save")
            }

            if (isDonated && location == null) {
                Text(
                    "Capture a drop-off location before saving a donated item.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}