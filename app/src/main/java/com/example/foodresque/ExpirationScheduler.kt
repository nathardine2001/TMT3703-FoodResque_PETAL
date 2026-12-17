
package com.example.foodresque

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.foodresque.data.AppDatabase
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.Manifest
import android.content.pm.PackageManager
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager

class ExpirationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {

        return try {
            // Access the existing Room database
            val database = AppDatabase.getDatabase(applicationContext)
            val foodDao = database.foodDao()

            // Retrieve the latest food records
            val foodItems = foodDao.getAllFoodItemsOnce()

            // Use UTC to compare calendar dates consistently
            val dateFormat = SimpleDateFormat(
                "dd/MM/yyyy",
                Locale.getDefault()
            ).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }

            // Get today's date without the current time
            val localDateFormat = SimpleDateFormat(
                "dd/MM/yyyy",
                Locale.getDefault()
            )

            val todayDateString = localDateFormat.format(Date())

            val today = dateFormat.parse(todayDateString)
                ?: return Result.retry()

            // Find food items expiring within the next 3 days
            val expiringItems = foodItems.filter { food ->

                val position = ParsePosition(0)

                val expiryDate = dateFormat.parse(
                    food.expiryDate,
                    position
                )

                if (expiryDate == null ||
                    position.index != food.expiryDate.length
                ) {
                    return@filter false
                }

                val daysRemaining = TimeUnit.MILLISECONDS.toDays(
                    expiryDate.time - today.time
                )

                daysRemaining in 0..3
            }

            // Check whether reminders are enabled
            val preferences = applicationContext.getSharedPreferences(
                "expiry_reminder_settings",
                Context.MODE_PRIVATE
            )

            val remindersEnabled = preferences.getBoolean(
                "reminders_enabled",
                true
            )

            // Check notification permission
            val hasNotificationPermission =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        applicationContext.checkSelfPermission(
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED

            // Send notifications if reminders are enabled and permission is granted
            if (remindersEnabled &&
                hasNotificationPermission &&
                NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
            ) {

                createExpiryNotificationChannel(applicationContext)

                for (food in expiringItems) {

                    // Prevent duplicate notifications for the same food and expiry date
                    val notificationKey = "notified_${food.id}_${food.expiryDate}"

                    val alreadyNotified = preferences.getBoolean(
                        notificationKey,
                        false
                    )

                    if (!alreadyNotified) {

                        val notificationText =
                            "${food.name} expires on ${food.expiryDate}"

                        val notification = NotificationCompat.Builder(
                            applicationContext,
                            "expiry_reminders"
                        )
                            .setSmallIcon(android.R.drawable.ic_dialog_info)
                            .setContentTitle("Food Expiring Soon!")
                            .setContentText(notificationText)
                            .setStyle(
                                NotificationCompat.BigTextStyle()
                                    .bigText(notificationText)
                            )
                            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                            .setAutoCancel(true)
                            .build()

                        NotificationManagerCompat.from(applicationContext)
                            .notify(food.id.toInt(), notification)

                        // Remember that this food item has been notified
                        preferences.edit()
                            .putBoolean(notificationKey, true)
                            .apply()
                    }
                }
            }

            Result.success()

        } catch (exception: Exception) {
            Result.retry()
        }
    }
}

fun createExpiryNotificationChannel(context: Context) {

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

        val channel = NotificationChannel(
            "expiry_reminders",
            "Expiry Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifications for food items nearing expiry"
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as NotificationManager

        notificationManager.createNotificationChannel(channel)
    }
}

object ExpirationScheduler {

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private const val WORK_NAME = "daily_expiration_check"

    fun schedule(context: Context) {
        val workRequest =
            PeriodicWorkRequestBuilder<ExpirationWorker>(
                24, TimeUnit.HOURS
            ).build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }
}
