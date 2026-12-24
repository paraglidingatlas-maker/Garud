package com.paraglidingatlas.garud.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Wave 5, R1 (written by the lead, shared by every Wave 5 builder): asking for permissions, and knowing when
 * Android will no longer show its own dialog, so the screen can offer "Open phone settings" instead.
 */
object Perms {
    /** What a real flight needs: precise location, and on Android 13+ the recording notification. */
    fun flight(): Array<String> = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        // Android 12+ may ignore a request for fine location on its own; asked together it offers "precise".
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    /** The Bluetooth strap: the two runtime permissions on Android 12+, location before that. */
    fun strap(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun has(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasAll(context: Context, permissions: Array<String>): Boolean = permissions.all { has(context, it) }

    /** Opens this app's page in the phone's settings, where a refused permission can be allowed. */
    fun openAppSettings(context: Context) {
        val i = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }
    }

    /** Its own file, which Android backup leaves out: a refusal on the old phone says nothing about the new one. */
    private fun prefs(c: Context): android.content.SharedPreferences {
        val target = c.getSharedPreferences("garud.perms", Context.MODE_PRIVATE)
        if (!moved) synchronized(this) { if (!moved) { runCatching { moveOld(c, target) }; moved = true } }
        return target
    }
    private const val PREFIX = "perm.refused."
    private fun key(p: String) = PREFIX + p
    @Volatile private var moved = false

    /**
     * Before Wave 5 the refusal markers were in "garud": read them once and move them, so an old install keeps
     * "Open phone settings". A marker already in "garud.perms" wins; the new file is written before the old is cleared.
     */
    @android.annotation.SuppressLint("ApplySharedPref")
    private fun moveOld(c: Context, target: android.content.SharedPreferences) {
        val old = c.getSharedPreferences("garud", Context.MODE_PRIVATE)
        val keys = old.all.filter { (k, v) -> k.startsWith(PREFIX) && v is Boolean }
        if (keys.isEmpty()) return
        val e = target.edit()
        for ((k, v) in keys) if (!target.contains(k)) e.putBoolean(k, v as Boolean)
        if (!e.commit()) return
        old.edit().apply { keys.keys.forEach { remove(it) } }.commit()
    }

    /** True once Android has stopped showing its dialog for [permission] (refused twice, or "don't ask again"). */
    fun refusedForGood(context: Context, permission: String): Boolean =
        !has(context, permission) && prefs(context).getBoolean(key(permission), false)

    internal fun noteResult(context: Context, results: Map<String, Boolean>) {
        val activity = context.findActivity()
        val e = prefs(context).edit()
        for ((p, granted) in results) {
            // Refused and Android will not explain again: its dialog will not show next time either.
            val forGood = !granted && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, p)
            if (granted) e.remove(key(p)) else e.putBoolean(key(p), forGood)
        }
        e.apply()
    }

    private fun Context.findActivity(): Activity? {
        var c: Context? = this
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}

/** Handle from [rememberPermissionAsk]. */
class PermissionAsk internal constructor(
    private val context: Context,
    private val permissions: Array<String>,
    private val launch: (Array<String>) -> Unit
) {
    internal var version by mutableStateOf(0)

    /** Every permission is allowed now. */
    val granted: Boolean get() { version; return Perms.hasAll(context, permissions) }

    /** Some permission can now be allowed only in the phone's settings: show "Open phone settings". */
    val refusedForGood: Boolean get() { version; return permissions.any { Perms.refusedForGood(context, it) } }

    /** Shows Android's dialog, or opens the phone's settings when the dialog would no longer show. */
    fun ask() {
        if (refusedForGood) Perms.openAppSettings(context) else launch(permissions)
    }

    /** Call when the screen comes back (e.g. from the phone's settings) so [granted] is read again. */
    fun refresh() { version++ }
}

/**
 * Asks for [permissions]; [onResult] gets true when all of them were allowed.
 * `val ask = rememberPermissionAsk(Perms.flight()) { ok -> if (ok) start() }` then `ask.ask()`.
 */
@Composable
fun rememberPermissionAsk(permissions: Array<String>, onResult: (Boolean) -> Unit = {}): PermissionAsk {
    val context = LocalContext.current
    var holder: PermissionAsk? = null
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        Perms.noteResult(context, r)
        holder?.refresh()
        onResult(permissions.all { r[it] == true || Perms.has(context, it) })
    }
    val ask = remember(permissions.joinToString()) { PermissionAsk(context, permissions) { launcher.launch(it) } }
    holder = ask
    return ask
}
