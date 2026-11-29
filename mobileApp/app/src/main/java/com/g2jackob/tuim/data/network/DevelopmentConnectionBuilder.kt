package com.g2jackob.tuim.data.network

import android.net.Uri
import com.g2jackob.tuim.BuildConfig
import net.openid.appauth.connectivity.ConnectionBuilder
import java.net.HttpURLConnection
import java.net.URL

class DevelopmentConnectionBuilder : ConnectionBuilder {
    override fun openConnection(uri: Uri): HttpURLConnection {
        val isEmulatorKeycloakHttp =
            BuildConfig.DEBUG &&
                uri.scheme == "http" &&
                uri.host == EMULATOR_HOST &&
                uri.port == KEYCLOAK_PORT
        val isPrivateNetworkKeycloakHttp =
            BuildConfig.DEBUG &&
                uri.scheme == "http" &&
                uri.port == KEYCLOAK_PORT &&
                uri.host?.let(::isPrivateIpv4Address) == true
        require(uri.scheme == "https" || isEmulatorKeycloakHttp || isPrivateNetworkKeycloakHttp) {
            "AppAuth requires HTTPS except for local Keycloak endpoints in debug builds"
        }
        return URL(uri.toString()).openConnection() as HttpURLConnection
    }

    private companion object {
        const val EMULATOR_HOST = "10.0.2.2"
        const val KEYCLOAK_PORT = 8080
    }
}

internal fun isPrivateIpv4Address(host: String): Boolean {
    val octets = host.split(".").mapNotNull(String::toIntOrNull)
    if (octets.size != 4 || octets.any { it !in 0..255 }) return false
    return octets[0] == 10 ||
        (octets[0] == 172 && octets[1] in 16..31) ||
        (octets[0] == 192 && octets[1] == 168)
}
