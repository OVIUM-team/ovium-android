package com.ovium.app.data.remote

import android.content.Context
import android.content.SharedPreferences
import com.ovium.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/** Crea el cliente Retrofit. La URL viene de BuildConfig.API_URL (local.properties). */
object ApiClient {

    const val AVISO_SESION_VENCIDA = "Tu sesión venció. Inicia sesión de nuevo."

    private lateinit var preferencias: SharedPreferences
    private val urlBase by lazy { BuildConfig.API_URL.toHttpUrl() }

    private val _requiereLogin = MutableStateFlow(false)

    /** true cuando la API rechazó el token y hay que volver al login. */
    val requiereLogin: StateFlow<Boolean> = _requiereLogin.asStateFlow()

    @Volatile
    private var aviso: String? = null

    fun inicializar(contexto: Context) {
        preferencias = contexto.applicationContext.getSharedPreferences(
            "ovium_sesion", Context.MODE_PRIVATE
        )
    }

    fun tokenGuardado(): String? =
        preferencias.getString("access_token", null)?.takeIf { it.isNotBlank() }

    fun guardarToken(token: String) {
        preferencias.edit().putString("access_token", token).apply()
        aviso = null
        _requiereLogin.value = false
    }

    /** Borra el token. Los registros pendientes se quedan y se envían al volver a entrar. */
    fun cerrarSesion(mensaje: String? = null) {
        preferencias.edit().remove("access_token").apply()
        aviso = mensaje
    }

    /** Mensaje para mostrar una vez en el login (por ejemplo, sesión vencida). */
    fun tomarAviso(): String? = aviso.also { aviso = null }

    @Synchronized
    private fun sesionVencida(tokenRechazado: String) {
        // Solo si sigue siendo el token actual: una respuesta vieja no debe
        // cerrar una sesión que se acaba de iniciar.
        if (tokenGuardado() == tokenRechazado) {
            cerrarSesion(AVISO_SESION_VENCIDA)
            _requiereLogin.value = true
        }
    }

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(InterceptorSesion(urlBase, ::tokenGuardado, ::sesionVencida))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val service: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
