package com.example.foodresque

import androidx.compose.runtime.Composable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect

class SettingsReminderActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            ReminderSettingsScreen()
        }
    }
}

@Composable
fun ReminderSettingsScreen() {

    val context = androidx.compose.ui.platform.LocalContext.current

    val preferences = context.getSharedPreferences(
        "expiry_reminder_settings",
        android.content.Context.MODE_PRIVATE
    )

    var remindersEnabled by remember {
        mutableStateOf(
            preferences.getBoolean("reminders_enabled", true)
        )
    }

    LaunchedEffect(Unit) {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {

            val hasPermission = context.checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasPermission) {

                remindersEnabled = false

                preferences.edit()
                    .putBoolean("reminders_enabled", false)
                    .apply()

                ExpirationScheduler.cancel(context)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->

        remindersEnabled = isGranted

        preferences.edit()
            .putBoolean("reminders_enabled", isGranted)
            .apply()

        if (isGranted) {
            ExpirationScheduler.schedule(context)
        } else {
            ExpirationScheduler.cancel(context)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            text = "Expiry Reminder Settings",
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Manage notifications for food items nearing their expiry dates."
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Text(text = "Enable Expiry Reminders")

            Switch(
                checked = remindersEnabled,
                onCheckedChange = { enabled ->

                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {

                        val hasPermission = context.checkSelfPermission(
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED

                        if (hasPermission) {
                            remindersEnabled = true

                            preferences.edit()
                                .putBoolean("reminders_enabled", true)
                                .apply()

                            ExpirationScheduler.schedule(context)
                        } else {
                            permissionLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        }

                    } else {

                        remindersEnabled = enabled

                        preferences.edit()
                            .putBoolean("reminders_enabled", enabled)
                            .apply()

                        if (enabled) {
                            ExpirationScheduler.schedule(context)
                        } else {
                            ExpirationScheduler.cancel(context)
                        }
                    }
                }
            )
        }
    }
}