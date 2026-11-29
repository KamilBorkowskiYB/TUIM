# TUIM Android app

Android client built with Kotlin, Jetpack Compose, Room, Retrofit, OkHttp, and AppAuth.

## Run on the Android emulator

Start the backend and Keycloak with Docker Compose from the repository root, then install the app:

```powershell
.\gradlew.bat installDebug
```

The default API URL points to `http://10.0.2.2:8000/`, which routes from the Android emulator to the host machine. Override it for another device or environment with Gradle properties:

```powershell
.\gradlew.bat installDebug -PTUIM_API_BASE_URL=http://10.0.2.2:8000/ -PTUIM_WS_BASE_URL=ws://10.0.2.2:8000/
```

The app gets Keycloak authorization and token endpoints from `GET /api/auth/config/` and uses Authorization Code + PKCE. Login opens a browser tab for Keycloak and returns to the app after authentication. The Keycloak client redirect URI and the app's `REDIRECT_URI` / `appAuthRedirectScheme` must match; the current configured URI is `com.example.shoppinglist:/oauth2redirect`.

For emulator login, Keycloak's public URL must be reachable at `http://10.0.2.2:8080`. On a physical phone, use the computer's private Wi-Fi IPv4 address instead, set `KEYCLOAK_PUBLIC_URL` in the root `.env` to `http://<computer-ip>:8080`, and use that same IP for the app's API and WebSocket Gradle properties above. Keep the phone and computer on the same local network. Debug builds allow HTTP Keycloak connections on the emulator host or a private IPv4 address; release builds require HTTPS.

Use the development test accounts provisioned by the backend/Keycloak configuration, or create the user in the `shopping` realm.

## App functionality

- Lists can be created, edited, archived/restored, and deleted by their owner.
- Owners can add members by username or email, remove members, and create invitation codes. Members can leave a shared list or join one using an invitation code.
- Products support create/edit/delete, supported units, category, note, optional unit price, reservation, and purchased status.
- List totals default to the list currency, refresh when product data changes, and can be converted to another currency with the rate/date shown alongside the converted total.
- List and product updates are synchronized through REST and WebSockets. The app refreshes on screen resume and after receiving events; no manual refresh button is needed.
- Archived lists are shown separately and can be restored by their owner. List creation defaults to PLN; currency can be changed when editing the list.
- Product notes are shown inline, categories are visible with product details, and quantities/prices omit unnecessary trailing decimal zeros.

## Build and tests

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```
