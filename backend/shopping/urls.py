from django.urls import path
from rest_framework.routers import SimpleRouter

from .feature_views import (
    MealPlanViewSet,
    NotificationListView,
    NotificationReadAllView,
    NotificationReadView,
    OpenFoodFactsAddToListView,
    OpenFoodFactsProductLookupView,
    PriceHistoryView,
    ProductSuggestionView,
    RecipeDraftView,
    RecipeViewSet,
    UserCategoryViewSet,
)
from .views import AcceptInviteView, ExchangeRateView, ItemViewSet, ShoppingListViewSet

router = SimpleRouter()
router.register("lists", ShoppingListViewSet, basename="list")
router.register("categories", UserCategoryViewSet, basename="category")
router.register("recipes", RecipeViewSet, basename="recipe")
router.register("meal-plans", MealPlanViewSet, basename="meal-plan")

_items = "lists/<uuid:list_id>/items/"

urlpatterns = [
    *router.urls,
    path(
        f"{_items}reorder/",
        ItemViewSet.as_view({"post": "reorder"}),
        name="item-reorder",
    ),
    path(_items, ItemViewSet.as_view({"get": "list", "post": "create"}), name="item-list"),
    path(
        f"{_items}<uuid:pk>/",
        ItemViewSet.as_view(
            {"get": "retrieve", "put": "update", "patch": "partial_update", "delete": "destroy"}
        ),
        name="item-detail",
    ),
    path(f"{_items}<uuid:pk>/reserve/", ItemViewSet.as_view({"post": "reserve"}), name="item-reserve"),
    path(f"{_items}<uuid:pk>/release/", ItemViewSet.as_view({"post": "release"}), name="item-release"),
    path(f"{_items}<uuid:pk>/purchase/", ItemViewSet.as_view({"post": "purchase"}), name="item-purchase"),
    path(
        f"{_items}<uuid:pk>/unpurchase/",
        ItemViewSet.as_view({"post": "unpurchase"}),
        name="item-unpurchase",
    ),
    path("invites/accept/", AcceptInviteView.as_view(), name="invite-accept"),
    path("exchange-rates/", ExchangeRateView.as_view(), name="exchange-rate"),
    path("assistant/recipes/draft/", RecipeDraftView.as_view(), name="recipe-draft"),
    path("products/suggestions/", ProductSuggestionView.as_view(), name="product-suggestions"),
    path(
        "products/barcode/<str:barcode>/",
        OpenFoodFactsProductLookupView.as_view(),
        name="product-barcode",
    ),
    path(
        "products/barcode/<str:barcode>/add-to-list/",
        OpenFoodFactsAddToListView.as_view(),
        name="product-barcode-add",
    ),
    path("price-history/", PriceHistoryView.as_view(), name="price-history"),
    path("notifications/", NotificationListView.as_view(), name="notifications"),
    path(
        "notifications/read-all/",
        NotificationReadAllView.as_view(),
        name="notifications-read-all",
    ),
    path(
        "notifications/<int:notification_id>/read/",
        NotificationReadView.as_view(),
        name="notification-read",
    ),
]
