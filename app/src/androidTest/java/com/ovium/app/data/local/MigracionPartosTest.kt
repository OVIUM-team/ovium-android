package com.ovium.app.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba la migración 1 -> 2 (migracionPartos) con datos reales en pesaje y parto.
 *
 * El esquema exportado 1.json ya trae pesaje.tipo, pero hubo instalaciones con la
 * columna anterior tipo_pesaje_id; por eso hay un caso que rehace la tabla así.
 */
@RunWith(AndroidJUnit4::class)
class MigracionPartosTest {

    private val nombreBase = "migracion-prueba.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        OviumDatabase::class.java
    )

    @Test
    fun migraPesajesConColumnaAnteriorTipoPesajeIdSinPerderDatos() {
        helper.createDatabase(nombreBase, 1).apply {
            convertirPesajeAColumnaAnterior(this)
            insertarAnimalYParto(this)
            insertarPesaje(this, "pesaje-1", "2026-10-01", "tipo_pesaje_id", "demo-evaluacion", 3250, "pendiente")
            insertarPesaje(this, "pesaje-2", "2026-11-01", "tipo_pesaje_id", "destete", 4100, "sincronizado")
            close()
        }

        val migrada = helper.runMigrationsAndValidate(nombreBase, 2, true, migracionPartos)

        verificarPesajes(
            migrada,
            listOf(
                PesajeEsperado("pesaje-1", "2026-10-01", "evaluacion", 3250, "pendiente"),
                PesajeEsperado("pesaje-2", "2026-11-01", "destete", 4100, "sincronizado")
            )
        )
        verificarParto(migrada)
        migrada.close()
    }

    @Test
    fun migraEsquemaExportadoConColumnaTipoSinPerderDatos() {
        helper.createDatabase(nombreBase, 1).apply {
            insertarAnimalYParto(this)
            insertarPesaje(this, "pesaje-1", "2026-10-01", "tipo", "evaluacion", 3250, "pendiente")
            close()
        }

        val migrada = helper.runMigrationsAndValidate(nombreBase, 2, true, migracionPartos)

        verificarPesajes(
            migrada,
            listOf(PesajeEsperado("pesaje-1", "2026-10-01", "evaluacion", 3250, "pendiente"))
        )
        verificarParto(migrada)
        migrada.close()
    }

    private data class PesajeEsperado(
        val id: String,
        val fecha: String,
        val tipo: String,
        val pesoCent: Long,
        val estado: String
    )

    private fun convertirPesajeAColumnaAnterior(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE pesaje")
        db.execSQL(
            """
            CREATE TABLE pesaje (
                id TEXT NOT NULL PRIMARY KEY,
                animal_id TEXT NOT NULL,
                fecha TEXT NOT NULL,
                tipo_pesaje_id TEXT NOT NULL,
                peso_cent INTEGER NOT NULL,
                registrado_por TEXT NOT NULL,
                estado_sincronizacion TEXT NOT NULL DEFAULT 'pendiente',
                FOREIGN KEY(animal_id) REFERENCES animal(id) ON UPDATE NO ACTION ON DELETE NO ACTION
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX index_pesaje_animal_id_fecha ON pesaje(animal_id, fecha)")
    }

    private fun insertarAnimalYParto(db: SupportSQLiteDatabase) {
        db.insert("animal", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", "oveja-1")
            put("rancho_id", "rancho-1")
            put("sexo", "hembra")
            put("estado", "activo")
            put("estado_sincronizacion", "sincronizado")
        })
        db.insert("parto", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", "parto-1")
            put("madre_id", "oveja-1")
            put("fecha", "2026-09-15")
            put("tipo_parto_id", "doble")
            put("metodo_concepcion_id", "MN")
            put("registrado_por", "usuario-1")
            put("fecha_captura", "2026-09-15T08:00:00")
            put("cierre_edicion", "2026-10-15T08:00:00")
            put("bloqueado", 0)
            put("observaciones", "Parto sin complicaciones")
            put("estado_sincronizacion", "pendiente")
        })
    }

    private fun insertarPesaje(
        db: SupportSQLiteDatabase,
        id: String,
        fecha: String,
        columnaTipo: String,
        tipo: String,
        pesoCent: Long,
        estado: String
    ) {
        db.insert("pesaje", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", id)
            put("animal_id", "oveja-1")
            put("fecha", fecha)
            put(columnaTipo, tipo)
            put("peso_cent", pesoCent)
            put("registrado_por", "usuario-1")
            put("estado_sincronizacion", estado)
        })
    }

    private fun verificarPesajes(db: SupportSQLiteDatabase, esperados: List<PesajeEsperado>) {
        val reales = db.query(
            "SELECT id, animal_id, fecha, tipo, peso_cent, registrado_por, estado_sincronizacion FROM pesaje ORDER BY id"
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    assertEquals("oveja-1", c.getString(1))
                    assertEquals("usuario-1", c.getString(5))
                    add(PesajeEsperado(c.getString(0), c.getString(2), c.getString(3), c.getLong(4), c.getString(6)))
                }
            }
        }
        assertEquals(esperados, reales)

        val columnas = db.query("PRAGMA table_info(pesaje)").use { c ->
            val nombre = c.getColumnIndexOrThrow("name")
            buildList { while (c.moveToNext()) add(c.getString(nombre)) }
        }
        assertTrue("No debe quedar tipo_pesaje_id: $columnas", "tipo_pesaje_id" !in columnas)

        db.query("PRAGMA foreign_key_check").use { c ->
            assertEquals("No debe haber llaves foráneas rotas", 0, c.count)
        }
    }

    private fun verificarParto(db: SupportSQLiteDatabase) {
        db.query(
            "SELECT id, madre_id, fecha, tipo_parto_id, cierre_edicion, observaciones, estado_sincronizacion, crias_json, foto_jpeg FROM parto"
        ).use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("parto-1", c.getString(0))
            assertEquals("oveja-1", c.getString(1))
            assertEquals("2026-09-15", c.getString(2))
            assertEquals("doble", c.getString(3))
            assertEquals("2026-10-15T08:00:00", c.getString(4))
            assertEquals("Parto sin complicaciones", c.getString(5))
            assertEquals("pendiente", c.getString(6))
            assertNull(c.getString(7))
            assertTrue(c.isNull(8))
        }
        db.query("SELECT COUNT(*) FROM animal").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
        }
    }
}
