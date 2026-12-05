import json
import logging
import time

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
                "Ułóż praktyczny przepis po polsku na podstawie prośby użytkownika i "
                "opcjonalnego obrazu. Zwróć wyłącznie jeden obiekt JSON, bez markdownu, "
                'o dokładnym kształcie: {"title":"...", "description":"...", '
                '"prep_time_minutes":20, "ingredients":[{"name":"...", "quantity":1, '
                '"unit":"...", "category":"...", "note":""}], "instructions":["..."]}. '
                "Lista składników i instrukcji musi być niepusta. Ilość może być liczbą "
                "lub null, a prep_time_minutes liczbą całkowitą lub null. Nie pomijaj "
                "żadnego z wymaganych pól. "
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
        for attempt in range(2):
            response = requests.post(
                url,
                headers={"x-goog-api-key": api_key},
                json={
                    "contents": [{"parts": parts}],
                    "generationConfig": {"responseMimeType": "application/json"},
                },
                timeout=settings.GEMINI_API_TIMEOUT,
            )
            try:
                response.raise_for_status()
            except requests.HTTPError as exc:
                if (
                    attempt == 0
                    and exc.response is not None
                    and exc.response.status_code == 503
                ):
                    time.sleep(1)
                    continue
                raise
            break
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
    except requests.HTTPError as exc:
        status_code = exc.response.status_code if exc.response is not None else None
        if status_code == 404:
            detail = (
                f"Model Gemini '{model}' jest niedostępny. "
                "Ustaw GEMINI_MODEL na dostępny model, np. gemini-3.5-flash-lite."
            )
        elif status_code == 429:
            detail = "Gemini osiągnął limit zapytań lub użycia. Spróbuj ponownie później."
        elif status_code == 403:
            detail = "Gemini odrzucił klucz API. Sprawdź uprawnienia i limit klucza."
        else:
            detail = "Gemini chwilowo nie może wygenerować przepisu."
        logger.warning("Gemini recipe generation failed with HTTP %s", status_code)
        raise ExternalServiceError(detail) from exc
    except (requests.RequestException, ValueError, TypeError, KeyError, IndexError) as exc:
        logger.warning("Gemini recipe generation failed: %s", exc)
        raise ExternalServiceError("Asystent AI nie zwrócił poprawnego przepisu.") from exc
