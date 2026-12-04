package com.example.data

import android.content.Context
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

object SafDiagnostics {
  const val TAG = "LISH_SAF_DEBUG"
  private const val PREFS_NAME = "lish_saf_debug_prefs"
  private const val KEY_LAST_CRASH = "last_uncaught_crash"

  @Volatile
  var lastSucceededStage: String = "NONE"
    private set

  private val handlerInstalled = AtomicBoolean(false)

  fun markStage(stage: String, detail: String = "") {
    lastSucceededStage = stage
    val msg = if (detail.isBlank()) "STAGE=$stage" else "STAGE=$stage | $detail"
    runCatching { Log.d(TAG, msg) }
  }

  fun logWarn(stage: String, detail: String) {
    runCatching {
      Log.w(TAG, "STAGE=$stage | lastOk=$lastSucceededStage | $detail")
    }
  }

  fun logError(stage: String, detail: String, error: Throwable) {
    runCatching {
      Log.e(
        TAG,
        "STAGE=$stage | lastOk=$lastSucceededStage | $detail | ex=${error.javaClass.name}: ${error.message}",
        error,
      )
    }
  }

  fun formatDiagnosticError(stage: String, userHint: String, error: Throwable? = null): String {
    return if (error != null) {
      "$userHint\n[Diagnostik $stage | ${error.javaClass.simpleName}: ${error.message ?: "tanpa pesan"}]"
    } else {
      "$userHint\n[Diagnostik $stage | lastOk=$lastSucceededStage]"
    }
  }

  fun installUncaughtHandler(context: Context) {
    if (!handlerInstalled.compareAndSet(false, true)) return
    val appCtx = context.applicationContext
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      runCatching {
        val stack = Log.getStackTraceString(throwable)
        Log.e(
          TAG,
          "UNCAUGHT_CRASH thread=${thread.name} lastOk=$lastSucceededStage | ${throwable.javaClass.name}: ${throwable.message}\n$stack",
        )
        val summary = buildString {
          append("Crash sesi sebelumnya terdeteksi (Tahap terakhir berhasil: ")
          append(lastSucceededStage)
          append(")\n")
          append(throwable.javaClass.simpleName)
          append(": ")
          append(throwable.message ?: "tanpa pesan")
          append("\n")
          append(stack.lines().take(6).joinToString("\n"))
        }
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
          .edit()
          .putString(KEY_LAST_CRASH, summary)
          .commit()
      }
      previous?.uncaughtException(thread, throwable)
    }
  }

  fun consumeLastUncaughtCrash(context: Context): String? {
    return runCatching {
      val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val recorded = prefs.getString(KEY_LAST_CRASH, null)
      if (!recorded.isNullOrBlank()) {
        prefs.edit().remove(KEY_LAST_CRASH).apply()
      }
      recorded
    }.getOrNull()
  }
}
