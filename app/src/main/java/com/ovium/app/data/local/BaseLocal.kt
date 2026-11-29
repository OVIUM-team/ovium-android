package com.ovium.app.data.local

import android.content.Context
import androidx.room.Room

/** Instancia única de Room para pantallas y trabajos en segundo plano. */
object BaseLocal {
    @Volatile
    private var instancia: OviumDatabase? = null

    @Synchronized
    fun obtener(contexto: Context): OviumDatabase =
        instancia ?: Room.databaseBuilder(
            contexto.applicationContext,
            OviumDatabase::class.java,
            "ovium.db"
        ).addMigrations(*migraciones).build().also { instancia = it }
}
