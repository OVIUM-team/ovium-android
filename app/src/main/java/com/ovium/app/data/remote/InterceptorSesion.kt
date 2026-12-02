package com.ovium.app.data.remote

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Agrega el token Bearer a las llamadas a nuestra API (menos al login) y avisa
 * cuando la API rechaza ese token con 401, que es cuando la sesión venció.
 *
 * Un 401 del login no cuenta: ahí significa usuario o contraseña incorrectos.
 */
class InterceptorSesion(
    private val urlBase: HttpUrl,
    private val token: () -> String?,
    private val alVencer: (tokenRechazado: String) -> Unit
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val solicitud = chain.request()
        val url = solicitud.url
        val mismaApi = url.scheme == urlBase.scheme &&
            url.host == urlBase.host && url.port == urlBase.port
        val esLogin = url.encodedPath == urlBase.resolve("auth/login")?.encodedPath
        val tokenEnviado = if (mismaApi && !esLogin && solicitud.header("Authorization") == null) {
            token()
        } else {
            null
        }

        val autenticada = if (tokenEnviado != null) {
            solicitud.newBuilder().header("Authorization", "Bearer $tokenEnviado").build()
        } else {
            solicitud
        }
        val respuesta = chain.proceed(autenticada)
        if (tokenEnviado != null && respuesta.code == 401) {
            alVencer(tokenEnviado)
        }
        return respuesta
    }
}
