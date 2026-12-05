from unittest.mock import Mock

import pytest
from django.test import override_settings

pytestmark = pytest.mark.django_db


@override_settings(
    KEYCLOAK_REGISTRATION_CLIENT_ID="tuim-registration",
    KEYCLOAK_REGISTRATION_CLIENT_SECRET="test-secret",
)
def test_registration_creates_keycloak_user(anon, monkeypatch):
    from accounts import registration

    token_response = Mock(status_code=200)
    token_response.json.return_value = {"access_token": "service-token"}
    create_response = Mock(status_code=201)
    post = Mock(side_effect=[token_response, create_response])
    monkeypatch.setattr(registration.requests, "post", post)

    response = anon.post(
        "/api/auth/register/",
        {
            "username": "new-user",
            "first_name": "New",
            "last_name": "User",
            "email": "NEW@example.com",
            "password": "secure-pass-123",
        },
        format="json",
    )

    assert response.status_code == 201
    assert response.json()["detail"] == "Konto utworzone. Możesz się zalogować."
    assert post.call_count == 2
    assert post.call_args_list[0].kwargs["data"]["grant_type"] == "client_credentials"
    create_user = post.call_args_list[1]
    assert create_user.kwargs["headers"]["Authorization"] == "Bearer service-token"
    assert create_user.kwargs["json"]["firstName"] == "New"
    assert create_user.kwargs["json"]["lastName"] == "User"
    assert create_user.kwargs["json"]["email"] == "new@example.com"
    assert create_user.kwargs["json"]["credentials"][0]["value"] == "secure-pass-123"


def test_registration_requires_valid_fields(anon, monkeypatch):
    from accounts import registration

    post = Mock()
    monkeypatch.setattr(registration.requests, "post", post)

    response = anon.post(
        "/api/auth/register/",
        {
            "username": "ab",
            "first_name": "New",
            "last_name": "User",
            "email": "not-an-email",
            "password": "short",
        },
        format="json",
    )

    assert response.status_code == 400
    post.assert_not_called()


@override_settings(
    KEYCLOAK_REGISTRATION_CLIENT_ID="tuim-registration",
    KEYCLOAK_REGISTRATION_CLIENT_SECRET="test-secret",
)
def test_registration_reports_duplicate_user(anon, monkeypatch):
    from accounts import registration

    token_response = Mock(status_code=200)
    token_response.json.return_value = {"access_token": "service-token"}
    conflict_response = Mock(status_code=409)
    monkeypatch.setattr(
        registration.requests,
        "post",
        Mock(side_effect=[token_response, conflict_response]),
    )

    response = anon.post(
        "/api/auth/register/",
        {
            "username": "taken",
            "first_name": "Taken",
            "last_name": "User",
            "email": "taken@example.com",
            "password": "secure-pass-123",
        },
        format="json",
    )

    assert response.status_code == 409
    assert "zajęty" in response.json()["detail"]


def test_registration_is_unavailable_without_service_credentials(anon, monkeypatch):
    from accounts import registration

    post = Mock()
    monkeypatch.setattr(registration.requests, "post", post)

    response = anon.post(
        "/api/auth/register/",
        {
            "username": "new-user",
            "first_name": "New",
            "last_name": "User",
            "email": "new@example.com",
            "password": "secure-pass-123",
        },
        format="json",
    )

    assert response.status_code == 503
    post.assert_not_called()
