import base64
from decimal import Decimal

import pytest
import requests

from shopping.models import Item, Notification, PriceHistory, Recipe, UserCategory

pytestmark = pytest.mark.django_db


def test_categories_are_private_and_manageable(alice, bob):
    created = alice.client.post(
        "/api/categories/", {"name": "Warzywa", "color": "#22AA44"}, format="json"
    )
    assert created.status_code == 201
    category_id = created.json()["id"]
    assert bob.client.get("/api/categories/").json() == []
    assert bob.client.patch(
        f"/api/categories/{category_id}/", {"name": "Inne"}, format="json"
    ).status_code == 404
    updated = alice.client.patch(
        f"/api/categories/{category_id}/", {"name": "Owoce"}, format="json"
    )
    assert updated.status_code == 200 and updated.json()["name"] == "Owoce"
    assert alice.client.delete(f"/api/categories/{category_id}/").status_code == 204
    assert not UserCategory.objects.filter(owner=alice.user).exists()


def test_copy_list_duplicates_only_selected_items(alice, bob, make_list, make_item):
    source = make_list(alice, "Zakupy", members=[bob], currency="EUR")
    make_item(source, "Mleko", quantity=Decimal("2"), estimated_price=Decimal("3.50"))
    make_item(source, "Chleb", is_purchased=True)

    response = bob.client.post(f"/api/lists/{source.id}/copy/", {}, format="json")
    assert response.status_code == 201
    copied = response.json()
    assert copied["name"] == "Zakupy (kopia)"
    assert copied["currency"] == "EUR"
    assert copied["role"] == "owner"
    assert copied["items_count"] == 1
    assert Item.objects.filter(shopping_list_id=copied["id"], name="Mleko").exists()
    assert not Item.objects.filter(shopping_list_id=copied["id"], name="Chleb").exists()
    assert not Item.objects.filter(shopping_list_id=copied["id"], is_purchased=True).exists()


def test_list_items_can_be_sorted_and_reordered(alice, make_list, make_item):
    shopping_list = make_list(alice)
    milk = make_item(shopping_list, "Mleko", category="Nabiał")
    bread = make_item(shopping_list, "Chleb", category="Pieczywo")
    base = f"/api/lists/{shopping_list.id}/items/"

    alphabetical = alice.client.get(f"{base}?sort=alphabetical")
    assert [row["name"] for row in alphabetical.json()] == ["Chleb", "Mleko"]
    by_category = alice.client.get(f"{base}?sort=category")
    assert [row["name"] for row in by_category.json()] == ["Mleko", "Chleb"]
    assert alice.client.get(f"{base}?sort=unknown").status_code == 400

    ordered = alice.client.post(
        f"{base}reorder/", {"item_ids": [str(milk.id), str(bread.id)]}, format="json"
    )
    assert ordered.status_code == 200
    assert [row["name"] for row in alice.client.get(base).json()] == ["Mleko", "Chleb"]
    assert alice.client.post(f"{base}reorder/", {"item_ids": [str(milk.id)]}, format="json").status_code == 400


def test_purchase_records_price_history_and_suggestions(alice, bob, make_list, make_item):
    shared = make_list(alice, members=[bob])
    item = make_item(
        shared,
        "Mleko",
        quantity=Decimal("2"),
        estimated_price=Decimal("4.25"),
        category="Nabiał",
        image_url="https://example.test/mleko.jpg",
    )
    response = bob.client.post(f"/api/lists/{shared.id}/items/{item.id}/purchase/")
    assert response.status_code == 200
    history = PriceHistory.objects.get(user=bob.user, item=item)
    assert history.unit_price == Decimal("4.25")
    assert history.quantity == Decimal("2")
    assert history.shopping_list == shared

    history_response = bob.client.get("/api/price-history/?product=Mleko")
    assert history_response.status_code == 200
    assert history_response.json()["spending_by_currency"][0]["total_spent"] == "8.50"
    assert history_response.json()["spending_by_currency"][0]["currency"] == "PLN"
    assert history_response.json()["results"][0]["total_price"] == "8.50"
    suggestion = bob.client.get("/api/products/suggestions/?q=mle").json()[0]
    assert suggestion["name"] == "Mleko"
    assert suggestion["purchase_count"] == 1
    assert suggestion["image_url"] == "https://example.test/mleko.jpg"
    assert alice.client.get("/api/price-history/").json()["count"] == 0


def test_notifications_are_private_and_can_be_marked_read(alice, bob, make_list):
    shared = make_list(alice, members=[bob])
    response = alice.client.post(
        f"/api/lists/{shared.id}/items/", {"name": "Jogurt"}, format="json"
    )
    assert response.status_code == 201
    notification = Notification.objects.get(user=bob.user, event="item.created")
    assert not Notification.objects.filter(user=alice.user).exists()

    inbox = bob.client.get("/api/notifications/?unread_only=true")
    assert inbox.json()["unread_count"] == 1
    assert inbox.json()["results"][0]["data"]["name"] == "Jogurt"
    read = bob.client.post(f"/api/notifications/{notification.id}/read/")
    assert read.status_code == 200 and read.json()["is_read"] is True
    assert alice.client.post(f"/api/notifications/{notification.id}/read/").status_code == 404
    assert bob.client.post("/api/notifications/read-all/").json()["updated_count"] == 0


def test_recipe_can_be_saved_and_selected_ingredients_added(alice, make_list):
    saved = alice.client.post(
        "/api/recipes/",
        {
            "title": "Owsianka",
            "servings": 2,
            "ingredients": [
                {"name": "Płatki", "quantity": "100", "unit": "g"},
                {"name": "Mleko", "quantity": "0.5", "unit": "l"},
            ],
            "instructions": ["Wymieszaj składniki."],
        },
        format="json",
    )
    assert saved.status_code == 201
    recipe_id = saved.json()["id"]
    shopping_list = make_list(alice, "Śniadanie")
    added = alice.client.post(
        f"/api/recipes/{recipe_id}/add-to-list/",
        {"list_id": str(shopping_list.id), "ingredient_indices": [1]},
        format="json",
    )
    assert added.status_code == 200
    assert [item["name"] for item in added.json()["items"]] == ["Mleko"]
    assert added.json()["items"][0]["unit"] == "l"
    assert Recipe.objects.filter(owner=alice.user, pk=recipe_id).exists()


def test_recipe_add_to_list_can_create_a_new_list(alice):
    recipe = Recipe.objects.create(
        owner=alice.user,
        title="Zupa",
        ingredients=[{"name": "Marchew", "quantity": "2", "unit": "szt"}],
        instructions=["Ugotuj."],
    )
    response = alice.client.post(
        f"/api/recipes/{recipe.id}/add-to-list/",
        {"new_list_name": "Zupa - zakupy"},
        format="json",
    )
    assert response.status_code == 201
    assert response.json()["list"]["name"] == "Zupa - zakupy"
    assert response.json()["items"][0]["name"] == "Marchew"


def test_meal_plan_is_private_and_can_send_recipe_to_a_list(alice, bob, make_list):
    recipe = Recipe.objects.create(
        owner=alice.user,
        title="Makaron",
        ingredients=[{"name": "Makaron", "quantity": "200", "unit": "g"}],
        instructions=["Ugotuj."],
    )
    payload = {
        "recipe_id": recipe.id,
        "planned_for": "2026-12-05",
        "meal_type": "lunch",
    }
    created = alice.client.post("/api/meal-plans/", payload, format="json")
    assert created.status_code == 201
    plan_id = created.json()["id"]
    assert created.json()["recipe"]["title"] == "Makaron"
    assert len(alice.client.get("/api/meal-plans/?from=2026-12-05&to=2026-12-05").json()) == 1
    assert bob.client.get("/api/meal-plans/").json() == []
    assert bob.client.get(f"/api/meal-plans/{plan_id}/").status_code == 404
    assert alice.client.post("/api/meal-plans/", payload, format="json").status_code == 400

    shopping_list = make_list(alice, "Obiad")
    added = alice.client.post(
        f"/api/meal-plans/{plan_id}/add-to-list/",
        {"list_id": str(shopping_list.id)},
        format="json",
    )
    assert added.status_code == 200
    assert added.json()["items"][0]["name"] == "Makaron"


def test_gemini_recipe_draft_returns_validated_json(alice, monkeypatch, settings):
    settings.GEMINI_API_KEY = "test-key"
    settings.GEMINI_API_TIMEOUT = 2

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            return {
                "candidates": [
                    {
                        "content": {
                            "parts": [
                                {
                                    "text": (
                                        '{"title":"Naleśniki","ingredients":'
                                        '[{"name":"Mąka","quantity":200,"unit":"g"}],'
                                        '"instructions":["Wymieszaj."]}'
                                    )
                                }
                            ]
                        }
                    }
                ]
            }

    calls = []

    def fake_post(url, headers, json, timeout):
        calls.append((url, headers, json, timeout))
        return FakeResponse()

    monkeypatch.setattr("shopping.features.requests.post", fake_post)
    response = alice.client.post(
        "/api/assistant/recipes/draft/",
        {"prompt": "Naleśniki", "servings": 3},
        format="json",
    )
    assert response.status_code == 200
    assert response.json()["servings"] == 3
    assert response.json()["ingredients"][0]["unit"] == "g"
    assert calls[0][1] == {"x-goog-api-key": "test-key"}
    assert calls[0][3] == 2
    prompt = calls[0][2]["contents"][0]["parts"][0]["text"]
    assert '"title"' in prompt and '"ingredients"' in prompt and '"instructions"' in prompt


def test_gemini_endpoint_reports_missing_key(alice, settings):
    settings.GEMINI_API_KEY = ""
    response = alice.client.post(
        "/api/assistant/recipes/draft/", {"prompt": "Zupa"}, format="json"
    )
    assert response.status_code == 503


def test_gemini_rate_limit_returns_actionable_message(alice, monkeypatch, settings):
    settings.GEMINI_API_KEY = "test-key"

    def rate_limited_post(*args, **kwargs):
        response = requests.Response()
        response.status_code = 429
        raise requests.HTTPError("rate limited", response=response)

    monkeypatch.setattr("shopping.features.requests.post", rate_limited_post)
    response = alice.client.post(
        "/api/assistant/recipes/draft/", {"prompt": "Zupa"}, format="json"
    )

    assert response.status_code == 503
    assert "limit" in response.json()["detail"].lower()


def test_gemini_retries_once_when_temporarily_unavailable(alice, monkeypatch, settings):
    settings.GEMINI_API_KEY = "test-key"
    calls = []

    class TemporarilyUnavailableResponse:
        status_code = 503

        def raise_for_status(self):
            raise requests.HTTPError("temporarily unavailable", response=self)

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            return {
                "candidates": [
                    {
                        "content": {
                            "parts": [
                                {
                                    "text": (
                                        '{"title":"Hamburger","ingredients":'
                                        '[{"name":"Bun","quantity":1,"unit":"szt"}],'
                                        '"instructions":["Przygotuj."]}'
                                    )
                                }
                            ]
                        }
                    }
                ]
            }

    def flaky_post(*args, **kwargs):
        calls.append(True)
        if len(calls) == 1:
            return TemporarilyUnavailableResponse()
        return FakeResponse()

    monkeypatch.setattr("shopping.features.requests.post", flaky_post)
    monkeypatch.setattr("shopping.features.time.sleep", lambda _: None)
    response = alice.client.post(
        "/api/assistant/recipes/draft/", {"prompt": "Hamburger"}, format="json"
    )

    assert response.status_code == 200
    assert len(calls) == 2


def test_gemini_draft_accepts_large_photo_payload(alice, monkeypatch, settings):
    settings.GEMINI_API_KEY = "test-key"
    payload_size = 2_000_000
    image_data = base64.b64encode(b"x" * payload_size).decode("ascii")

    def fake_generate_recipe(prompt, servings, restrictions, image):
        assert len(base64.b64decode(image["data"])) == payload_size
        return {
            "title": "Hamburgery",
            "description": "",
            "ingredients": [{"name": "Bułka", "quantity": 1, "unit": "szt"}],
            "instructions": ["Przygotuj składniki."],
        }

    monkeypatch.setattr("shopping.feature_views.features.generate_recipe", fake_generate_recipe)
    response = alice.client.post(
        "/api/assistant/recipes/draft/",
        {
            "prompt": "Hamburgery",
            "image_data": image_data,
            "image_mime_type": "image/jpeg",
        },
        format="json",
    )

    assert response.status_code == 200
    assert response.json()["title"] == "Hamburgery"


def test_purchase_notification_includes_product_actor_and_time(alice, bob, make_list, make_item):
    shared = make_list(alice, members=[bob])
    item = make_item(shared, "Hamburger")

    purchased = bob.client.post(f"/api/lists/{shared.id}/items/{item.id}/purchase/")
    notification = Notification.objects.get(user=alice.user, event="item.purchased")

    assert purchased.status_code == 200
    assert notification.data["name"] == "Hamburger"
    purchaser = notification.data["purchased_by"]
    assert purchaser["display_name"] == (bob.user.get_full_name().strip() or bob.user.username)
    assert notification.data["purchased_at"] == purchased.json()["purchased_at"]


def test_open_food_facts_lookup_caches_and_adds_product(alice, make_list, monkeypatch, settings):
    settings.PRODUCTS_API_TIMEOUT = 2
    settings.PRODUCTS_API_CACHE_TTL = 60
    calls = []

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            return {
                "status": 1,
                "product": {
                    "code": "5901234123457",
                    "product_name": "Czekolada",
                    "brands": "Demo",
                    "image_url": "https://example.test/chocolate.jpg",
                },
            }

    def fake_get(url, params, headers, timeout):
        calls.append(url)
        return FakeResponse()

    monkeypatch.setattr("shopping.features.requests.get", fake_get)
    lookup_url = "/api/products/barcode/5901234123457/"
    assert alice.client.get(lookup_url).json()["name"] == "Czekolada"
    assert alice.client.get(lookup_url).json()["brand"] == "Demo"
    assert len(calls) == 1

    shopping_list = make_list(alice)
    added = alice.client.post(
        f"{lookup_url}add-to-list/",
        {"list_id": str(shopping_list.id), "quantity": "2"},
        format="json",
    )
    assert added.status_code == 201
    assert added.json()["barcode"] == "5901234123457"
    assert added.json()["image_url"] == "https://example.test/chocolate.jpg"
    assert len(calls) == 1


def test_external_product_api_failure_is_explicit(alice, monkeypatch):
    def fail(*args, **kwargs):
        raise requests.Timeout("timeout")

    monkeypatch.setattr("shopping.features.requests.get", fail)
    response = alice.client.get("/api/products/barcode/5901234123457/")
    assert response.status_code == 503
