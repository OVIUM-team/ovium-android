package com.ovium.app.data.sync

import androidx.work.ListenableWorker
import com.ovium.app.data.local.PesajeEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SincronizadorPesajesTest {

    private class LocalesFalsos(
        pesajes: List<PesajeEntity>,
        private val ranchos: Map<String, String> = mapOf("oveja-1" to "rancho-1", "oveja-2" to "rancho-1")
    ) : PesajesLocales {
        val estados = pesajes.associate { it.id to it.estadoSincronizacion }.toMutableMap()
        val mensajes = mutableMapOf<String, String?>()
        private val todos = pesajes

        override suspend fun pendientes() =
            todos.filter { estados[it.id] == EstadoSincronizacion.PENDIENTE }

        override suspend fun ranchoDeAnimal(animalId: String) = ranchos[animalId]

        override suspend fun marcar(id: String, estado: String, mensaje: String?) {
            estados[id] = estado
            mensajes[id] = mensaje
        }
    }

    private class RemotosFalsos(
        private val respuestas: Map<String, RespuestaEnvio>,
        private val registradosEnApi: Set<String>? = emptySet()
    ) : PesajesRemotos {
        val enviados = mutableListOf<Pair<String, String>>()
        var consultas = 0

        override suspend fun enviar(ranchoId: String, pesaje: PesajeEntity): RespuestaEnvio {
            enviados += ranchoId to pesaje.id
            return respuestas.getValue(pesaje.id)
        }

        override suspend fun idsRegistrados(ranchoId: String, animalId: String): Set<String>? {
            consultas++
            return registradosEnApi
        }
    }

    private fun pesaje(id: String, animal: String = "oveja-1", estado: String = "pendiente") = PesajeEntity(
        id = id, animalId = animal, fecha = "2026-11-20", tipo = "evaluacion",
        pesoCent = 3250L, registradoPor = "usuario-1", estadoSincronizacion = estado
    )

    @Test
    fun respuesta200o201PasaASincronizadoYUsaElRanchoDelAnimal() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a"), pesaje("b", animal = "oveja-2")))
        val remotos = RemotosFalsos(mapOf("a" to RespuestaEnvio.Exito, "b" to RespuestaEnvio.Http(200, null)))

        val resumen = SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(ResumenSincronizacion(sincronizados = 2), resumen)
        assertEquals("sincronizado", locales.estados["a"])
        assertEquals("sincronizado", locales.estados["b"])
        assertEquals(listOf("rancho-1" to "a", "rancho-1" to "b"), remotos.enviados)
    }

    @Test
    fun soloEnviaLosPendientes() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a", estado = "sincronizado"), pesaje("b", estado = "error"), pesaje("c")))
        val remotos = RemotosFalsos(mapOf("c" to RespuestaEnvio.Exito))

        SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(listOf("rancho-1" to "c"), remotos.enviados)
    }

    @Test
    fun sinRedSeQuedaPendienteYNoIntentaLosDemas() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a"), pesaje("b")))
        val remotos = RemotosFalsos(mapOf("a" to RespuestaEnvio.SinRed, "b" to RespuestaEnvio.Exito))

        val resumen = SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(ResumenSincronizacion(pendientes = 2), resumen)
        assertEquals("pendiente", locales.estados["a"])
        assertEquals("pendiente", locales.estados["b"])
        assertEquals(1, remotos.enviados.size)
    }

    @Test
    fun respuesta401SeQuedaPendiente() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a")))
        val remotos = RemotosFalsos(mapOf("a" to RespuestaEnvio.Http(401, "Token inválido")))

        val resumen = SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(ResumenSincronizacion(pendientes = 1), resumen)
        assertEquals("pendiente", locales.estados["a"])
        assertNull(locales.mensajes["a"])
    }

    @Test
    fun errorDelServidorSeQuedaPendiente() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a")))
        val remotos = RemotosFalsos(mapOf("a" to RespuestaEnvio.Http(503, "Base de datos no disponible")))

        val resumen = SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(1, resumen.pendientes)
        assertEquals("pendiente", locales.estados["a"])
    }

    @Test
    fun respuesta422PasaAErrorConElMensajeDeLaApiYSigueConLosDemas() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a"), pesaje("b")))
        val remotos = RemotosFalsos(mapOf(
            "a" to RespuestaEnvio.Http(422, "Fecha de pesaje fuera del historial del animal"),
            "b" to RespuestaEnvio.Exito
        ))

        val resumen = SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(ResumenSincronizacion(sincronizados = 1, conError = 1), resumen)
        assertEquals("error", locales.estados["a"])
        assertEquals("Fecha de pesaje fuera del historial del animal", locales.mensajes["a"])
        assertEquals("sincronizado", locales.estados["b"])
    }

    @Test
    fun respuesta409ConElMismoIdEnLaApiPasaASincronizado() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("ABC-1")))
        val remotos = RemotosFalsos(
            mapOf("ABC-1" to RespuestaEnvio.Http(409, "El identificador de pesaje ya existe")),
            registradosEnApi = setOf("abc-1", "otro")
        )

        val resumen = SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(ResumenSincronizacion(sincronizados = 1), resumen)
        assertEquals("sincronizado", locales.estados["ABC-1"])
        assertEquals(1, remotos.consultas)
    }

    @Test
    fun respuesta409SinElIdEnLaApiPasaAError() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a")))
        val remotos = RemotosFalsos(
            mapOf("a" to RespuestaEnvio.Http(409, "Referencia inválida")),
            registradosEnApi = setOf("otro")
        )

        val resumen = SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(1, resumen.conError)
        assertEquals("error", locales.estados["a"])
        assertTrue(locales.mensajes["a"]!!.startsWith("Conflicto (409)"))
    }

    @Test
    fun respuesta409SinPoderConsultarLaApiSeQuedaPendiente() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a")))
        val remotos = RemotosFalsos(mapOf("a" to RespuestaEnvio.Http(409, null)), registradosEnApi = null)

        val resumen = SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals(1, resumen.pendientes)
        assertEquals("pendiente", locales.estados["a"])
    }

    @Test
    fun respuesta403PasaAErrorPorqueReintentarNoLoArregla() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a")))
        val remotos = RemotosFalsos(mapOf("a" to RespuestaEnvio.Http(403, "Sin permiso para este rancho")))

        SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals("error", locales.estados["a"])
        assertEquals("La API respondió HTTP 403: Sin permiso para este rancho", locales.mensajes["a"])
    }

    @Test
    fun animalQueNoEstaEnElDispositivoPasaAErrorSinLlamarALaApi() = runTest {
        val locales = LocalesFalsos(listOf(pesaje("a", animal = "desconocido")))
        val remotos = RemotosFalsos(emptyMap())

        SincronizadorPesajes(locales, remotos).sincronizar()

        assertEquals("error", locales.estados["a"])
        assertTrue(remotos.enviados.isEmpty())
    }

    @Test
    fun colaVaciaTerminaSinLlamarALaApi() = runTest {
        val remotos = RemotosFalsos(emptyMap())
        val resumen = SincronizadorPesajes(LocalesFalsos(emptyList()), remotos).sincronizar()
        assertEquals(ResumenSincronizacion(), resumen)
        assertTrue(remotos.enviados.isEmpty())
    }

    @Test
    fun elWorkerReintentaSiQuedanPendientesYTerminaSiNo() {
        assertEquals(
            ListenableWorker.Result.retry(),
            SincronizacionPesajesWorker.resultadoPara(ResumenSincronizacion(sincronizados = 1, pendientes = 2))
        )
        assertEquals(
            ListenableWorker.Result.success(),
            SincronizacionPesajesWorker.resultadoPara(ResumenSincronizacion(sincronizados = 1, conError = 1))
        )
    }

    @Test
    fun detalleDeErrorLeeTextoYListasDeValidacionDeFastApi() {
        assertEquals("Fecha inválida", detalleDeError("""{"detail":"Fecha inválida"}"""))
        assertEquals(
            "peso: Input should be greater than 0; tipo: Input should be 'evaluacion'",
            detalleDeError(
                """{"detail":[{"loc":["body","peso"],"msg":"Input should be greater than 0"},""" +
                    """{"loc":["body","tipo"],"msg":"Input should be 'evaluacion'"}]}"""
            )
        )
        assertNull(detalleDeError("<html>error</html>"))
        assertNull(detalleDeError(null))
    }
}
