package movex.geo.example

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 24-hour battery measurement harness for the SDK.
 *
 * Schedules a periodic worker (15 min — the WorkManager minimum) that
 * appends the current battery percent to /sdcard/Android/data/<pkg>/files/
 * movex_battery.csv. Pull with:
 *
 *   adb shell run-as movex.geo.example cat \
 *     /data/user/0/movex.geo.example/files/movex_battery.csv > out.csv
 *
 * Or use the Files app on the device. Plot or take a quick percent-per-hour
 * average. Fast-track target: ≤ 8% / day on RESPONSIVE preset.
 *
 * Usage from app start (after permissions are granted, otherwise the worker
 * still runs but tracking won't be):
 *
 *   BatteryHarness.start(this)   // begins logging
 *   BatteryHarness.stop(this)    // call when done with the test run
 */
object BatteryHarness {
    private const val WORK_NAME = "movex_battery_log"

    fun start(context: Context) {
        val req = PeriodicWorkRequestBuilder<BatteryWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            req,
        )
        // Capture the start point synchronously so the resulting CSV always
        // has a clean t0 row even if the first scheduled tick is up to 15min
        // away.
        BatteryWorker.appendSample(context, label = "start")
    }

    fun stop(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        BatteryWorker.appendSample(context, label = "stop")
    }

    fun outputFile(context: Context): File =
        File(context.filesDir, "movex_battery.csv")
}

/** Internal worker — visible to the package for the manual sample call. */
class BatteryWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        appendSample(applicationContext, label = "tick")
        return Result.success()
    }

    companion object {
        private val FMT = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

        internal fun appendSample(context: Context, label: String) {
            val pct = batteryPercent(context)
            val charging = isCharging(context)
            val line = "${FMT.format(java.util.Date())},${Instant.now().toEpochMilli()},$pct,${if (charging) 1 else 0},$label\n"
            val file = BatteryHarness.outputFile(context)
            try {
                if (!file.exists()) {
                    file.writeText("iso,epoch_ms,percent,charging,label\n")
                }
                file.appendText(line)
            } catch (_: Throwable) {
                // Don't crash the worker on disk write failure; we'll catch up next tick.
            }
        }

        private fun batteryPercent(context: Context): Int {
            val mgr = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            return mgr.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }

        private fun isCharging(context: Context): Boolean {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            return status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }
    }
}
