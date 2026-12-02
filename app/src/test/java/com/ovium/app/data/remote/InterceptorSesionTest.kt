package com.ovium.app.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InterceptorSesionTest {

    private val urlBase = "https://api.ovium.test/".toHttpUrl()

    /** Cliente que nunca sale a la red: el último interceptor responde con [codigo]. */
    private inner class Escenario(var token: String? = "token-1", private val codigo: Int = 200) {
        val vencidos = mutableListOf<String>()
        var autorizacionEnviada: String? = null

        private val cliente = OkHttpClient.Builder()
            .addInterceptor(InterceptorSesion(urlBase, { token }, { vencidos += it }))
            .addInterceptor { chain ->
                autorizacionEnviada = chain.request().header("Authorization")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(codigo)
                    .message("prueba")
                    .body("{}".toResponseBody())
                    .build()
            }
            .build()

        fun llamar(url: String): Int =
            cliente.newCall(Request.Builder().url(url).build()).execute().use { it.code }
    }

    @Test
    fun agregaElTokenALasLlamadasDeLaApi() {
        val escenario = Escenario()
        escenario.llamar("https://api.ovium.test/ranchos")
        assertEquals("Bearer token-1", escenario.autorizacionEnviada)
    }

    @Test
    fun noAgregaElTokenAlLogin() {
        val escenario = Escenario()
        escenario.llamar("https://api.ovium.test/auth/login")
        assertNull(escenario.autorizacionEnviada)
    }

    @Test
    fun noAgregaElTokenAOtrosSitios() {
        val escenario = Escenario()
        escenario.llamar("https://otro-sitio.test/ranchos")
        assertNull(escenario.autorizacionEnviada)
    }

    @Test
    fun unaRespuesta401ConTokenAvisaQueLaSesionVencio() {
        val escenario = Escenario(codigo = 401)
        assertEquals(401, escenario.llamar("https://api.ovium.test/ranchos"))
        assertEquals(listOf("token-1"), escenario.vencidos)
    }

    @Test
    fun un401DelLoginNoEsSesionVencida() {
        val escenario = Escenario(codigo = 401)
        escenario.llamar("https://api.ovium.test/auth/login")
        assertTrue(escenario.vencidos.isEmpty())
    }

    @Test
    fun un401SinTokenNoAvisaDeNuevo() {
        val escenario = Escenario(token = null, codigo = 401)
        escenario.llamar("https://api.ovium.test/ranchos")
        assertTrue(escenario.vencidos.isEmpty())
    }

    @Test
    fun otrasRespuestasNoCierranLaSesion() {
        listOf(200, 201, 403, 404, 422, 500).forEach { codigo ->
            val escenario = Escenario(codigo = codigo)
            escenario.llamar("https://api.ovium.test/ranchos")
            assertTrue("HTTP $codigo", escenario.vencidos.isEmpty())
        }
    }
}
