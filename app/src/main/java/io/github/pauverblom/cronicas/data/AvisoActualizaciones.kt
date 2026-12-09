package io.github.pauverblom.cronicas.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.MainActivity
import io.github.pauverblom.cronicas.R
import java.util.concurrent.TimeUnit

/**
 * Cada pocas horas, aunque la app esté cerrada, mira en GitHub si hay una versión nueva y, si la hay, lo avisa con
 * una notificación (una vez por versión). Al tocarla se abre la app, que muestra el aviso para actualizar.
 */
class AvisoActualizaciones(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CronicasApp ?: return Result.success()
        val v = app.actualizador.nuevaSinAvisar() ?: return Result.success()
        notificar(app, v)
        return Result.success()
    }

    companion object {
        private const val TRABAJO = "aviso-actualizaciones"
        private const val CANAL = "actualizaciones"
        private const val NOTIFICACION = 1

        /** Programa la comprobación periódica (si ya lo estaba, la deja como estaba). */
        fun programar(contexto: Context) {
            val peticion = PeriodicWorkRequestBuilder<AvisoActualizaciones>(8, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(1, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(TRABAJO, ExistingPeriodicWorkPolicy.KEEP, peticion)
        }

        @SuppressLint("MissingPermission") // comprobado justo debajo
        private fun notificar(contexto: Context, v: VersionPublicada) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val gestor = NotificationManagerCompat.from(contexto)
            val canal = NotificationChannel(CANAL, "Actualizaciones", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Avisa cuando hay una versión nueva de la app"
            }
            contexto.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
            val abrir = PendingIntent.getActivity(
                contexto, 0,
                Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val texto = "Toca para abrir la app y actualizar."
            val notificacion = NotificationCompat.Builder(contexto, CANAL)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setColor(0xFFDDAC4C.toInt())
                .setContentTitle("Versión ${v.nombre} disponible")
                .setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(if (v.notas.isBlank()) texto else "${v.notas}\n\n$texto"))
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
            runCatching { gestor.notify(NOTIFICACION, notificacion) }
        }
    }
}
