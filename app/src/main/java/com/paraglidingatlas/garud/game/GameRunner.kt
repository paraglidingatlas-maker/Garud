package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Site
import java.io.File

/** What a run found (filled in by the facts and engine steps). */
class GameReport

object GameRunner {
    fun evaluate(
        context: Context, root: File, entries: List<LogbookEntry>, sites: List<Site>, prefs: Prefs, stage: PilotStage,
        state: GameState, nowMs: Long
    ): GameReport? = null
}

object RulesStore {
    fun refresh(context: Context): Boolean = false
}
