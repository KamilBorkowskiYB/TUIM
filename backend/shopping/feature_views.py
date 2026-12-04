from collections import Counter
from decimal import Decimal

from django.db import transaction
from django.db.models import Avg, Count, DecimalField, ExpressionWrapper, F, Max, Sum
from django.shortcuts import get_object_or_404
from drf_spectacular.utils import OpenApiParameter, extend_schema
from rest_framework import serializers, status, viewsets
from rest_framework.decorators import action
from rest_framework.exceptions import PermissionDenied
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from . import events, features, services
from .exceptions import ExternalServiceError
from .feature_serializers import (
    AddRecipeToListSerializer,
    MealPlanSerializer,
    NotificationSerializer,
    PriceHistorySerializer,
    ProductAddSerializer,
    ProductBarcodeSerializer,
    RecipeDraftRequestSerializer,
    RecipeIngredientSerializer,
    RecipeSerializer,
    UserCategorySerializer,
    valid_item_unit,
)
from .models import Item, MealPlan, Notification, PriceHistory, Recipe, ShoppingList, UserCategory
from .serializers import ItemSerializer, ShoppingListSerializer


class UserCategoryViewSet(viewsets.ModelViewSet):
    serializer_class = UserCategorySerializer
    permission_classes = [IsAuthenticated]
    lookup_value_regex = "[0-9]+"

    def get_queryset(self):
        return UserCategory.objects.filter(owner=self.request.user)

    def perform_create(self, serializer):
        serializer.save(owner=self.request.user)


class RecipeViewSet(viewsets.ModelViewSet):
    serializer_class = RecipeSerializer
    permission_classes = [IsAuthenticated]
    lookup_value_regex = "[0-9]+"

    def get_queryset(self):
        queryset = Recipe.objects.filter(owner=self.request.user)
        favorite = self.request.query_params.get("favorite")
        if favorite is not None:
            if favorite.lower() not in {"true", "false"}:
                raise serializers.ValidationError(
                    {"favorite": ["Dozwolone wartości: true lub false."]}
                )
            queryset = queryset.filter(is_favorite=favorite.lower() == "true")
        return queryset

    def perform_create(self, serializer):
        serializer.save(owner=self.request.user)

    @extend_schema(request=None, responses=RecipeSerializer)
    @action(detail=True, methods=["post"])
    def favorite(self, request, pk=None):
        recipe = self.get_object()
        recipe.is_favorite = not recipe.is_favorite
        recipe.save(update_fields=["is_favorite", "updated_at"])
        return Response(self.get_serializer(recipe).data)

    @extend_schema(request=AddRecipeToListSerializer, responses=dict)
    @action(detail=True, methods=["post"], url_path="add-to-list")
    def add_to_list(self, request, pk=None):
        recipe = self.get_object()
        serializer = AddRecipeToListSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        options = serializer.validated_data
        ingredients = recipe.ingredients
        indices = options.get("ingredient_indices")
        if indices is not None:
            if len(indices) != len(set(indices)) or any(index >= len(ingredients) for index in indices):
                raise serializers.ValidationError(
                    {"ingredient_indices": ["Wybierz poprawne, niepowtarzające się składniki."]}
                )
            ingredients = [ingredients[index] for index in indices]
        if not ingredients:
            raise serializers.ValidationError(
                {"ingredient_indices": ["Wybierz co najmniej jeden składnik."]}
            )
        return _add_ingredients_to_list(
            request,
            ingredients,
            recipe.title,
            options.get("list_id"),
            options.get("new_list_name"),
        )


class MealPlanViewSet(viewsets.ModelViewSet):
    serializer_class = MealPlanSerializer
    permission_classes = [IsAuthenticated]
    lookup_value_regex = "[0-9]+"

    def get_queryset(self):
        queryset = MealPlan.objects.filter(owner=self.request.user).select_related("recipe")
        for parameter, field in (("from", "planned_for__gte"), ("to", "planned_for__lte")):
            value = self.request.query_params.get(parameter)
            if value:
                date_serializer = serializers.DateField()
                try:
                    value = date_serializer.run_validation(value)
                except serializers.ValidationError as exc:
                    raise serializers.ValidationError({parameter: exc.detail}) from exc
                queryset = queryset.filter(**{field: value})
        return queryset

    def perform_create(self, serializer):
        serializer.save(owner=self.request.user)

    @extend_schema(request=AddRecipeToListSerializer, responses=dict)
    @action(detail=True, methods=["post"], url_path="add-to-list")
    def add_to_list(self, request, pk=None):
        plan = self.get_object()
        serializer = AddRecipeToListSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        options = serializer.validated_data
        ingredients = plan.recipe.ingredients
        indices = options.get("ingredient_indices")
        if indices is not None:
            if len(indices) != len(set(indices)) or any(index >= len(ingredients) for index in indices):
                raise serializers.ValidationError(
                    {"ingredient_indices": ["Wybierz poprawne, niepowtarzające się składniki."]}
                )
            ingredients = [ingredients[index] for index in indices]
        if not ingredients:
            raise serializers.ValidationError(
                {"ingredient_indices": ["Wybierz co najmniej jeden składnik."]}
            )
        return _add_ingredients_to_list(
            request,
            ingredients,
            plan.recipe.title,
            options.get("list_id"),
            options.get("new_list_name"),
        )


def _add_ingredients_to_list(request, ingredients, recipe_title, list_id, new_list_name):
    with transaction.atomic():
        if list_id:
            shopping_list = get_object_or_404(ShoppingList, pk=list_id)
            if not services.has_access(request.user, shopping_list):
                raise PermissionDenied("Nie masz dostępu do tej listy.")
            services.ensure_writable(shopping_list)
        else:
            shopping_list = ShoppingList.objects.create(
                owner=request.user,
                name=new_list_name.strip(),
                description=f"Składniki: {recipe_title}",
            )
        created_items = []
        max_order = shopping_list.items.aggregate(max_order=Max("sort_order"))["max_order"]
        next_order = (max_order + 1) if max_order is not None else 0
        for ingredient in ingredients:
            name = ingredient["name"].strip()
            unit_text = ingredient.get("unit", "")
            unit = valid_item_unit(unit_text)
            quantity = ingredient.get("quantity")
            quantity = Decimal(str(quantity)) if quantity is not None else Decimal("1")
            note = ingredient.get("note", "").strip()
            if unit_text and unit_text != unit:
                note = f"{note} (z przepisu: {quantity} {unit_text})".strip()
            item = Item.objects.create(
                shopping_list=shopping_list,
                name=name,
                quantity=quantity,
                unit=unit,
                category=ingredient.get("category", ""),
                note=note[:500],
                sort_order=next_order,
            )
            next_order += 1
            created_items.append(item)
            events.publish_list_event(
                shopping_list.id, "item.created", ItemSerializer(item).data, request.user
            )
    return Response(
        {
            "list": ShoppingListSerializer(
                services.lists_with_counts().get(pk=shopping_list.pk),
                context={"request": request},
            ).data,
            "items": ItemSerializer(created_items, many=True).data,
        },
        status=status.HTTP_201_CREATED if new_list_name else status.HTTP_200_OK,
    )


class RecipeDraftView(APIView):
    permission_classes = [IsAuthenticated]

    @extend_schema(request=RecipeDraftRequestSerializer, responses=dict)
    def post(self, request):
        serializer = RecipeDraftRequestSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        data = serializer.validated_data
        draft = features.generate_recipe(
            data["prompt"],
            data["servings"],
            data["restrictions"],
            data.get("image"),
        )

        title = serializers.CharField(max_length=160)
        description = serializers.CharField(max_length=500, allow_blank=True)
        ingredients = RecipeIngredientSerializer(data=draft["ingredients"], many=True)
        instructions = serializers.ListField(
            child=serializers.CharField(max_length=1000), allow_empty=False
        )
        try:
            draft["title"] = title.run_validation(draft["title"]).strip()
            draft["description"] = description.run_validation(draft.get("description", ""))
            ingredients.is_valid(raise_exception=True)
            instructions_validated = instructions.run_validation(draft["instructions"])
        except serializers.ValidationError as exc:
            raise ExternalServiceError("Asystent AI zwrócił niepoprawne dane przepisu.") from exc
        if not ingredients.validated_data:
            raise ExternalServiceError("Asystent AI zwrócił przepis bez składników.")
        draft["instructions"] = instructions_validated
        prep_time = draft.get("prep_time_minutes")
        if prep_time is not None and (
            isinstance(prep_time, bool) or not isinstance(prep_time, int) or prep_time < 1
        ):
            draft["prep_time_minutes"] = None
        draft["ingredients"] = ingredients.data
        draft["servings"] = data["servings"]
        return Response(draft)


class OpenFoodFactsProductView(APIView):
    permission_classes = [IsAuthenticated]

    @extend_schema(responses=dict)
    def get(self, request, barcode):
        serializer = ProductBarcodeSerializer(data={"barcode": barcode})
        serializer.is_valid(raise_exception=True)
        return Response(features.product_by_barcode(serializer.validated_data["barcode"]))

    @extend_schema(request=ProductAddSerializer, responses=ItemSerializer)
    def post(self, request, barcode):
        barcode_serializer = ProductBarcodeSerializer(data={"barcode": barcode})
        barcode_serializer.is_valid(raise_exception=True)
        serializer = ProductAddSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        shopping_list = get_object_or_404(ShoppingList, pk=serializer.validated_data["list_id"])
        if not services.has_access(request.user, shopping_list):
            raise PermissionDenied("Nie masz dostępu do tej listy.")
        services.ensure_writable(shopping_list)
        product = features.product_by_barcode(barcode_serializer.validated_data["barcode"])
        item = Item.objects.create(
            shopping_list=shopping_list,
            name=product["name"],
            quantity=serializer.validated_data["quantity"],
            image_url=product["image_url"],
            barcode=product["barcode"],
            sort_order=(
                (shopping_list.items.aggregate(max_order=Max("sort_order"))["max_order"] + 1)
                if shopping_list.items.exists()
                else 0
            ),
        )
        events.publish_list_event(
            shopping_list.id, "item.created", ItemSerializer(item).data, request.user
        )
        return Response(ItemSerializer(item).data, status=status.HTTP_201_CREATED)


class OpenFoodFactsProductLookupView(OpenFoodFactsProductView):
    http_method_names = ["get", "options"]


class OpenFoodFactsAddToListView(OpenFoodFactsProductView):
    http_method_names = ["post", "options"]


class ProductSuggestionView(APIView):
    permission_classes = [IsAuthenticated]

    @extend_schema(
        parameters=[
            OpenApiParameter("q", str, description="Opcjonalny fragment nazwy produktu"),
            OpenApiParameter("limit", int, description="Maksymalnie 50 podpowiedzi"),
        ],
        responses=dict,
    )
    def get(self, request):
        query = request.query_params.get("q", "").strip()
        try:
            limit = int(request.query_params.get("limit", "20"))
        except ValueError as exc:
            raise serializers.ValidationError({"limit": ["Podaj liczbę od 1 do 50."]}) from exc
        if not 1 <= limit <= 50:
            raise serializers.ValidationError({"limit": ["Podaj liczbę od 1 do 50."]})

        history = PriceHistory.objects.filter(user=request.user)
        if query:
            history = history.filter(name__icontains=query)
        rows = history.order_by("-purchased_at")
        suggestions = {}
        for row in rows:
            key = row.name.casefold()
            if key not in suggestions:
                suggestions[key] = {
                    "name": row.name,
                    "category": row.category,
                    "unit": row.unit,
                    "last_price": str(row.unit_price),
                    "currency": row.currency,
                    "image_url": row.image_url,
                    "purchase_count": 0,
                    "_latest": row.purchased_at,
                }
            suggestions[key]["purchase_count"] += 1

        legacy = Item.objects.filter(
            purchased_by=request.user, is_purchased=True
        ).select_related("shopping_list").order_by("-purchased_at")
        if query:
            legacy = legacy.filter(name__icontains=query)
        legacy_items = list(legacy)
        legacy_counts = Counter(item.name.casefold() for item in legacy_items)
        for item in legacy_items:
            key = item.name.casefold()
            if key not in suggestions:
                suggestions[key] = {
                    "name": item.name,
                    "category": item.category,
                    "unit": item.unit,
                    "last_price": str(item.estimated_price) if item.estimated_price is not None else None,
                    "currency": item.shopping_list.currency,
                    "image_url": item.image_url,
                    "purchase_count": 0,
                    "_latest": item.purchased_at,
                }
                suggestions[key]["purchase_count"] = legacy_counts[key]
        result = sorted(suggestions.values(), key=lambda row: row["_latest"], reverse=True)[:limit]
        for row in result:
            row.pop("_latest")
        return Response(result)


class PriceHistoryView(APIView):
    permission_classes = [IsAuthenticated]

    @extend_schema(
        parameters=[
            OpenApiParameter("product", str, description="Dokładna nazwa produktu"),
            OpenApiParameter("limit", int, description="Liczba rekordów, maksymalnie 100"),
        ],
        responses=dict,
    )
    def get(self, request):
        product = request.query_params.get("product", "").strip()
        try:
            limit = int(request.query_params.get("limit", "100"))
        except ValueError as exc:
            raise serializers.ValidationError({"limit": ["Podaj liczbę od 1 do 100."]}) from exc
        if not 1 <= limit <= 100:
            raise serializers.ValidationError({"limit": ["Podaj liczbę od 1 do 100."]})
        queryset = PriceHistory.objects.filter(user=request.user)
        if product:
            queryset = queryset.filter(name__iexact=product)
        spending = queryset.values("currency").annotate(
            purchase_count=Count("id"),
            total_spent=Sum(
                ExpressionWrapper(
                    F("quantity") * F("unit_price"),
                    output_field=DecimalField(max_digits=20, decimal_places=5),
                )
            ),
            average_unit_price=Avg("unit_price"),
        ).order_by("currency")
        records = queryset[:limit]
        return Response(
            {
                "product": product or None,
                "count": queryset.count(),
                "spending_by_currency": [
                    {
                        "currency": row["currency"],
                        "purchase_count": row["purchase_count"],
                        "total_spent": str(
                            (row["total_spent"] or Decimal("0.00")).quantize(Decimal("0.01"))
                        ),
                        "average_unit_price": (
                            str(row["average_unit_price"].quantize(Decimal("0.01")))
                            if row["average_unit_price"] is not None
                            else None
                        ),
                    }
                    for row in spending
                ],
                "results": PriceHistorySerializer(records, many=True).data,
            }
        )


class NotificationListView(APIView):
    permission_classes = [IsAuthenticated]

    @extend_schema(
        parameters=[
            OpenApiParameter("unread_only", bool, description="Zwróć tylko nieprzeczytane"),
            OpenApiParameter("limit", int, description="Liczba powiadomień, maksymalnie 100"),
        ],
        responses=dict,
    )
    def get(self, request):
        unread_only = request.query_params.get("unread_only", "false").lower()
        if unread_only not in {"true", "false"}:
            raise serializers.ValidationError({"unread_only": ["Dozwolone wartości: true lub false."]})
        try:
            limit = int(request.query_params.get("limit", "50"))
        except ValueError as exc:
            raise serializers.ValidationError({"limit": ["Podaj liczbę od 1 do 100."]}) from exc
        if not 1 <= limit <= 100:
            raise serializers.ValidationError({"limit": ["Podaj liczbę od 1 do 100."]})
        queryset = Notification.objects.filter(user=request.user)
        unread_count = queryset.filter(is_read=False).count()
        if unread_only == "true":
            queryset = queryset.filter(is_read=False)
        return Response(
            {
                "unread_count": unread_count,
                "results": NotificationSerializer(queryset[:limit], many=True).data,
            }
        )


class NotificationReadView(APIView):
    permission_classes = [IsAuthenticated]

    @extend_schema(request=None, responses=NotificationSerializer)
    def post(self, request, notification_id):
        notification = get_object_or_404(
            Notification, pk=notification_id, user=request.user
        )
        if not notification.is_read:
            notification.is_read = True
            notification.save(update_fields=["is_read"])
        return Response(NotificationSerializer(notification).data)


class NotificationReadAllView(APIView):
    permission_classes = [IsAuthenticated]

    @extend_schema(request=None, responses=dict)
    def post(self, request):
        updated = Notification.objects.filter(user=request.user, is_read=False).update(is_read=True)
        return Response({"updated_count": updated})
