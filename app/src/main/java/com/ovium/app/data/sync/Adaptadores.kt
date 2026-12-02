package com.ovium.app.data.sync

import com.google.gson.JsonParser
import com.ovium.app.data.local.OviumLocalDao
import com.ovium.app.data.local.PesajeEntity
import com.ovium.app.data.remote.ApiService
import com.ovium.app.data.remote.RegistroPesaje
import java.io.IOException
import java.math.BigDecimal

class PesajesLocalesRoom(private val dao: OviumLocalDao) : PesajesLocales {
    override suspend fun pendientes() = dao.pesajesPendientes()
    override suspend fun ranchoDeAnimal(animalId: String) = dao.animalPorId(animalId)?.ranchoId
    override suspend fun marcar(id: String, estado: String, mensaje: String?) =
        dao.actualizarSincronizacionPesaje(id, estado, mensaje)
}

/** Envía con Retrofit; ApiClient ya agrega el token Bearer. */
class PesajesRemotosApi(private val api: ApiService) : PesajesRemotos {

    override suspend fun enviar(ranchoId: String, pesaje: PesajeEntity): RespuestaEnvio = try {
        val respuesta = api.registrarPesaje(
            ranchoId,
            pesaje.animalId,
            RegistroPesaje(
                id = pesaje.id,
                fecha = pesaje.fecha,
                tipo = pesaje.tipo,
                peso = BigDecimal.valueOf(pesaje.pesoCent, 2)
            )
        )
        if (respuesta.isSuccessful) {
            RespuestaEnvio.Exito
        } else {
            RespuestaEnvio.Http(respuesta.code(), detalleDeError(respuesta.errorBody()?.string()))
        }
    } catch (_: IOException) {
        RespuestaEnvio.SinRed
    }

    override suspend fun idsRegistrados(ranchoId: String, animalId: String): Set<String>? = try {
        val respuesta = api.listarPesajes(ranchoId, animalId)
        if (respuesta.isSuccessful) {
            respuesta.body()?.pesajes.orEmpty().mapTo(mutableSetOf()) { it.id }
        } else {
            null
        }
    } catch (_: IOException) {
        null
    }
}

/**
 * Saca el texto de "detail" de un error de FastAPI. Puede ser texto o una lista de
 * errores de validación ({"loc": [...], "msg": "..."}).
 */
internal fun detalleDeError(cuerpo: String?): String? {
    if (cuerpo.isNullOrBlank()) return null
    return runCatching {
        val detalle = JsonParser.parseString(cuerpo).asJsonObject.get("detail") ?: return null
        when {
            detalle.isJsonPrimitive -> detalle.asString
            detalle.isJsonArray -> detalle.asJsonArray.mapNotNull { error ->
                val objeto = error.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val mensaje = objeto.get("msg")?.asString ?: return@mapNotNull null
                val campo = objeto.getAsJsonArray("loc")?.lastOrNull()?.asString
                if (campo != null) "$campo: $mensaje" else mensaje
            }.joinToString("; ").ifBlank { null }
            else -> null
        }
    }.getOrNull()
}
