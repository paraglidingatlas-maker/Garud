package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.Backup
import java.io.File

/**
 * G0: the game's files in the export zip ([Backup.GAME_EXTRAS]) and how they come back: merged with what is on the
 * phone (the union, earliest dates kept), never replacing it.
 */
object GameBackup {
    /** The game's files for [Backup.export], by zip entry name. */
    fun export(context: Context): Map<String, String> = buildMap {
        val dir = GameFiles.dir(context)
        for (name in Backup.GAME_EXTRAS) {
            GameFiles.readOrNull(File(context.filesDir, name))?.takeIf { it.isNotBlank() }?.let { put(name, it) }
        }
        dir.mkdirs()
    }

    /** Merges the zip's game files into the phone's. Returns true when anything was read. */
    fun restore(context: Context, extras: Map<String, String>): Boolean {
        var any = false
        extras[Backup.GAME_STATE]?.let { text ->
            val zip = GameStateJson.decode(text)
            GameStore.update(context) { GameStateJson.merge(it, zip) }
            any = true
        }
        extras[Backup.GAME_ACTIVITY]?.let { text ->
            ActivityStore.mergeIn(context, ActivityLog.decode(text))
            any = true
        }
        extras[Backup.GAME_LIMITS]?.let { text ->
            LimitsHistoryStore.mergeIn(context, LimitsHistory.decode(text))
            any = true
        }
        // G1, builder B: discovery, the union of introduced, opened and dismissed, earliest dates kept.
        extras[Backup.GAME_DISCOVERY]?.let { text ->
            DiscoveryStore.mergeIn(context, Discovery.decode(text))
            any = true
        }
        // G1, builder D: the ground log, Good Calls and the season file (union by id, earliest dates; tombstoned ids stay out).
        extras[Backup.GAME_GROUND]?.let { text -> GroundStore.mergeIn(context, GroundLog.decode(text)); any = true }
        extras[Backup.GAME_CALLS]?.let { text -> CallStore.mergeIn(context, Calls.decode(text)); any = true }
        extras[Backup.GAME_SEASON]?.let { text -> SeasonStore.mergeIn(context, SeasonJson.decode(text)); any = true }
        if (any) GameSync.poke(context) // G1, builder D
        return any
    }
}
