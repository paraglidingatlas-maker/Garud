package com.paraglidingatlas.garud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.game.Cabinet
import com.paraglidingatlas.garud.game.CabinetGroup
import com.paraglidingatlas.garud.game.CabinetNext
import com.paraglidingatlas.garud.game.CabinetShelf
import com.paraglidingatlas.garud.game.GameSync
import com.paraglidingatlas.garud.game.Shelf
import com.paraglidingatlas.garud.l10n.local
import com.paraglidingatlas.garud.l10n.tr

// G1.1, builder A: the Progress hub. The cabinet first (when Show trophies is on), then the passport, Good Calls,
// active weeks and season goals, then the plain rows (ground log, confidence, SIV log, licence, stats, season score)
// and "Everything Garud can do". With Show trophies off only the plain rows stay.

/** Earned items shown in a group before "Show all". */
private const val FOLDED = 6

@Composable
fun ProgressScreen(onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = LocalBento.current
    val v = rememberCabinetView()
    // The "New" marks compare with the last visit; this visit is the new last visit.
    val seen = remember { TrophyPrefs.prefs(context).getLong(TrophyPrefs.SEEN, 0L) }
    LaunchedEffect(v.show) {
        if (!v.show || GameSync.inAir()) return@LaunchedEffect
        GameSync.poke(context)
        TrophyPrefs.prefs(context).edit().putLong(TrophyPrefs.SEEN, System.currentTimeMillis()).apply()
    }
    val r = v.report
    val shelves = remember(r, v.names, seen) {
        r?.let { Cabinet.shelves(it.state, it.rules, it.progress, it.ground, v.names, seen) }.orEmpty()
    }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Home"), tr("Progress"), onBack)
        Spacer(Modifier.height(2.dp))
        if (v.show && !GameSync.inAir()) {
            if (v.demo) Body(tr("Sample flights never count for trophies."), c.mu, 13.sp)
            when {
                r == null -> Body(tr("Looking through your flights…"), c.mu, 14.sp)
                r.rules == null -> Body(tr("The trophy list could not be read. It comes back with the next update."), c.mu, 14.sp)
                shelves.isEmpty() -> Body(tr("Nothing in your cabinet yet."), c.mu, 14.sp)
                else -> shelves.forEach { ShelfBlock(it, onScreen) }
            }
            PassportHubRow(onScreen) // builder C
            GoodCallsHubRow(onScreen) // builder D
            ActiveWeeksCard(onScreen) // builder D
            SeasonGoalsCard(onScreen) // builder D
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.tile)) {
            val rows = listOf(
                Triple(tr("Ground log"), tr("Ground handling, reserve practice, gear checks"), Screen.GroundLog),
                Triple(tr("Confidence"), tr("How your flying feels over time"), Screen.Confidence),
                Triple(tr("SIV log"), tr("Courses and manoeuvres"), Screen.SivLog),
                Triple(tr("Licence"), tr("Skills signed and the logbook PDF"), Screen.Licence),
                Triple(tr("Bests and sites"), tr("Your longest, furthest and highest, and every site you have flown"), Screen.Bests),
                Triple(tr("Year in the Air"), tr("Your year as a timeline, with a picture to share"), Screen.Year(0)),
                Triple(tr("Monthly stats"), tr("Flights and airtime by month"), Screen.Stats),
                Triple(tr("Season score"), tr("Your XC season score and best flight, on the stats page"), Screen.Stats)
            )
            // G1 review: with the game hidden, Good Calls stay a plain row (the records stay visible and deletable).
            val shown = if (v.show && !GameSync.inAir()) rows
                else rows.take(1) + Triple(tr("Good Calls"), tr("Days you decided not to fly, and why"), Screen.GoodCall()) + rows.drop(1)
            shown.forEachIndexed { i, (t, s, to) ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.ln))
                HubLink(t, s) { onScreen(to) }
            }
        }
        FeaturesHubRow(onScreen) // builder B; G1 review: shown with Show trophies off too
        Spacer(Modifier.height(16.dp))
    }
}

/** One plain row of the hub: title, a short line, and the chevron. */
@Composable
private fun HubLink(title: String, sub: String, onClick: () -> Unit) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight)
            Text(sub, color = c.mu, fontSize = 13.sp, fontFamily = InterTight, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("›", color = c.mu, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

private fun shelfLine(s: Shelf): String = when (s) {
    Shelf.CRAFT -> tr("Skills you practise and courses you take.")
    Shelf.JUDGEMENT -> tr("Decisions, routines and an honest log. Private, never compared.")
    Shelf.JOURNEYS -> tr("Places and milestones, noticed after they happen.")
}

@Composable
private fun ShelfBlock(shelf: CabinetShelf, onScreen: (Screen) -> Unit) {
    val c = LocalBento.current
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(shelf.shelf.label, color = c.tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
            modifier = Modifier.weight(1f))
        if (shelf.earnedCount > 0) Kicker(tr("{0} earned", shelf.earnedCount))
    }
    Body(shelfLine(shelf.shelf), c.mu, 13.sp)
    shelf.groups.forEach { GroupTile(it, onScreen) }
}

@Composable
private fun GroupTile(g: CabinetGroup, onScreen: (Screen) -> Unit) {
    val c = LocalBento.current
    var all by rememberSaveable(g.id) { mutableStateOf(false) }
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kicker(g.title)
            val shown = if (all) g.earned else g.earned.take(FOLDED)
            shown.forEach { item -> TrophyRow(item, null) { onScreen(Screen.Trophy(item.award.key)) } }
            if (g.earned.size > FOLDED) Text(if (all) tr("Show fewer") else tr("Show all {0}", g.earned.size), color = c.tx, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { all = !all }.padding(vertical = 4.dp))
            if (g.next.isNotEmpty()) {
                if (g.earned.isNotEmpty()) Spacer(Modifier.height(2.dp))
                g.next.forEach { NextRow(it) }
            }
        }
    }
}

/** A "next one" (Craft and Judgement only): muted emblem with the part done, the title, and the count or the rule's words. */
@Composable
private fun NextRow(n: CabinetNext) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Emblem(n.rule.shelf, 36.dp, fraction = if (n.showsBar) n.fraction else 0f)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(n.title, color = c.tx, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val p = n.progress
            val sub = if (n.showsBar && p != null) tr("Next · ") + Cabinet.progressText(n.rule, p)
                else tr("Next · ") + com.paraglidingatlas.garud.game.Rules.words(n.rule.text.local().orEmpty(), n.rule.tiers.firstOrNull() ?: n.rule.atLeast, null)
            Text(sub, color = c.mu, fontSize = 12.sp, fontFamily = InterTight, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
