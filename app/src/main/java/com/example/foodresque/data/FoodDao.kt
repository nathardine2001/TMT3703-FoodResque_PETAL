
package com.example.foodresque.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FoodDao {

    // Add food
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFood(foodItem: FoodItem)

    // Get all food items
    @Query("SELECT * FROM food_items ORDER BY id DESC")
    fun getAllFoodItems(): Flow<List<FoodItem>>

    // Get all food items once (for background expiry checking)
    @Query("SELECT * FROM food_items")
    suspend fun getAllFoodItemsOnce(): List<FoodItem>

    // Update food information
    @Update
    suspend fun updateFood(foodItem: FoodItem)

    // Update food quantity
    @Query("UPDATE food_items SET quantity = :newQuantity WHERE id = :foodId")
    suspend fun updateQuantity(foodId: Long, newQuantity: Int)

    // Delete food
    @Delete
    suspend fun deleteFood(foodItem: FoodItem)
}
