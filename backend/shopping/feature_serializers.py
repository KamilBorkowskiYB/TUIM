import base64
import binascii
from decimal import Decimal

from rest_framework import serializers

from .models import Item, MealPlan, Notification, PriceHistory, Recipe, UserCategory


class UserCategorySerializer(serializers.ModelSerializer):
    name = serializers.CharField(max_length=50, trim_whitespace=True)
    color = serializers.RegexField(r"^#[0-9A-Fa-f]{6}$", required=False, allow_blank=True)

    class Meta:
        model = UserCategory
        fields = ["id", "name", "color", "created_at"]
        read_only_fields = ["id", "created_at"]


class CopyListRequestSerializer(serializers.Serializer):
    name = serializers.CharField(max_length=120, required=False)
    include_purchased = serializers.BooleanField(required=False, default=False)


class ReorderItemsSerializer(serializers.Serializer):
    item_ids = serializers.ListField(child=serializers.UUIDField())

    def validate_item_ids(self, value):
        if len(value) != len(set(value)):
            raise serializers.ValidationError("Identyfikatory nie mogą się powtarzać.")
        return value


class RecipeIngredientSerializer(serializers.Serializer):
    name = serializers.CharField(max_length=200)
    quantity = serializers.DecimalField(
        max_digits=10,
        decimal_places=3,
        min_value=Decimal("0.001"),
        required=False,
        allow_null=True,
    )
    unit = serializers.CharField(max_length=20, required=False, allow_blank=True, default="")
    category = serializers.CharField(max_length=50, required=False, allow_blank=True, default="")
    note = serializers.CharField(max_length=500, required=False, allow_blank=True, default="")


class RecipeSerializer(serializers.ModelSerializer):
    ingredients = RecipeIngredientSerializer(many=True)
    instructions = serializers.ListField(
        child=serializers.CharField(max_length=1000), allow_empty=False
    )

    class Meta:
        model = Recipe
        fields = [
            "id",
            "title",
            "description",
            "servings",
            "prep_time_minutes",
            "ingredients",
            "instructions",
            "image_url",
            "is_favorite",
            "created_at",
            "updated_at",
        ]
        read_only_fields = ["id", "created_at", "updated_at"]

    def validate_ingredients(self, value):
        if not value:
            raise serializers.ValidationError("Przepis musi zawierać co najmniej jeden składnik.")
        return value

    @staticmethod
    def _json_ingredients(value):
        return [
            {
                **ingredient,
                "quantity": (
                    str(ingredient["quantity"])
                    if ingredient.get("quantity") is not None
                    else None
                ),
            }
            for ingredient in value
        ]

    def create(self, validated_data):
        validated_data["ingredients"] = self._json_ingredients(validated_data["ingredients"])
        return Recipe.objects.create(**validated_data)

    def update(self, instance, validated_data):
        if "ingredients" in validated_data:
            validated_data["ingredients"] = self._json_ingredients(validated_data["ingredients"])
        for field, value in validated_data.items():
            setattr(instance, field, value)
        instance.save()
        return instance


class RecipeBriefSerializer(serializers.ModelSerializer):
    class Meta:
        model = Recipe
        fields = ["id", "title", "servings", "image_url"]


class MealPlanSerializer(serializers.ModelSerializer):
    recipe_id = serializers.PrimaryKeyRelatedField(
        source="recipe", queryset=Recipe.objects.all(), write_only=True
    )
    recipe = RecipeBriefSerializer(read_only=True)

    class Meta:
        model = MealPlan
        fields = ["id", "recipe_id", "recipe", "planned_for", "meal_type", "created_at"]
        read_only_fields = ["id", "created_at"]

    def validate_recipe_id(self, recipe):
        if recipe.owner_id != self.context["request"].user.id:
            raise serializers.ValidationError("Możesz planować tylko własne przepisy.")
        return recipe

    def validate(self, attrs):
        planned_for = attrs.get("planned_for", getattr(self.instance, "planned_for", None))
        meal_type = attrs.get("meal_type", getattr(self.instance, "meal_type", None))
        conflicts = MealPlan.objects.filter(
            owner=self.context["request"].user,
            planned_for=planned_for,
            meal_type=meal_type,
        )
        if self.instance is not None:
            conflicts = conflicts.exclude(pk=self.instance.pk)
        if conflicts.exists():
            raise serializers.ValidationError(
                {"meal_type": ["Ten slot posiłku jest już zaplanowany na ten dzień."]}
            )
        return attrs

class RecipeDraftRequestSerializer(serializers.Serializer):
    prompt = serializers.CharField(max_length=2000)
    servings = serializers.IntegerField(min_value=1, max_value=20, default=2)
    restrictions = serializers.ListField(
        child=serializers.CharField(max_length=80), required=False, default=list, max_length=10
    )
    image_data = serializers.CharField(
        required=False, allow_blank=True, max_length=7_000_000, write_only=True
    )
    image_mime_type = serializers.ChoiceField(
        choices=["image/jpeg", "image/png", "image/webp"], required=False
    )

    def validate(self, attrs):
        image_data = attrs.get("image_data")
        mime_type = attrs.get("image_mime_type")
        if bool(image_data) != bool(mime_type):
            raise serializers.ValidationError(
                {"image_data": "Prześlij jednocześnie image_data i image_mime_type."}
            )
        if image_data:
            encoded = image_data.split(",", 1)[-1]
            try:
                decoded = base64.b64decode(encoded, validate=True)
            except (binascii.Error, ValueError) as exc:
                raise serializers.ValidationError({"image_data": "Nieprawidłowe dane Base64."}) from exc
            if not decoded or len(decoded) > 5_000_000:
                raise serializers.ValidationError({"image_data": "Obraz musi mieć maksymalnie 5 MB."})
            attrs["image"] = {"data": encoded, "mime_type": mime_type}
        return attrs


class AddRecipeToListSerializer(serializers.Serializer):
    list_id = serializers.UUIDField(required=False)
    new_list_name = serializers.CharField(max_length=120, required=False)
    ingredient_indices = serializers.ListField(
        child=serializers.IntegerField(min_value=0), required=False
    )

    def validate(self, attrs):
        if bool(attrs.get("list_id")) == bool(attrs.get("new_list_name")):
            raise serializers.ValidationError(
                "Podaj dokładnie jedno z pól: list_id albo new_list_name."
            )
        return attrs


class PriceHistorySerializer(serializers.ModelSerializer):
    total_price = serializers.SerializerMethodField()

    class Meta:
        model = PriceHistory
        fields = [
            "id",
            "name",
            "quantity",
            "unit",
            "category",
            "image_url",
            "unit_price",
            "total_price",
            "currency",
            "purchased_at",
            "shopping_list_id",
        ]

    def get_total_price(self, obj):
        return str((obj.quantity * obj.unit_price).quantize(Decimal("0.01")))


class NotificationSerializer(serializers.ModelSerializer):
    class Meta:
        model = Notification
        fields = ["id", "event", "title", "data", "is_read", "created_at"]


class ProductBarcodeSerializer(serializers.Serializer):
    barcode = serializers.RegexField(r"^[0-9]{8,14}$")


class ProductAddSerializer(serializers.Serializer):
    list_id = serializers.UUIDField()
    quantity = serializers.DecimalField(
        max_digits=10, decimal_places=3, min_value=Decimal("0.001"), default=Decimal("1")
    )


def valid_item_unit(value):
    return value if value in Item.Unit.values else Item.Unit.PIECE
