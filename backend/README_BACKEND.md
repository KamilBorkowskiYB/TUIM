# Backend – Shopping List (Django + DRF + Channels + Keycloak)

## Uruchomienie

W katalogu głównym repozytorium uzupełnij lokalny `.env` i uruchom `docker compose up --build`. API będzie dostępne
pod `http://localhost:8000/api/docs/` (Swagger), a Keycloak pod `http://localhost:8080`.
Użytkownicy testowi w realmie `shopping`: **alice / alice123**, **bob / bob123**.

Token do testów w Swaggerze/curl (client publiczny ma włączony password grant tylko na dev):
```
curl -s -d "client_id=shopping-mobile&grant_type=password&username=alice&password=alice123" \
  http://localhost:8080/realms/shopping/protocol/openid-connect/token
```

## Endpointy REST (prefiks `/api/`, nagłówek `Authorization: Bearer <JWT>`)
| Metoda | Ścieżka | Opis | FR |
|---|---|---|---|
| GET | `health/` | healthcheck (publiczny) | – |
| GET | `auth/config/` | adresy Keycloaka dla appki (publiczny) | 01 |
| POST | `auth/register/` | tworzy konto w Keycloak przez ograniczone konto serwisowe (publiczny, limit 5/h) | 01 |
| GET | `auth/me/` | zalogowany użytkownik | 01 |
| GET/POST | `lists/` | moje + udostępnione listy (`?archived=`), utworzenie | 02 |
| GET/PATCH/PUT/DELETE | `lists/{id}/` | szczegóły; zmiana/usunięcie tylko właściciel | 02 |
| POST | `lists/{id}/archive/`, `unarchive/` | archiwizacja (właściciel) | 02 |
| GET/POST | `lists/{id}/members/` | członkowie; dodanie po e-mailu/username (właściciel) | 03 |
| DELETE | `lists/{id}/members/{user_id}/` | odebranie dostępu (właściciel) / opuszczenie listy | 03 |
| POST | `lists/{id}/invites/` | kod zaproszenia (właściciel) | 03 |
| POST | `invites/accept/` | dołączenie kodem | 03 |
| GET/POST | `lists/{id}/items/` | produkty listy, dodanie | 04 |
| GET/PATCH/PUT/DELETE | `lists/{id}/items/{item_id}/` | podgląd/edycja/usunięcie | 04 |
| POST | `…/items/{id}/reserve/` · `release/` | „Ja to kupuję” / zwolnienie (409 gdy zajęte przez kogoś) | 05 |
| POST | `…/items/{id}/purchase/` · `unpurchase/` | odhaczenie / cofnięcie | 05 |
| GET | `lists/{id}/total/?currency=EUR` | suma szacunkowa + przeliczenie (NBP, cache, fallback) | 08 |
| GET | `exchange-rates/?...` | kursy walut z zewnętrznego API | 08 |

Błędy: 401 (brak/zły/wygasły token), 403 (brak uprawnień), 404 (cudza lista – nie ujawniamy istnienia),
400 (walidacja), 409 (konflikt rezerwacji), 503 (Keycloak/API zewnętrzne niedostępne).

`POST /api/auth/register/` przyjmuje `username`, `first_name`, `last_name`, `email` i `password` (minimum 8 znaków).
Backend tworzy konto przez Keycloak Admin API; sekret administracyjny nigdy nie trafia do aplikacji mobilnej.
W realmie `shopping` skonfiguruj poufnego klienta serwisowego z włączonym Service Account i przypisz
mu wyłącznie rolę `realm-management` → `manage-users`. W lokalnym `.env` ustaw
`KEYCLOAK_REGISTRATION_CLIENT_ID` i `KEYCLOAK_REGISTRATION_CLIENT_SECRET` z tego klienta, a następnie
zrestartuj backend. Bez tych ustawień endpoint zwraca `503`.

## Dodatkowe funkcje (prefiks `/api/`)

Wszystkie poniższe endpointy wymagają tokenu Bearer, chyba że podano inaczej.

| Metoda | Ścieżka | Opis |
|---|---|---|
| POST | `lists/{id}/copy/` | Kopiuje listę do konta użytkownika; opcjonalne `name` i `include_purchased` |
| GET | `lists/{id}/items/?sort=manual\|alphabetical\|category` | Sortowanie produktów |
| POST | `lists/{id}/items/reorder/` | Ustawia kolejność przez `{"item_ids":["uuid", ...]}` (musi zawierać wszystkie pozycje) |
| GET/POST | `categories/` | Lista prywatnych kategorii użytkownika / tworzenie (`name`, opcjonalnie `color` w formacie `#RRGGBB`) |
| GET/PATCH/DELETE | `categories/{id}/` | Odczyt i zarządzanie własną kategorią |
| GET/POST | `recipes/` | Prywatne przepisy / zapis przepisu; `?favorite=true` filtruje ulubione |
| GET/PATCH/DELETE | `recipes/{id}/` | Odczyt, edycja i usunięcie własnego przepisu |
| POST | `recipes/{id}/favorite/` | Przełącza ulubiony przepis |
| POST | `recipes/{id}/add-to-list/` | Dodaje wszystkie lub wskazane `ingredient_indices` do istniejącej listy (`list_id`) albo tworzy listę (`new_list_name`) |
| GET/POST | `meal-plans/?from=YYYY-MM-DD&to=YYYY-MM-DD` | Pobiera własny plan posiłków w zakresie dat / planuje własny przepis (`recipe_id`, `planned_for`, `meal_type`) |
| GET/DELETE | `meal-plans/{id}/` | Odczyt lub usunięcie własnego wpisu planu |
| POST | `meal-plans/{id}/add-to-list/` | Dodaje składniki zaplanowanego przepisu do listy |
| POST | `assistant/recipes/draft/` | Gemini tworzy szkic przepisu na podstawie `prompt`, `servings`, opcjonalnych `restrictions` i opcjonalnego obrazu Base64 (`image_data`, `image_mime_type`). Niczego nie zapisuje |
| GET | `products/barcode/{barcode}/` | Wyszukuje produkt po kodzie EAN w Open Food Facts (cache; zwraca źródło i licencję) |
| POST | `products/barcode/{barcode}/add-to-list/` | Wyszukuje produkt i dodaje go do listy wskazanej przez `list_id`; opcjonalnie `quantity` |
| GET | `products/suggestions/?q=&limit=` | Sugestie produktów na podstawie własnej historii zakupów |
| GET | `price-history/?product=&limit=` | Historia cen użytkownika, suma wydatków oraz średnia cena jednostkowa |
| GET | `notifications/?unread_only=&limit=` | Powiadomienia in-app i liczba nieprzeczytanych |
| POST | `notifications/{id}/read/` | Oznacza własne powiadomienie jako przeczytane |
| POST | `notifications/read-all/` | Oznacza wszystkie własne powiadomienia jako przeczytane |

Przy oznaczeniu produktu jako kupiony, jeśli podano cenę szacunkową, backend zapisuje ją jako wpis historii cen. Powiadomienia in-app powstają dla innych członków listy przy jej zmianach; są dostępne przez REST, a aktualizacje na żywo nadal przychodzą WebSocketem.

Gemini wymaga `GEMINI_API_KEY`. Opcjonalne ustawienia: `GEMINI_MODEL` (domyślnie `gemini-3.5-flash-lite`), `GEMINI_API_TIMEOUT` (sekundy, domyślnie `20`), `PRODUCTS_API_TIMEOUT` (domyślnie `5`) i `PRODUCTS_API_CACHE_TTL` (sekundy, domyślnie `21600`). Wyszukiwanie Open Food Facts nie wymaga klucza. Modułu promocji/gazetek na razie nie implementować; jeśli wrócicie do niego później, zacząć od jawnie oznaczonych ofert demonstracyjnych i wymiennego źródła danych, bez scrapowania prawdziwych sklepów.

Dla szkiców Gemini z obrazem limit `DATA_UPLOAD_MAX_MEMORY_SIZE` domyślnie wynosi 8 MB, aby pomieścić Base64 dla obrazów do 5 MB.

## WebSockety (FR-06)
* `ws://host:8000/ws/lists/<uuid>/` – zdarzenia jednej listy; `ws://host:8000/ws/me/` – `list.changed`, `list.shared` / `list.unshared` dla pozostałych urządzeń użytkownika.
* Token: nagłówek `Authorization: Bearer …` (OkHttp) lub `?token=…` (fallback).
* Koperta: `{"event":"item.reserved","list_id":"…","data":{…},"actor_id":5,"timestamp":"…"}`.
  Zdarzenia: `list.updated/archived/deleted`, `item.created/updated/deleted/reserved/released/purchased/unpurchased`,
  `member.added/removed`.
* Zmiany wysyłasz przez REST; WS służy do odbioru. `{"action":"ping"}` → `{"event":"pong"}`.
* Kody zamknięcia: **4401** zły token, **4403** brak dostępu / usunięto Cię z listy, **4404** lista usunięta.
* Po zerwaniu połączenia: reconnect + `GET lists/{id}/` i `…/items/` (pełny stan), żeby nic nie zgubić.

## Dla zespołu mobilnego
Rejestracja odbywa się natywnym formularzem aplikacji przez `POST /api/auth/register/`.
Logowanie używa Keycloak Direct Grant; publiczny klient `shopping-mobile` musi mieć włączone Direct Access Grants.
Emulator Androida widzi komputer jako `10.0.2.2` → ustaw `KEYCLOAK_PUBLIC_URL=http://10.0.2.2:8080`.

## Testy i GitHub Actions

Backend korzysta z Pytest + pytest-django; testy API i WebSocket używają bazy testowej SQLite oraz mocków, więc nie
wymagają uruchomionego PostgreSQL, Redis ani Keycloaka:

```powershell
cd backend
python -m pytest -q
```

Android używa lokalnych testów JUnit uruchamianych przez Gradle:

```powershell
cd mobileApp
.\gradlew.bat testDebugUnitTest
```

Workflow `.github/workflows/ci.yml` uruchamia oba zestawy testów na push i pull request. Deploy na lokalny komputer
uruchamia się wyłącznie po pushu na `main` i po przejściu testów.

## Deploy na własny komputer z Dockerem

Ponieważ komputer lokalny zwykle nie jest osiągalny z GitHub-hosted runnera, deploy korzysta z self-hosted runnera:

1. W repozytorium GitHub otwórz **Settings → Actions → Runners → New self-hosted runner** i zainstaluj runner
   na komputerze z Docker Desktop. Workflow oczekuje domyślnych etykiet `self-hosted` i `windows`.
2. Docker Desktop musi działać, a konto uruchamiające runnera musi mieć dostęp do polecenia `docker`.
3. W **Settings → Secrets and variables → Actions** dodaj sekret `TUIM_ENV_FILE` z pełną zawartością produkcyjnego
   pliku `.env` (nie dodawaj tego pliku do repozytorium). Ustaw `ALLOWED_HOSTS` oraz `KEYCLOAK_PUBLIC_URL` na adresy
   osiągalne z urządzeń klienckich, zamiast pozostawiać `localhost`.
4. Po mergu na `main`, gdy testy przejdą, runner wykona `docker compose up --build --detach`. Kontenery i wolumen
   `postgres_data` pozostają na komputerze, więc dane bazy przetrwają kolejne wdrożenia.

Self-hosted runner wykonuje kod z repozytorium z uprawnieniami konta Windows, więc nie uruchamiaj go dla
niezaufanych workflow ani nie dopuszczaj niezweryfikowanych zmian na `main`. Dla serwera dostępnego publicznie
bezpieczniejszym i stabilniejszym wariantem jest odrębny serwer Linux i deploy przez SSH.
