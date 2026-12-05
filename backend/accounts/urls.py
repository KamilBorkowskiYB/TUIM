from django.urls import path

from .views import AuthConfigView, MeView, RegistrationView

urlpatterns = [
    path("auth/me/", MeView.as_view(), name="auth-me"),
    path("auth/config/", AuthConfigView.as_view(), name="auth-config"),
    path("auth/register/", RegistrationView.as_view(), name="auth-register"),
]
