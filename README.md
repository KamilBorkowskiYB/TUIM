# TUIM

## Uruchomienie lokalne

```powershell
docker compose up --build
docker compose exec backend python manage.py createsuperuser
```

Migracje bazy są wykonywane przy starcie kontenera backendu.
Po zmianach w kodzie backendu przebuduj obraz poleceniem `docker compose up --build`.

## Testy i CI/CD

- Backend: Pytest + pytest-django (`cd backend; python -m pytest -q`).
- Android: lokalne testy JUnit (`cd mobileApp; .\gradlew.bat testDebugUnitTest`).
- GitHub Actions uruchamia oba zestawy testów na push i pull request.
- Push na `main` po przejściu testów wdraża Compose na skonfigurowanym self-hosted runnerze z Dockerem.
- W folderze actions-runner\    .\run.cmd

Backend Django pobiera `SECRET_KEY` ze zmiennej środowiskowej lub z lokalnego `.env` (przez
`python-decouple`). Nie commituj prawdziwego klucza. Wartość wcześniej zapisana w kodzie należy
uznać za ujawnioną i zastąpić nową w `.env` oraz w sekrecie GitHub `TUIM_ENV_FILE`.
Testy CI używają osobnego sekretu GitHub `CI_DJANGO_SECRET_KEY`; ustaw go niezależnie od klucza
produkcyjnego.

## SonarCloud

Projekt `KamilBorkowskiYB_TUIM` korzysta z **Automatic Analysis** w SonarCloud. Nie wymaga to
lokalnego serwera, tokenu `SONAR_TOKEN` ani skanera w GitHub Actions; SonarCloud pobiera kod
z GitHub i analizuje domyślną gałąź oraz pull requesty.

Automatic Analysis działa niezależnie od workflow, więc deploy na `main` czeka na testy, ale
nie czeka na wynik Quality Gate. SonarCloud ignoruje `sonar-project.properties` przy Automatic
Analysis; dlatego konfiguracja CI-based analysis nie jest w tym repozytorium używana.

Uwaga: Gradle znajduje się w podkatalogu `mobileApp`, a Automatic Analysis wymaga pliku Gradle
w katalogu głównym repozytorium, aby wykryć projekt Gradle. Analiza Androida może więc wymagać
osobnego CI-based skanowania.