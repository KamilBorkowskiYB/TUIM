package com.g2jackob.tuim.data.network

import com.google.gson.annotations.SerializedName

data class RegisterRequest(
    val username: String,
    @SerializedName("first_name") val firstName: String,
    @SerializedName("last_name") val lastName: String,
    val email: String,
    val password: String
)

data class RegisterResponse(val detail: String)

data class CopyListRequest(
    val name: String? = null,
    @SerializedName("include_purchased") val includePurchased: Boolean = true
)

data class ReorderItemsRequest(@SerializedName("item_ids") val itemIds: List<String>)

data class UserCategoryDto(
    val id: Int,
    val name: String,
    val color: String = ""
)

data class UserCategoryRequest(val name: String, val color: String = "")

data class ItemCategoryRequest(val category: String)

data class ProductSuggestionDto(
    val name: String,
    val category: String = "",
    val unit: String = "szt",
    @SerializedName("last_price") val lastPrice: String? = null,
    val currency: String? = null,
    @SerializedName("image_url") val imageUrl: String? = null,
    @SerializedName("purchase_count") val purchaseCount: Int = 0
)

data class BarcodeProductDto(
    val barcode: String,
    val name: String,
    val brand: String? = null,
    @SerializedName("image_url") val imageUrl: String? = null
)

data class BarcodeAddProductRequest(
    @SerializedName("list_id") val listId: String,
    val quantity: Double = 1.0
)

data class PriceHistoryDto(
    val id: Int,
    val name: String,
    val quantity: String,
    val unit: String,
    val category: String = "",
    @SerializedName("image_url") val imageUrl: String = "",
    @SerializedName("unit_price") val unitPrice: String,
    @SerializedName("total_price") val totalPrice: String,
    val currency: String,
    @SerializedName("purchased_at") val purchasedAt: String,
    @SerializedName("shopping_list_id") val shoppingListId: String? = null
)

data class SpendingByCurrencyDto(
    val currency: String,
    @SerializedName("purchase_count") val purchaseCount: Int,
    @SerializedName("total_spent") val totalSpent: String,
    @SerializedName("average_unit_price") val averageUnitPrice: String? = null
)

data class PriceHistoryResponseDto(
    val product: String? = null,
    val count: Int,
    @SerializedName("spending_by_currency") val spendingByCurrency: List<SpendingByCurrencyDto>,
    val results: List<PriceHistoryDto>
)

data class RecipeIngredientDto(
    val name: String,
    val quantity: String? = null,
    val unit: String = "",
    val category: String = "",
    val note: String = ""
)

data class RecipeDto(
    val id: Int,
    val title: String,
    val description: String = "",
    val servings: Int = 2,
    @SerializedName("prep_time_minutes") val prepTimeMinutes: Int? = null,
    val ingredients: List<RecipeIngredientDto>,
    val instructions: List<String>,
    @SerializedName("image_url") val imageUrl: String = "",
    @SerializedName("is_favorite") val isFavorite: Boolean = false
)

data class RecipeIngredientRequest(
    val name: String,
    val quantity: String? = null,
    val unit: String = "",
    val category: String = "",
    val note: String = ""
)

data class RecipeRequest(
    val title: String,
    val description: String = "",
    val servings: Int = 2,
    @SerializedName("prep_time_minutes") val prepTimeMinutes: Int? = null,
    val ingredients: List<RecipeIngredientRequest>,
    val instructions: List<String>,
    @SerializedName("image_url") val imageUrl: String = ""
)

data class AddRecipeToListRequest(
    @SerializedName("list_id") val listId: String? = null,
    @SerializedName("new_list_name") val newListName: String? = null,
    @SerializedName("ingredient_indices") val ingredientIndices: List<Int>? = null
)

data class RecipeDraftRequest(
    val prompt: String,
    val servings: Int = 2,
    val restrictions: List<String> = emptyList(),
    @SerializedName("image_data") val imageData: String? = null,
    @SerializedName("image_mime_type") val imageMimeType: String? = null
)

data class RecipeDraftDto(
    val title: String,
    val description: String = "",
    val servings: Int = 2,
    @SerializedName("prep_time_minutes") val prepTimeMinutes: Int? = null,
    val ingredients: List<RecipeIngredientDto>,
    val instructions: List<String>
)

data class RecipeAddResultDto(
    val list: ShoppingListDto,
    val items: List<ShoppingItemDto>
)

data class NotificationDto(
    val id: Int,
    val event: String,
    val title: String,
    val data: Map<String, Any?> = emptyMap(),
    @SerializedName("is_read") val isRead: Boolean = false,
    @SerializedName("created_at") val createdAt: String
)

data class NotificationListDto(
    @SerializedName("unread_count") val unreadCount: Int,
    val results: List<NotificationDto>
)

data class NotificationReadAllDto(
    @SerializedName("updated_count") val updatedCount: Int
)
