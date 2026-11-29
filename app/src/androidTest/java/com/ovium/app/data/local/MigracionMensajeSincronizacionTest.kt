package com.ovium.app.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Migración 2 -> 3: agrega pesaje.mensaje_sincronizacion sin perder pesajes. */
@RunWith(AndroidJUnit4::class)
class MigracionMensajeSincronizacionTest {

    private val nombreBase = "migracion-mensaje-prueba.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        OviumDatabase::class.java
    )

    @Test
    fun migraDeDosATresConservandoPesajes() {
        helper.createDatabase(nombreBase, 2).apply {
            insertarAnimalYPesajes(this)
            close()
        }

        val migrada = helper.runMigrationsAndValidate(nombreBase, 3, true, migracionMensajeSincronizacion)

        migrada.query(
            "SELECT id, tipo, peso_cent, estado_sincronizacion, mensaje_sincronizacion FROM pesaje ORDER BY id"
        ).use { c ->
            assertEquals(2, c.count)
            c.moveToFirst()
            assertEquals("pesaje-1", c.getString(0))
            assertEquals("evaluacion", c.getString(1))
            assertEquals(3250L, c.getLong(2))
            assertEquals("pendiente", c.getString(3))
            assertNull(c.getString(4))
            c.moveToNext()
            assertEquals("pesaje-2", c.getString(0))
            assertEquals("sincronizado", c.getString(3))
            assertNull(c.getString(4))
        }
        migrada.close()
    }

    @Test
    fun abreConRoomMigrandoDeUnoATresConTodasLasMigraciones() = runBlocking {
        helper.createDatabase(nombreBase, 1).apply {
            insertarAnimalYPesajes(this)
            close()
        }

        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val base = Room.databaseBuilder(contexto, OviumDatabase::class.java, nombreBase)
            .addMigrations(*migraciones)
            .build()
        helper.closeWhenFinished(base)

        val dao = base.localDao()
        val pesajes = dao.observarPesajes("oveja-1").first()
        assertEquals(setOf("pesaje-1", "pesaje-2"), pesajes.map { it.id }.toSet())
        assertEquals(listOf("pesaje-1"), dao.pesajesPendientes().map { it.id })

        dao.actualizarSincronizacionPesaje("pesaje-1", "error", "Fecha fuera del historial")
        val conError = dao.observarPesajes("oveja-1").first().single { it.id == "pesaje-1" }
        assertEquals("error", conError.estadoSincronizacion)
        assertEquals("Fecha fuera del historial", conError.mensajeSincronizacion)
        assertEquals(emptyList<PesajeEntity>(), dao.pesajesPendientes())
    }

    private fun insertarAnimalYPesajes(db: SupportSQLiteDatabase) {
        db.insert("animal", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", "oveja-1")
            put("rancho_id", "rancho-1")
            put("sexo", "hembra")
            put("estado", "activo")
            put("estado_sincronizacion", "sincronizado")
        })
        listOf(
            Triple("pesaje-1", "2026-10-01", "pendiente"),
            Triple("pesaje-2", "2026-11-01", "sincronizado")
        ).forEach { (id, fecha, estado) ->
            db.insert("pesaje", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", id)
                put("animal_id", "oveja-1")
                put("fecha", fecha)
                put("tipo", "evaluacion")
                put("peso_cent", 3250L)
                put("registrado_por", "usuario-1")
                put("estado_sincronizacion", estado)
            })
        }
    }
}
