import requests
from django.conf import settings


class RegistrationUnavailable(Exception):
    pass


class UserAlreadyExists(Exception):
    pass


class RegistrationRejected(Exception):
    pass


def create_keycloak_user(
    username: str,
    email: str,
    password: str,
    first_name: str,
    last_name: str,
) -> None:
    client_id = getattr(settings, "KEYCLOAK_REGISTRATION_CLIENT_ID", "")
    client_secret = getattr(settings, "KEYCLOAK_REGISTRATION_CLIENT_SECRET", "")
    if not client_id or not client_secret:
        raise RegistrationUnavailable

    oidc_url = (
        f"{settings.KEYCLOAK_INTERNAL_URL}/realms/{settings.KEYCLOAK_REALM}"
        "/protocol/openid-connect"
    )
    try:
        token_response = requests.post(
            f"{oidc_url}/token",
            data={
                "grant_type": "client_credentials",
                "client_id": client_id,
                "client_secret": client_secret,
            },
            timeout=5,
        )
        if token_response.status_code != 200:
            raise RegistrationUnavailable
        try:
            token_payload = token_response.json()
        except ValueError as exc:
            raise RegistrationUnavailable from exc
        access_token = (
            token_payload.get("access_token")
            if isinstance(token_payload, dict)
            else None
        )
        if not access_token:
            raise RegistrationUnavailable

        user_response = requests.post(
            f"{settings.KEYCLOAK_INTERNAL_URL}/admin/realms/{settings.KEYCLOAK_REALM}/users",
            json={
                "username": username,
                "firstName": first_name,
                "lastName": last_name,
                "email": email,
                "enabled": True,
                "emailVerified": False,
                "credentials": [
                    {"type": "password", "value": password, "temporary": False}
                ],
            },
            headers={"Authorization": f"Bearer {access_token}"},
            timeout=5,
        )
    except requests.RequestException as exc:
        raise RegistrationUnavailable from exc

    if user_response.status_code == 409:
        raise UserAlreadyExists
    if user_response.status_code in (400, 422):
        raise RegistrationRejected
    if user_response.status_code != 201:
        raise RegistrationUnavailable
