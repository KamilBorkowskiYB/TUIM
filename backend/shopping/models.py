import uuid
from decimal import Decimal

from django.conf import settings
from django.core.validators import MinValueValidator
from django.db import models


class ShoppingList(models.Model):
    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    name = models.CharField(max_length=120)
    description = models.TextField(blank=True, default="", max_length=1000)
    currency = models.CharField(max_length=3, default="PLN")
    owner = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="owned_lists"
    )
    is_archived = models.BooleanField(default=False)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        ordering = ["-updated_at"]

    def __str__(self) -> str:
        return self.name


class ListMembership(models.Model):
    """Dostęp współtwórcy do listy. Właściciel nie ma wiersza – jest w `ShoppingList.owner`."""

    shopping_list = models.ForeignKey(
        ShoppingList, on_delete=models.CASCADE, related_name="memberships"
    )
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="list_memberships"
    )
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        constraints = [
            models.UniqueConstraint(fields=["shopping_list", "user"], name="unique_list_member")
        ]


class ListInvite(models.Model):
    """Jednorazowy kod zaproszenia do listy."""

    shopping_list = models.ForeignKey(
        ShoppingList, on_delete=models.CASCADE, related_name="invites"
    )
    code = models.CharField(max_length=16, unique=True)
    created_by = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="+"
    )
    created_at = models.DateTimeField(auto_now_add=True)
    expires_at = models.DateTimeField()
    used_by = models.ForeignKey(
        settings.AUTH_USER_MODEL, null=True, blank=True, on_delete=models.SET_NULL, related_name="+"
    )
    used_at = models.DateTimeField(null=True, blank=True)


class Item(models.Model):
    class Unit(models.TextChoices):
        PIECE = "szt", "szt."
        KILOGRAM = "kg", "kg"
        GRAM = "g", "g"
        LITER = "l", "l"
        MILLILITER = "ml", "ml"
        PACK = "opak", "opak."
        TABLESPOON = "łyżka", "łyżka"
        TEASPOON = "łyżeczka", "łyżeczka"
        CUP = "szkl", "szklanka"
        CLOVE = "ząb", "ząbek"
        PINCH = "szczypta", "szczypta"

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    shopping_list = models.ForeignKey(
        ShoppingList, on_delete=models.CASCADE, related_name="items"
    )
    name = models.CharField(max_length=200)
    quantity = models.DecimalField(
        max_digits=10,
        decimal_places=3,
        default=Decimal("1"),
        validators=[MinValueValidator(Decimal("0.001"))],
    )
    unit = models.CharField(max_length=8, choices=Unit.choices, default=Unit.PIECE)
    category = models.CharField(max_length=50, blank=True, default="")
    image_url = models.URLField(max_length=500, blank=True, default="")
    barcode = models.CharField(max_length=32, blank=True, default="")
    sort_order = models.PositiveIntegerField(default=0)
    # cena szacunkowa ZA JEDNĄ JEDNOSTKĘ (suma pozycji = quantity * estimated_price)
    estimated_price = models.DecimalField(
        max_digits=10,
        decimal_places=2,
        null=True,
        blank=True,
        validators=[MinValueValidator(Decimal("0"))],
    )
    note = models.CharField(max_length=500, blank=True, default="")

    reserved_by = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        null=True,
        blank=True,
        on_delete=models.SET_NULL,
        related_name="reserved_items",
    )
    reserved_at = models.DateTimeField(null=True, blank=True)

    is_purchased = models.BooleanField(default=False)
    purchased_by = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        null=True,
        blank=True,
        on_delete=models.SET_NULL,
        related_name="purchased_items",
    )
    purchased_at = models.DateTimeField(null=True, blank=True)

    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        ordering = ["is_purchased", "created_at"]

    def __str__(self) -> str:
        return self.name


class UserCategory(models.Model):
    owner = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="shopping_categories"
    )
    name = models.CharField(max_length=50)
    color = models.CharField(max_length=7, blank=True, default="")
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        ordering = ["name"]
        constraints = [
            models.UniqueConstraint(fields=["owner", "name"], name="unique_user_category_name")
        ]

    def __str__(self) -> str:
        return self.name


class PriceHistory(models.Model):
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="price_history"
    )
    name = models.CharField(max_length=200)
    quantity = models.DecimalField(max_digits=10, decimal_places=3)
    unit = models.CharField(max_length=8, choices=Item.Unit.choices, default=Item.Unit.PIECE)
    category = models.CharField(max_length=50, blank=True, default="")
    image_url = models.URLField(max_length=500, blank=True, default="")
    unit_price = models.DecimalField(max_digits=10, decimal_places=2)
    currency = models.CharField(max_length=3)
    purchased_at = models.DateTimeField()
    shopping_list = models.ForeignKey(
        ShoppingList, null=True, blank=True, on_delete=models.SET_NULL, related_name="price_history"
    )
    item = models.ForeignKey(
        Item, null=True, blank=True, on_delete=models.SET_NULL, related_name="price_history"
    )

    class Meta:
        ordering = ["-purchased_at"]
        indexes = [models.Index(fields=["user", "name", "-purchased_at"])]


class Recipe(models.Model):
    owner = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="recipes"
    )
    title = models.CharField(max_length=160)
    description = models.CharField(max_length=500, blank=True, default="")
    servings = models.PositiveSmallIntegerField(default=2)
    prep_time_minutes = models.PositiveSmallIntegerField(null=True, blank=True)
    ingredients = models.JSONField(default=list)
    instructions = models.JSONField(default=list)
    image_url = models.URLField(max_length=500, blank=True, default="")
    is_favorite = models.BooleanField(default=False)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        ordering = ["-updated_at"]


class MealPlan(models.Model):
    class MealType(models.TextChoices):
        BREAKFAST = "breakfast", "Śniadanie"
        LUNCH = "lunch", "Obiad"
        DINNER = "dinner", "Kolacja"
        SNACK = "snack", "Przekąska"

    owner = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="meal_plans"
    )
    recipe = models.ForeignKey(Recipe, on_delete=models.CASCADE, related_name="meal_plans")
    planned_for = models.DateField()
    meal_type = models.CharField(max_length=16, choices=MealType.choices)
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        ordering = ["planned_for", "meal_type"]
        constraints = [
            models.UniqueConstraint(
                fields=["owner", "planned_for", "meal_type"],
                name="unique_meal_plan_slot_per_user",
            )
        ]


class Notification(models.Model):
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL, on_delete=models.CASCADE, related_name="notifications"
    )
    event = models.CharField(max_length=40)
    title = models.CharField(max_length=160)
    data = models.JSONField(default=dict)
    is_read = models.BooleanField(default=False)
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        ordering = ["-created_at"]
        indexes = [models.Index(fields=["user", "is_read", "-created_at"])]
