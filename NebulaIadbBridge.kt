package de.firetvstick2k2.nebulastream

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.iadb.Iadb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object NebulaIadbBridge {
    private const val REQUEST_CODE = 7314
    private val mutableStatus = MutableStateFlow("iAdb nicht verbunden")
    val status: StateFlow<String> = mutableStatus.asStateFlow()

    @Volatile private var userService: IUserService? = null
    @Volatile private var initialized = false
    private var appContext: Context? = null
    private var userServiceArgs: Iadb.UserServiceArgs? = null

    private val binderReceived = Iadb.OnBinderReceivedListener { requestAccessAndBind() }
    private val binderDead = Iadb.OnBinderDeadListener {
        userService = null
        mutableStatus.value = "iAdb-Verbindung getrennt"
    }
    private val permissionResult = Iadb.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE && grantResult == PackageManager.PERMISSION_GRANTED) {
            bindUserService()
        } else if (requestCode == REQUEST_CODE) {
            mutableStatus.value = "iAdb-Berechtigung nicht erteilt"
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            userService = binder?.takeIf { it.pingBinder() }?.let { IUserService.Stub.asInterface(it) }
            mutableStatus.value = if (userService != null) "iAdb verbunden · Sonderordner verfügbar" else "iAdb-Dienst nicht erreichbar"
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            mutableStatus.value = "iAdb-Verbindung getrennt"
        }
    }

    @Synchronized
    fun connect(context: Context) {
        appContext = context.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            mutableStatus.value = "iAdb benötigt Android 11 oder neuer"
            return
        }
        if (!initialized) {
            initialized = true
            Iadb.addBinderReceivedListenerSticky(binderReceived)
            Iadb.addBinderDeadListener(binderDead)
            Iadb.addRequestPermissionResultListener(permissionResult)
        }
        if (Iadb.pingBinder()) requestAccessAndBind()
        else {
            mutableStatus.value = "iAdb starten und Wireless Debugging freigeben"
            openIadbApp()
        }
    }

    private fun requestAccessAndBind() {
        try {
            if (Iadb.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bindUserService()
            } else {
                mutableStatus.value = "Warte auf iAdb-Freigabe …"
                Iadb.requestPermission(REQUEST_CODE)
            }
        } catch (error: Throwable) {
            mutableStatus.value = "iAdb: ${error.message ?: "Verbindung fehlgeschlagen"}"
        }
    }

    @Synchronized
    private fun bindUserService() {
        if (userService != null) return
        val context = appContext ?: return
        try {
            val args = userServiceArgs ?: Iadb.UserServiceArgs(
                ComponentName(context.packageName, NebulaIadbUserService::class.java.name)
            ).daemon(false).processNameSuffix("explorer").debuggable(BuildConfig.DEBUG).version(BuildConfig.VERSION_CODE)
                .also { userServiceArgs = it }
            mutableStatus.value = "Verbinde iAdb-Dateidienst …"
            Iadb.bindUserService(args, serviceConnection)
        } catch (error: Throwable) {
            mutableStatus.value = "iAdb-Dienstfehler: ${error.message ?: "unbekannt"}"
        }
    }

    private fun openIadbApp() {
        val context = appContext ?: return
        val packageName = "com.iadb.helper"
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            mutableStatus.value = "iAdb wird geöffnet …"
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(launchIntent) }
                .onFailure { mutableStatus.value = "iAdb konnte nicht geöffnet werden: ${it.message}" }
        } else {
            mutableStatus.value = "iAdb fehlt – Installationsseite wird geöffnet"
            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(market) }
                .recoverCatching { context.startActivity(web) }
                .onFailure { mutableStatus.value = "iAdb bitte aus dem Play Store installieren" }
        }
    }

    fun isConnected(): Boolean = userService != null

    fun listFilesJson(path: String): String =
        requireService().listFilesJson(path)

    fun listAccessibleRootsJson(): String =
        requireService().listAccessibleRootsJson()

    fun createDirectory(path: String): Boolean =
        requireService().createDirectory(path)

    fun rename(path: String, newName: String): Boolean =
        requireService().rename(path, newName)

    fun delete(path: String): Boolean =
        requireService().delete(path)

    fun copy(source: String, target: String): Boolean =
        requireService().copy(source, target)

    fun move(source: String, target: String): Boolean =
        requireService().move(source, target)

    fun openFile(path: String, mode: Int): ParcelFileDescriptor? =
        requireService().openFile(path, mode)

    private fun requireService(): IUserService =
        userService ?: error("iAdb ist nicht verbunden oder die Freigabe fehlt")
}