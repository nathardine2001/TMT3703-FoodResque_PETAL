
package com.example.foodresque

import java.text.SimpleDateFormat
import java.text.ParsePosition
import java.util.Locale

object foodValidation {

    fun foodCheckValid(
        foodName: String,
        foodSelectCategory: String,
        quantity: String,
        foodInputExDate: String
    ): String {

        if (foodName.isBlank()) {
            return "Please enter food name"
        }

        if (foodSelectCategory.isBlank()) {
            return "Please select food category"
        }

        val foodQuantity = quantity.toIntOrNull()

        if (foodQuantity == null || foodQuantity <= 0) {
            return "Quantity invalid"
        }

        if (foodInputExDate.isBlank()) {
            return "Please enter expiry date"
        }

        val dateFormat = SimpleDateFormat(
            "dd/MM/yyyy",
            Locale.getDefault()
        )

        dateFormat.isLenient = false

        val datePattern = Regex("\\d{2}/\\d{2}/\\d{4}")

        if (!datePattern.matches(foodInputExDate)) {
            return "Please use DD/MM/YYYY format"
        }

        val position = ParsePosition(0)
        val validDate = dateFormat.parse(
            foodInputExDate,
            position
        )

        if (validDate == null ||
            position.index != foodInputExDate.length
        ) {
            return "Please enter a correct date"
        }

        return ""
    }
}
