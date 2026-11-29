package com.ovium.app.ui.inventario

import java.time.DateTimeException
import java.time.LocalDate

/** Resultado de leer la fecha que escribe el usuario en un formulario de captura. */
internal sealed interface FechaCaptura {
    data class Valida(val fecha: LocalDate) : FechaCaptura
    data object FormatoInvalido : FechaCaptura
    data object Futura : FechaCaptura
}

internal const val MENSAJE_FORMATO_FECHA = "Usa el formato AAAA-MM-DD, por ejemplo 2026-11-02."
internal const val MENSAJE_FECHA_FUTURA = "La fecha no puede ser futura."

private val patronFecha = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$""")

/**
 * Acepta año-mes-día con o sin ceros a la izquierda (2026-11-2, 2026-1-05) y con
 * guion o diagonal. Rechaza fechas que no existen (2026-02-30) y fechas futuras.
 */
internal fun leerFechaCaptura(texto: String, hoy: LocalDate): FechaCaptura {
    val partes = patronFecha.matchEntire(texto.trim())?.destructured ?: return FechaCaptura.FormatoInvalido
    val (anio, mes, dia) = partes
    val fecha = try {
        LocalDate.of(anio.toInt(), mes.toInt(), dia.toInt())
    } catch (_: DateTimeException) {
        return FechaCaptura.FormatoInvalido
    }
    return if (fecha.isAfter(hoy)) FechaCaptura.Futura else FechaCaptura.Valida(fecha)
}

internal fun FechaCaptura.mensajeDeError(): String? = when (this) {
    is FechaCaptura.Valida -> null
    FechaCaptura.FormatoInvalido -> MENSAJE_FORMATO_FECHA
    FechaCaptura.Futura -> MENSAJE_FECHA_FUTURA
}
