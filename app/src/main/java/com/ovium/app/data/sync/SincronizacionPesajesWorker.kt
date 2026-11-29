package com.ovium.app.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ovium.app.data.local.BaseLocal
import com.ovium.app.data.remote.ApiClient
import java.util.concurrent.TimeUnit

/** Envía a la API los pesajes que quedaron pendientes en Room. */
class SincronizacionPesajesWorker(
    contexto: Context,
    parametros: WorkerParameters
) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        // WorkManager puede arrancar el proceso sin pasar por MainActivity.
        ApiClient.inicializar(applicationContext)
        val dao = BaseLocal.obtener(applicationContext).localDao()
        val resumen = SincronizadorPesajes(
            PesajesLocalesRoom(dao),
            PesajesRemotosApi(ApiClient.service)
        ).sincronizar()
        return resultadoPara(resumen)
    }

    companion object {
        const val NOMBRE = "sincronizar-pesajes"

        fun resultadoPara(resumen: ResumenSincronizacion): Result =
            if (resumen.pendientes > 0) Result.retry() else Result.success()

        /**
         * Programa un envío cuando haya red. Es trabajo único: nunca hay dos envíos a la vez.
         * REPLACE adelanta el envío aunque haya uno esperando reintento; si se corta uno en
         * curso, el id repetido llega como 409 y se confirma con el GET, sin duplicar.
         */
        fun programar(contexto: Context) {
            val solicitud = OneTimeWorkRequestBuilder<SincronizacionPesajesWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(contexto.applicationContext)
                .enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.REPLACE, solicitud)
        }
    }
}
