package com.g2jackob.tuim.data.network

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

interface ApiService {
    @GET("api/auth/config/")
    suspend fun getAuthConfig(): AuthConfigDto

    @GET("api/auth/me/")
    suspend fun getCurrentUser(): CurrentUserDto

    @FormUrlEncoded
    @POST
    suspend fun loginWithPassword(
        @Url tokenEndpoint: String,
        @Field("grant_type") grantType: String = "password",
        @Field("client_id") clientId: String,
        @Field("username") username: String,
        @Field("password") password: String,
        @Field("scope") scope: String = "openid profile email"
    ): TokenResponseDto

    @POST("api/auth/register/")
    suspend fun register(@Body request: RegisterRequest): RegisterResponse

    @GET("api/lists/")
    suspend fun getLists(): List<ShoppingListDto>

    @POST("api/lists/")
    suspend fun createList(@Body request: ShoppingListRequest): ShoppingListDto

    @GET("api/lists/{id}/")
    suspend fun getList(@Path("id") id: String): ShoppingListDto

    @PATCH("api/lists/{id}/")
    suspend fun updateList(
        @Path("id") id: String,
        @Body request: ShoppingListRequest
    ): ShoppingListDto

    @DELETE("api/lists/{id}/")
    suspend fun deleteList(@Path("id") id: String)

    @POST("api/lists/{id}/copy/")
    suspend fun copyList(
        @Path("id") id: String,
        @Body request: CopyListRequest
    ): ShoppingListDto

    @POST("api/lists/{id}/archive/")
    suspend fun archiveList(@Path("id") id: String): ShoppingListDto

    @POST("api/lists/{id}/unarchive/")
    suspend fun unarchiveList(@Path("id") id: String): ShoppingListDto

    @GET("api/lists/{id}/members/")
    suspend fun getMembers(@Path("id") id: String): List<ListMemberDto>

    @POST("api/lists/{id}/members/")
    suspend fun addMember(
        @Path("id") id: String,
        @Body request: AddMemberRequest
    ): ListMemberDto

    @DELETE("api/lists/{id}/members/{userId}/")
    suspend fun removeMember(
        @Path("id") id: String,
        @Path("userId") userId: String
    )

    @POST("api/lists/{id}/invites/")
    suspend fun createInvite(@Path("id") id: String): InviteDto

    @POST("api/invites/accept/")
    suspend fun acceptInvite(@Body request: AcceptInviteRequest): ShoppingListDto

    @GET("api/lists/{listId}/items/")
    suspend fun getItems(
        @Path("listId") listId: String,
        @Query("sort") sort: String = "manual"
    ): List<ShoppingItemDto>

    @POST("api/lists/{listId}/items/reorder/")
    suspend fun reorderItems(
        @Path("listId") listId: String,
        @Body request: ReorderItemsRequest
    )

    @POST("api/lists/{listId}/items/")
    suspend fun createItem(
        @Path("listId") listId: String,
        @Body request: ShoppingItemRequest
    ): ShoppingItemDto

    @PATCH("api/lists/{listId}/items/{itemId}/")
    suspend fun updateItem(
        @Path("listId") listId: String,
        @Path("itemId") itemId: String,
        @Body request: ShoppingItemRequest
    ): ShoppingItemDto

    @PATCH("api/lists/{listId}/items/{itemId}/")
    suspend fun updateItemCategory(
        @Path("listId") listId: String,
        @Path("itemId") itemId: String,
        @Body request: ItemCategoryRequest
    ): ShoppingItemDto

    @DELETE("api/lists/{listId}/items/{itemId}/")
    suspend fun deleteItem(
        @Path("listId") listId: String,
        @Path("itemId") itemId: String
    )

    @POST("api/lists/{listId}/items/{itemId}/reserve/")
    suspend fun reserveItem(
        @Path("listId") listId: String,
        @Path("itemId") itemId: String
    ): ShoppingItemDto

    @POST("api/lists/{listId}/items/{itemId}/release/")
    suspend fun releaseItem(
        @Path("listId") listId: String,
        @Path("itemId") itemId: String
    ): ShoppingItemDto

    @POST("api/lists/{listId}/items/{itemId}/purchase/")
    suspend fun purchaseItem(
        @Path("listId") listId: String,
        @Path("itemId") itemId: String
    ): ShoppingItemDto

    @POST("api/lists/{listId}/items/{itemId}/unpurchase/")
    suspend fun unpurchaseItem(
        @Path("listId") listId: String,
        @Path("itemId") itemId: String
    ): ShoppingItemDto

    @GET("api/lists/{listId}/total/")
    suspend fun getListTotal(
        @Path("listId") listId: String,
        @Query("currency") currency: String
    ): ListTotalDto

    @GET("api/exchange-rates/")
    suspend fun getExchangeRate(
        @Query("from") fromCurrency: String,
        @Query("to") toCurrency: String
    ): ExchangeRateDto

    @GET("api/categories/")
    suspend fun getCategories(): List<UserCategoryDto>

    @POST("api/categories/")
    suspend fun createCategory(@Body request: UserCategoryRequest): UserCategoryDto

    @PATCH("api/categories/{id}/")
    suspend fun updateCategory(
        @Path("id") id: Int,
        @Body request: UserCategoryRequest
    ): UserCategoryDto

    @DELETE("api/categories/{id}/")
    suspend fun deleteCategory(@Path("id") id: Int)

    @GET("api/products/suggestions/")
    suspend fun getProductSuggestions(
        @Query("q") query: String = "",
        @Query("limit") limit: Int = 20
    ): List<ProductSuggestionDto>

    @GET("api/products/barcode/{barcode}/")
    suspend fun getProductByBarcode(@Path("barcode") barcode: String): BarcodeProductDto

    @POST("api/products/barcode/{barcode}/add-to-list/")
    suspend fun addProductByBarcode(
        @Path("barcode") barcode: String,
        @Body request: BarcodeAddProductRequest
    ): ShoppingItemDto

    @GET("api/price-history/")
    suspend fun getPriceHistory(
        @Query("product") product: String = "",
        @Query("limit") limit: Int = 100
    ): PriceHistoryResponseDto

    @GET("api/recipes/")
    suspend fun getRecipes(@Query("favorite") favorite: Boolean? = null): List<RecipeDto>

    @POST("api/recipes/")
    suspend fun createRecipe(@Body request: RecipeRequest): RecipeDto

    @PATCH("api/recipes/{id}/")
    suspend fun updateRecipe(
        @Path("id") id: Int,
        @Body request: RecipeRequest
    ): RecipeDto

    @DELETE("api/recipes/{id}/")
    suspend fun deleteRecipe(@Path("id") id: Int)

    @POST("api/recipes/{id}/favorite/")
    suspend fun toggleRecipeFavorite(@Path("id") id: Int): RecipeDto

    @POST("api/recipes/{id}/add-to-list/")
    suspend fun addRecipeToList(
        @Path("id") id: Int,
        @Body request: AddRecipeToListRequest
    ): RecipeAddResultDto

    @POST("api/assistant/recipes/draft/")
    suspend fun generateRecipeDraft(@Body request: RecipeDraftRequest): RecipeDraftDto

    @GET("api/notifications/")
    suspend fun getNotifications(
        @Query("unread_only") unreadOnly: Boolean = false,
        @Query("limit") limit: Int = 50
    ): NotificationListDto

    @POST("api/notifications/{id}/read/")
    suspend fun markNotificationRead(@Path("id") id: Int): NotificationDto

    @POST("api/notifications/read-all/")
    suspend fun markAllNotificationsRead(): NotificationReadAllDto
}
