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
- Push na `main` po przejściu testów i analizy SonarQube wdraża Compose na skonfigurowanym self-hosted runnerze z Dockerem.
- W folderze actions-runner\    .\run.cmd

Backend Django pobiera `SECRET_KEY` ze zmiennej środowiskowej lub z lokalnego `.env` (przez
`python-decouple`). Nie commituj prawdziwego klucza. Wartość wcześniej zapisana w kodzie należy
uznać za ujawnioną i zastąpić nową w `.env` oraz w sekrecie GitHub `TUIM_ENV_FILE`.
Testy CI używają osobnego sekretu GitHub `CI_DJANGO_SECRET_KEY`; ustaw go niezależnie od klucza
produkcyjnego.

## SonarCloud

Analiza używa istniejącego projektu SonarCloud `KamilBorkowskiYB_TUIM`; serwer SonarQube nie
musi działać lokalnie ani na self-hosted runnerze. Workflow wysyła analizę bezpośrednio do
SonarCloud z GitHub-hosted runnera. Ustawienia projektu są w `sonar-project.properties`.

W SonarCloud otwórz **My Account → Security → Generate Tokens**, utwórz token typu
**Project Analysis** dla tego projektu i skopiuj go od razu. Dodaj go w GitHub:
**Settings → Secrets and variables → Actions → New repository secret**, pod nazwą `SONAR_TOKEN`.

Skan działa dla pushy oraz PR-ów z tego repozytorium; PR-y z forków są pomijane, bo GitHub nie
udostępnia im sekretów repozytorium. Push na `main` wdroży aplikację dopiero po przejściu
Quality Gate. Aktualna konfiguracja analizuje backend Python; aplikacja Android/Gradle wymaga
osobnego skanowania przez SonarScanner for Gradle.