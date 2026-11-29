package com.ovium.app.ui.inventario

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class FechaCapturaTest {

    private val hoy = LocalDate.of(2026, 11, 28)

    private fun valida(anio: Int, mes: Int, dia: Int) = FechaCaptura.Valida(LocalDate.of(anio, mes, dia))

    @Test
    fun aceptaElFormatoCompleto() {
        assertEquals(valida(2026, 11, 2), leerFechaCaptura("2026-11-02", hoy))
    }

    @Test
    fun aceptaMesYDiaSinCeroALaIzquierda() {
        assertEquals(valida(2026, 11, 2), leerFechaCaptura("2026-11-2", hoy))
        assertEquals(valida(2026, 1, 5), leerFechaCaptura("2026-1-5", hoy))
    }

    @Test
    fun aceptaEspaciosAlrededorYDiagonales() {
        assertEquals(valida(2026, 11, 2), leerFechaCaptura("  2026/11/2 ", hoy))
    }

    @Test
    fun aceptaLaFechaDeHoy() {
        assertEquals(FechaCaptura.Valida(hoy), leerFechaCaptura("2026-11-28", hoy))
    }

    @Test
    fun rechazaFechasFuturasConSuPropioMensaje() {
        val lectura = leerFechaCaptura("2026-11-29", hoy)
        assertEquals(FechaCaptura.Futura, lectura)
        assertEquals(MENSAJE_FECHA_FUTURA, lectura.mensajeDeError())
    }

    @Test
    fun rechazaFormatosQueNoSonAnioMesDia() {
        listOf("", "2-11-2026", "02/11/2026", "2026-11", "2026-11-02T10:00", "hoy", "2026-011-02").forEach {
            assertEquals("Entrada: '$it'", FechaCaptura.FormatoInvalido, leerFechaCaptura(it, hoy))
        }
        assertEquals(MENSAJE_FORMATO_FECHA, FechaCaptura.FormatoInvalido.mensajeDeError())
    }

    @Test
    fun rechazaFechasQueNoExisten() {
        assertEquals(FechaCaptura.FormatoInvalido, leerFechaCaptura("2026-02-30", hoy))
        assertEquals(FechaCaptura.FormatoInvalido, leerFechaCaptura("2026-13-01", hoy))
        assertEquals(FechaCaptura.FormatoInvalido, leerFechaCaptura("2026-00-10", hoy))
    }
}
