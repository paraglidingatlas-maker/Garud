package com.paraglidingatlas.garud.data

import android.content.Context
import java.security.SecureRandom
import java.util.Random

/** Wave 3, S2: this phone's live track. [id] is the share link's last part; [token] lets only this phone write. */
data class LiveTrackId(val id: String, val token: String) {
    val link: String get() = Live.VIEWER_URL + id
}

/**
 * Wave 3, S2: makes and keeps this phone's track id (12 characters, a-z and 0-9) and write token (32 characters),
 * once, with [SecureRandom], in the "garud.live" preferences file. The server stores only the token's SHA-256.
 *
 * For S3 and T1 too: [get] gives the id and token; [ensureRegistered] makes sure the server knows the track (and the
 * name), and is cheap when nothing changed. "Stop sharing" is [newLink].
 */
object LiveIdentity {
    const val ID_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
    const val TOKEN_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    const val ID_LENGTH = 12
    const val TOKEN_LENGTH = 32

    private const val FILE = "garud.live"
    private const val K_ID = "id"
    private const val K_TOKEN = "token"
    private const val K_REG_NAME = "regName"
    private const val K_REG_OK = "regOk"
    private const val K_OLD = "pendingDelete"
    private const val K_LOST = "lostOnServer"

    /**
     * Called (on the caller's thread, usually IO) after this phone's live identity changed or the server lost the
     * track: after [newLink], after a clash made a new id, and after the track was registered again because the
     * server said `no_track` (it was removed, and with it its tour group membership). T1 sets this to join its
     * group again. Must not throw or block for long; exceptions are swallowed.
     */
    @Volatile
    var onNewIdentity: (Context) -> Unit = { Tour.onIdentityChanged(it) } // Wave 3: a pilot in a tour group re-joins with the new track

    private fun notifyNewIdentity(context: Context) {
        try { onNewIdentity(context.applicationContext) } catch (_: Exception) {}
    }

    private val random = SecureRandom()

    fun newId(rnd: Random = random): String = pick(ID_CHARS, ID_LENGTH, rnd)

    fun newToken(rnd: Random = random): String = pick(TOKEN_CHARS, TOKEN_LENGTH, rnd)

    fun isValidId(s: String?): Boolean = s != null && s.length == ID_LENGTH && s.all { it in ID_CHARS }

    fun isValidToken(s: String?): Boolean = s != null && s.length == TOKEN_LENGTH && s.all { it in TOKEN_CHARS }

    private fun pick(chars: String, n: Int, rnd: Random) = buildString(n) { repeat(n) { append(chars[rnd.nextInt(chars.length)]) } }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Whether this install already made its live identity. False on a fresh or restored install (the file is not backed up). */
    fun has(context: Context): Boolean = prefs(context).let { isValidId(it.getString(K_ID, null)) && isValidToken(it.getString(K_TOKEN, null)) }

    /** This phone's track id and token; made the first time. Reads a small preferences file: call off the main thread when you can. */
    @android.annotation.SuppressLint("ApplySharedPref") // the identity must be on disk before it is used
    @Synchronized
    fun get(context: Context): LiveTrackId {
        val p = prefs(context)
        val id = p.getString(K_ID, null)
        val token = p.getString(K_TOKEN, null)
        if (isValidId(id) && isValidToken(token)) return LiveTrackId(id!!, token!!)
        val made = LiveTrackId(newId(), newToken())
        p.edit().putString(K_ID, made.id).putString(K_TOKEN, made.token).putBoolean(K_REG_OK, false).remove(K_REG_NAME).commit()
        return made
    }

    /** Forget that the server knows the track (it said `no_track`, e.g. removed after 14 idle days); the next [ensureRegistered] registers again. */
    fun markUnregistered(context: Context) {
        prefs(context).edit().putBoolean(K_REG_OK, false).putBoolean(K_LOST, true).apply()
    }

    /**
     * Makes sure the server has this track under [name] (registers or renames it). Does nothing and returns Ok when it
     * already did with the same name. Also removes an old track left from a "new link" made without signal.
     * Never throws; offline returns `Failed(offline = true)`.
     */
    suspend fun ensureRegistered(context: Context, api: LiveApi, name: String): LiveResult<Unit> {
        flushPendingDelete(context, api)
        val me = get(context)
        val p = prefs(context)
        val clean = name.trim().take(40)
        if (p.getBoolean(K_REG_OK, false) && p.getString(K_REG_NAME, null) == clean) return LiveResult.Ok(Unit)
        var r = api.registerTrack(me.id, me.token, clean)
        var renewed = false
        if (r is LiveResult.Failed && r.code == LiveResult.BAD_TOKEN && !p.getBoolean(K_REG_OK, false)) {
            // A brand-new id that someone else already holds (very unlikely): make another one and try once more.
            reset(context)
            val again = get(context)
            renewed = true
            r = api.registerTrack(again.id, again.token, clean)
        }
        val lost = p.getBoolean(K_LOST, false)
        if (r.ok) p.edit().putBoolean(K_REG_OK, true).putString(K_REG_NAME, clean).remove(K_LOST).apply()
        // A new id, or the server had lost the track (and its group): let T1 join again.
        if (renewed || (r.ok && lost)) notifyNewIdentity(context)
        return r
    }

    /**
     * "Stop sharing and make a new link": deletes the track on the server (old links stop working) and makes a new
     * id and token. Without signal the old track is remembered and removed by the next [ensureRegistered]. Returns
     * the new identity. Never throws.
     */
    suspend fun newLink(context: Context, api: LiveApi?): LiveTrackId {
        val old = get(context)
        val p = prefs(context)
        val known = p.getBoolean(K_REG_OK, false)
        reset(context)
        // Points still waiting belong to the old link: they must not appear on the new one.
        try { LiveQueue.shared(context).clear() } catch (_: Exception) {}
        if (known || api != null) {
            p.edit().putString(K_OLD, old.id + ":" + old.token).apply()
            if (api != null) flushPendingDelete(context, api)
        }
        val made = get(context)
        notifyNewIdentity(context)
        return made
    }

    private suspend fun flushPendingDelete(context: Context, api: LiveApi) {
        val p = prefs(context)
        val pending = p.getString(K_OLD, null) ?: return
        val id = pending.substringBefore(':')
        val token = pending.substringAfter(':')
        val r = api.deleteTrack(id, token)
        // Gone, or never known there: either way nothing is left to remove.
        if (r.ok || (r is LiveResult.Failed && !r.offline)) p.edit().remove(K_OLD).apply()
    }

    @android.annotation.SuppressLint("ApplySharedPref")
    @Synchronized
    private fun reset(context: Context) {
        prefs(context).edit().remove(K_ID).remove(K_TOKEN).putBoolean(K_REG_OK, false).remove(K_REG_NAME).remove(K_LOST).commit()
    }
}
