package com.ovium.app.data.sync

import com.ovium.app.data.local.PesajeEntity

object EstadoSincronizacion {
    const val PENDIENTE = "pendiente"
    const val SINCRONIZADO = "sincronizado"
    const val ERROR = "error"
}

/** Lo que la cola necesita de Room. */
interface PesajesLocales {
    suspend fun pendientes(): List<PesajeEntity>
    suspend fun ranchoDeAnimal(animalId: String): String?
    suspend fun marcar(id: String, estado: String, mensaje: String?)
}

/** Resultado de enviar un pesaje a la API. */
sealed interface RespuestaEnvio {
    data object Exito : RespuestaEnvio
    data object SinRed : RespuestaEnvio
    data class Http(val codigo: Int, val detalle: String?) : RespuestaEnvio
}

/** Lo que la cola necesita de la API. */
interface PesajesRemotos {
    suspend fun enviar(ranchoId: String, pesaje: PesajeEntity): RespuestaEnvio

    /** Ids de pesajes que la API tiene para el animal, o null si no se pudieron consultar. */
    suspend fun idsRegistrados(ranchoId: String, animalId: String): Set<String>?
}

data class ResumenSincronizacion(
    val sincronizados: Int = 0,
    val conError: Int = 0,
    /** Pesajes que siguen pendientes y se deben reintentar (sin red, 401 o falla del servidor). */
    val pendientes: Int = 0
)

/**
 * Envía los pesajes pendientes. Reglas:
 * - 2xx: sincronizado.
 * - Sin red, 401, 408, 429 o 5xx: sigue pendiente y se reintenta más tarde.
 * - 422 y otros 4xx (403, 404...): error con el mensaje de la API.
 * - 409: sincronizado solo si el GET de pesajes del animal confirma el mismo id.
 */
class SincronizadorPesajes(
    private val locales: PesajesLocales,
    private val remotos: PesajesRemotos
) {
    suspend fun sincronizar(): ResumenSincronizacion {
        val cola = locales.pendientes()
        var sincronizados = 0
        var conError = 0

        cola.forEachIndexed { indice, pesaje ->
            val ranchoId = locales.ranchoDeAnimal(pesaje.animalId)
            if (ranchoId == null) {
                locales.marcar(pesaje.id, EstadoSincronizacion.ERROR, "El animal no está en el dispositivo.")
                conError++
                return@forEachIndexed
            }
            val decision = decidir(ranchoId, pesaje, remotos.enviar(ranchoId, pesaje))
            when (decision) {
                Decision.Sincronizado -> {
                    locales.marcar(pesaje.id, EstadoSincronizacion.SINCRONIZADO, null)
                    sincronizados++
                }
                is Decision.Error -> {
                    locales.marcar(pesaje.id, EstadoSincronizacion.ERROR, decision.mensaje)
                    conError++
                }
                // Sin red, sesión vencida o servidor caído: los demás fallarían igual.
                Decision.ReintentarTodo -> return ResumenSincronizacion(
                    sincronizados, conError, pendientes = cola.size - indice
                )
            }
        }
        return ResumenSincronizacion(sincronizados, conError, pendientes = 0)
    }

    private suspend fun decidir(ranchoId: String, pesaje: PesajeEntity, respuesta: RespuestaEnvio): Decision =
        when (respuesta) {
            RespuestaEnvio.Exito -> Decision.Sincronizado
            RespuestaEnvio.SinRed -> Decision.ReintentarTodo
            is RespuestaEnvio.Http -> when (val codigo = respuesta.codigo) {
                in 200..299 -> Decision.Sincronizado
                401, 408, 429, in 500..599 -> Decision.ReintentarTodo
                409 -> confirmarConflicto(ranchoId, pesaje, respuesta.detalle)
                422 -> Decision.Error(respuesta.detalle ?: "La API rechazó los datos del pesaje (422).")
                else -> Decision.Error(
                    "La API respondió HTTP $codigo" + (respuesta.detalle?.let { ": $it" } ?: ".")
                )
            }
        }

    private suspend fun confirmarConflicto(ranchoId: String, pesaje: PesajeEntity, detalle: String?): Decision {
        val ids = remotos.idsRegistrados(ranchoId, pesaje.animalId) ?: return Decision.ReintentarTodo
        return if (ids.any { it.equals(pesaje.id, ignoreCase = true) }) {
            Decision.Sincronizado
        } else {
            Decision.Error(
                "Conflicto (409): la API no tiene este pesaje registrado" + (detalle?.let { ". $it" } ?: ".")
            )
        }
    }

    private sealed interface Decision {
        data object Sincronizado : Decision
        data object ReintentarTodo : Decision
        data class Error(val mensaje: String) : Decision
    }
}
