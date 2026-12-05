from django.conf import settings
from drf_spectacular.utils import extend_schema
from rest_framework.permissions import AllowAny
from rest_framework.response import Response
from rest_framework import status
from rest_framework.throttling import ScopedRateThrottle
from rest_framework.views import APIView

from .registration import (
    RegistrationRejected,
    RegistrationUnavailable,
    UserAlreadyExists,
    create_keycloak_user,
)
from .serializers import MeSerializer, RegistrationSerializer


class MeView(APIView):
    """Dane zalogowanego użytkownika (przydatne do sprawdzenia, czy token działa)."""

    @extend_schema(responses=MeSerializer)
    def get(self, request):
        return Response(MeSerializer(request.user).data)


class AuthConfigView(APIView):
    """Publiczna konfiguracja Keycloaka dla aplikacji mobilnej."""

    authentication_classes: list = []
    permission_classes = [AllowAny]

    @extend_schema(responses=dict)
    def get(self, request):
        issuer = settings.KEYCLOAK_ISSUER.rstrip("/")
        oidc = f"{issuer}/protocol/openid-connect"
        return Response(
            {
                "issuer": issuer,
                "client_id": settings.KEYCLOAK_MOBILE_CLIENT_ID,
                "authorization_endpoint": f"{oidc}/auth",
                "token_endpoint": f"{oidc}/token",
                "registration_endpoint": f"{oidc}/registrations",
                "end_session_endpoint": f"{oidc}/logout",
                "jwks_uri": f"{oidc}/certs",
            }
        )


class RegistrationView(APIView):
    authentication_classes: list = []
    permission_classes = [AllowAny]
    throttle_classes = [ScopedRateThrottle]
    throttle_scope = "registration"

    @extend_schema(request=RegistrationSerializer, responses=dict)
    def post(self, request):
        serializer = RegistrationSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        data = serializer.validated_data
        try:
            create_keycloak_user(
                data["username"],
                data["email"],
                data["password"],
                data["first_name"],
                data["last_name"],
            )
        except UserAlreadyExists:
            return Response(
                {"detail": "Nazwa użytkownika lub adres e-mail jest już zajęty."},
                status=status.HTTP_409_CONFLICT,
            )
        except RegistrationRejected:
            return Response(
                {"detail": "Keycloak odrzucił podane dane rejestracji."},
                status=status.HTTP_400_BAD_REQUEST,
            )
        except RegistrationUnavailable:
            return Response(
                {"detail": "Rejestracja jest chwilowo niedostępna."},
                status=status.HTTP_503_SERVICE_UNAVAILABLE,
            )

        return Response(
            {"detail": "Konto utworzone. Możesz się zalogować."},
            status=status.HTTP_201_CREATED,
        )
