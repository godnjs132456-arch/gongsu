package io.github.mimi.day

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        if (!Api.configured(c)) { DayWidget.render(c); return@withContext Result.success() }
        try {
            val body = inputData.getString("body")
            if (body != null) Api.post(c, JSONObject(body)) else Api.dash(c)
            DayWidget.render(c)
            Result.success()
        } catch (e: Exception) {
            Api.prefs(c).edit().putString("err", e.javaClass.simpleName).apply()
            DayWidget.render(c)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}

object Sync {
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** 바로 한 번 (체크 저장 or 새로고침). 순서대로 처리 */
    fun now(c: Context, body: JSONObject? = null) {
        val data = Data.Builder()
        if (body != null) data.putString("body", body.toString())
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(data.build())
            .setConstraints(net)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(c).enqueueUniqueWork("day-sync", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    /** 15분마다 자동 새로고침 */
    fun periodic(c: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(net).build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("day-periodic", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
