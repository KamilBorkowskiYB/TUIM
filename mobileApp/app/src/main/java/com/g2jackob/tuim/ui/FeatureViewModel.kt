package com.g2jackob.tuim.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import org.json.JSONObject
import retrofit2.HttpException
import com.g2jackob.tuim.data.network.AddRecipeToListRequest
import com.g2jackob.tuim.data.network.ApiService
import com.g2jackob.tuim.data.network.BarcodeAddProductRequest
import com.g2jackob.tuim.data.network.ItemCategoryRequest
import com.g2jackob.tuim.data.network.NotificationDto
import com.g2jackob.tuim.data.network.PriceHistoryResponseDto
import com.g2jackob.tuim.data.network.ProductSuggestionDto
import com.g2jackob.tuim.data.network.RecipeAddResultDto
import com.g2jackob.tuim.data.network.RecipeDto
import com.g2jackob.tuim.data.network.RecipeDraftRequest
import com.g2jackob.tuim.data.network.RecipeDraftDto
import com.g2jackob.tuim.data.network.RecipeIngredientRequest
import com.g2jackob.tuim.data.network.RecipeRequest
import com.g2jackob.tuim.data.network.ShoppingItemRequest
import com.g2jackob.tuim.data.network.UserCategoryDto
import com.g2jackob.tuim.data.network.UserCategoryRequest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private val recipeCategoryColors = listOf(
    "#E57373",
    "#FFB74D",
    "#FFF176",
    "#81C784",
    "#4DB6AC",
    "#64B5F6",
    "#BA68C8",
    "#F06292",
    "#90A4AE"
)

class FeatureViewModel(private val api: ApiService) : ViewModel() {
    val categories = MutableStateFlow<List<UserCategoryDto>>(emptyList())
    val suggestions = MutableStateFlow<List<ProductSuggestionDto>>(emptyList())
    val recipes = MutableStateFlow<List<RecipeDto>>(emptyList())
    val notifications = MutableStateFlow<List<NotificationDto>>(emptyList())
    val unreadCount = MutableStateFlow(0)
    val priceHistory = MutableStateFlow<PriceHistoryResponseDto?>(null)
    val draft = MutableStateFlow<RecipeDraftDto?>(null)
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow("")
    private var suggestionSearch: Job? = null

    fun load() {
        runRequest("Nie udało się pobrać danych") {
            recipes.value = api.getRecipes()
        }
    }

    fun loadCategories() = runRequest("Nie udało się pobrać kategorii") {
        categories.value = api.getCategories()
    }

    fun saveCategory(id: Int?, name: String, color: String) {
        if (name.isBlank()) {
            message.value = "Podaj nazwę kategorii"
            return
        }
        runRequest("Nie udało się zapisać kategorii") {
            if (id == null) {
                api.createCategory(UserCategoryRequest(name.trim(), color.trim()))
            } else {
                api.updateCategory(id, UserCategoryRequest(name.trim(), color.trim()))
            }
            categories.value = api.getCategories()
        }
    }

    fun deleteCategory(id: Int) = runRequest("Nie udało się usunąć kategorii") {
        api.deleteCategory(id)
        categories.value = api.getCategories()
    }

    fun searchSuggestions(query: String) {
        suggestionSearch?.cancel()
        val normalizedQuery = query.trim()
        if (normalizedQuery.length < 2) {
            suggestions.value = emptyList()
            return
        }
        suggestionSearch = viewModelScope.launch {
            try {
                suggestions.value = api.getProductSuggestions(normalizedQuery, limit = 6)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message.value = error.message ?: "Nie udało się pobrać podpowiedzi"
            }
        }
    }

    fun addBarcodeProduct(
        barcode: String,
        listId: String,
        quantity: Double = 1.0,
        onAdded: () -> Unit = {}
    ) =
        runRequest("Nie udało się dodać produktu z kodu") {
            require(barcode.isNotBlank()) { "Wpisz kod kreskowy" }
            require(quantity > 0) { "Ilość musi być większa od zera" }
            api.addProductByBarcode(
                barcode.trim(),
                BarcodeAddProductRequest(listId, quantity)
            )
            message.value = "Produkt dodany"
            onAdded()
        }

    fun addSuggestion(suggestion: ProductSuggestionDto, listId: String) =
        runRequest("Nie udało się dodać podpowiedzi") {
            api.createItem(
                listId,
                ShoppingItemRequest(
                    name = suggestion.name,
                    quantity = 1.0,
                    unit = suggestion.unit.ifBlank { "szt" },
                    category = suggestion.category
                )
            )
            message.value = "Produkt dodany"
        }

    fun loadPriceHistory(product: String = "") {
        priceHistory.value = null
        runRequest("Nie udało się pobrać historii cen") {
            priceHistory.value = api.getPriceHistory(product.trim())
        }
    }

    fun loadNotifications() = runRequest("Nie udało się pobrać powiadomień") {
        val inbox = api.getNotifications()
        notifications.value = inbox.results
        unreadCount.value = inbox.unreadCount
    }

    fun loadRecipes() = runRequest("Nie udało się pobrać przepisów") {
        recipes.value = api.getRecipes()
    }

    fun toggleFavorite(recipeId: Int) = runRequest("Nie udało się zmienić ulubionych") {
        api.toggleRecipeFavorite(recipeId)
        recipes.value = api.getRecipes()
    }

    fun deleteRecipe(recipeId: Int) = runRequest("Nie udało się usunąć przepisu") {
        api.deleteRecipe(recipeId)
        recipes.value = api.getRecipes()
    }

    fun createRecipe(recipe: RecipeRequest) = runRequest("Nie udało się zapisać przepisu") {
        api.createRecipe(recipe)
        recipes.value = api.getRecipes()
        message.value = "Przepis zapisany"
    }

    fun addRecipeToList(recipeId: Int, listId: String) =
        runRequest("Nie udało się dodać składników do listy") {
            addRecipeIngredientsToList(recipeId) {
                api.addRecipeToList(recipeId, AddRecipeToListRequest(listId = listId))
            }
            message.value = "Składniki dodane do listy"
        }

    private suspend fun addRecipeIngredientsToList(
        recipeId: Int,
        addIngredients: suspend () -> RecipeAddResultDto
    ) {
        val categoryNames = ensureRecipeCategories(recipeId)
        val result = addIngredients()
        result.items.forEach { item ->
            val canonicalName = categoryNames[item.category.orEmpty().trim().lowercase(Locale.ROOT)]
            if (canonicalName != null && canonicalName != item.category) {
                api.updateItemCategory(
                    result.list.id,
                    item.id,
                    ItemCategoryRequest(canonicalName)
                )
            }
        }
    }

    private suspend fun ensureRecipeCategories(recipeId: Int): Map<String, String> {
        val recipe = recipes.value.firstOrNull { it.id == recipeId }
            ?: api.getRecipes().also { recipes.value = it }.firstOrNull { it.id == recipeId }
            ?: error("Nie udało się znaleźć przepisu dla składników.")
        val availableCategories = api.getCategories().toMutableList()
        val categoryNames = linkedMapOf<String, String>()

        recipe.ingredients.map { it.category.trim() }
            .filter(String::isNotEmpty)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .forEach { name ->
                val key = name.lowercase(Locale.ROOT)
                val category = availableCategories.firstOrNull {
                    it.name.equals(name, ignoreCase = true)
                } ?: api.createCategory(
                    UserCategoryRequest(name, recipeCategoryColors.random())
                ).also { availableCategories.add(it) }
                categoryNames[key] = category.name
            }

        categories.value = availableCategories
        return categoryNames
    }

    fun generateDraft(
        prompt: String,
        servings: String,
        restrictions: String,
        imageData: String? = null,
        imageMimeType: String? = null
    ) {
        if (prompt.isBlank()) {
            message.value = "Opisz przepis, który chcesz wygenerować"
            return
        }
        val servingCount = servings.toIntOrNull()?.takeIf { it > 0 } ?: 2
        runRequest("Nie udało się wygenerować przepisu") {
            draft.value = api.generateRecipeDraft(
                RecipeDraftRequest(
                    prompt = prompt.trim(),
                    servings = servingCount,
                    restrictions = restrictions.split(",").map(String::trim).filter(String::isNotBlank),
                    imageData = imageData,
                    imageMimeType = imageMimeType
                )
            )
        }
    }

    fun saveDraft() {
        val recipe = draft.value ?: return
        runRequest("Nie udało się zapisać przepisu") {
            api.createRecipe(
                RecipeRequest(
                    title = recipe.title,
                    description = recipe.description,
                    servings = recipe.servings,
                    prepTimeMinutes = recipe.prepTimeMinutes,
                    ingredients = recipe.ingredients.map {
                        RecipeIngredientRequest(it.name, it.quantity, it.unit, it.category, it.note)
                    },
                    instructions = recipe.instructions,
                    imageUrl = ""
                )
            )
            draft.value = null
            recipes.value = api.getRecipes()
            message.value = "Przepis zapisany"
        }
    }

    fun markRead(notificationId: Int) = runRequest("Nie udało się zaktualizować powiadomienia") {
        api.markNotificationRead(notificationId)
        val inbox = api.getNotifications()
        notifications.value = inbox.results
        unreadCount.value = inbox.unreadCount
    }

    fun markAllRead() = runRequest("Nie udało się zaktualizować powiadomień") {
        api.markAllNotificationsRead()
        val inbox = api.getNotifications()
        notifications.value = inbox.results
        unreadCount.value = inbox.unreadCount
    }

    private fun runRequest(fallback: String, request: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            message.value = ""
            runCatching { request() }
                .onFailure { error ->
                    val responseBody = (error as? HttpException)
                        ?.response()
                        ?.errorBody()
                        ?.string()
                        ?.takeIf(String::isNotBlank)
                    val detail = responseBody?.let {
                        runCatching { JSONObject(it).optString("detail") }.getOrNull()
                    }?.takeIf { it.isNotBlank() && it != "null" }
                    message.value = detail
                        ?: error.message?.takeUnless { it.startsWith("HTTP ") }
                        ?: fallback
                }
            busy.value = false
        }
    }

    class Factory(private val api: ApiService) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            FeatureViewModel(api) as T
    }
}
