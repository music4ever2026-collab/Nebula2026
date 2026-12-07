package de.firetvstick2k2.nebulastream

import android.content.Context

/** Backward-compatible facade. All widget and crash events now use the central logger. */
internal object NebulaWidgetLog {
    fun writeAsync(context: Context, area: String, message: String) {
        NebulaDiagnosticLogger.writeAsync(context, area, message)
    }

    fun write(context: Context, area: String, message: String) {
        NebulaDiagnosticLogger.write(context, area, message)
    }

    fun installCrashHandler(context: Context) {
        NebulaDiagnosticLogger.installCrashHandler(context)
    }
}
