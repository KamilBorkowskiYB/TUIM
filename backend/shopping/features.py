import json
import logging

import requests
from django.conf import settings
from django.core.cache import cache
from rest_framework.exceptions import NotFound

from .exceptions import ExternalServiceError

logger = logging.getLogger(__name__)

OFF_API_URL = "https://world.openfoodfacts.org/api/v2/product"
GEMINI_API_URL = "https://generativelanguage.googleapis.com/v1beta/models"


def product_by_barcode(barcode: str) -> dict:
    cache_key = f"openfoodfacts:product:{barcode}"
    cached = cache.get(cache_key)
    if cached is not None:
        return cached

    try:
        response = requests.get(
            f"{OFF_API_URL}/{barcode}.json",
            params={"fields": "product_name,brands,image_url,quantity,code"},
            headers={"User-Agent": "TUIMShoppingList/1.0"},
            timeout=settings.PRODUCTS_API_TIMEOUT,
        )
        response.raise_for_status()
        payload = response.json()
        product = payload.get("product") or {}
        name = str(product.get("product_name") or "").strip()
        if payload.get("status") != 1 or not name:
            raise NotFound("Nie znaleziono produktu o podanym kodzie kreskowym.")
        result = {
            "barcode": str(product.get("code") or barcode),
            "name": name[:200],
            "brand": str(product.get("brands") or "")[:160],
            "quantity_label": str(product.get("quantity") or "")[:80],
            "image_url": str(product.get("image_url") or "")[:500],
            "source": "Open Food Facts",
            "source_url": f"https://world.openfoodfacts.org/product/{barcode}",
            "license": "ODbL-1.0",
        }
    except ExternalServiceError:
        raise
    except (requests.RequestException, ValueError, TypeError, AttributeError) as exc:
        logger.warning("Open Food Facts request failed: %s", exc)
        raise ExternalServiceError(
            "Katalog produktów jest chwilowo niedostępny."
        ) from exc

    cache.set(cache_key, result, settings.PRODUCTS_API_CACHE_TTL)
    return result


def generate_recipe(prompt: str, servings: int, restrictions: list[str], image: dict | None = None) -> dict:
    api_key = getattr(settings, "GEMINI_API_KEY", "")
    if not api_key:
        raise ExternalServiceError(
            "Asystent AI nie jest skonfigurowany. Ustaw GEMINI_API_KEY w środowisku backendu."
        )

    model = settings.GEMINI_MODEL
    parts = [
        {
            "text": (
                "Ułóż praktyczny przepis po polsku na podstawie prośby użytkownika. "
                "Zwróć wyłącznie JSON zgodny ze schematem odpowiedzi. Każdy składnik "
                "powinien mieć name, quantity jako liczbę lub null, unit jako krótki "
                "tekst lub pusty tekst oraz category. Instrukcje podaj jako listę kroków. "
                f"Liczba porcji: {servings}. Ograniczenia/dieta: "
                f"{', '.join(restrictions) or 'brak'}. Prośba: {prompt}"
            )
        }
    ]
    if image:
        parts.append(
            {
                "inline_data": {
                    "mime_type": image["mime_type"],
                    "data": image["data"],
                }
            }
        )

    url = f"{GEMINI_API_URL}/{model}:generateContent"
    try:
        response = requests.post(
            url,
            headers={"x-goog-api-key": api_key},
            json={
                "contents": [{"parts": parts}],
                "generationConfig": {"responseMimeType": "application/json"},
            },
            timeout=settings.GEMINI_API_TIMEOUT,
        )
        response.raise_for_status()
        payload = response.json()
        text = payload["candidates"][0]["content"]["parts"][0]["text"]
        draft = json.loads(text)
        if (
            not isinstance(draft, dict)
            or not isinstance(draft.get("title"), str)
            or not isinstance(draft.get("ingredients"), list)
            or not isinstance(draft.get("instructions"), list)
        ):
            raise ValueError("Gemini returned an invalid recipe shape")
        draft["title"] = draft["title"][:160]
        draft["description"] = str(draft.get("description") or "")[:500]
        draft["servings"] = servings
        draft["prep_time_minutes"] = draft.get("prep_time_minutes")
        return draft
    except (requests.RequestException, ValueError, TypeError, KeyError, IndexError) as exc:
        logger.warning("Gemini recipe generation failed: %s", exc)
        raise ExternalServiceError("Asystent AI nie zwrócił poprawnego przepisu.") from exc
