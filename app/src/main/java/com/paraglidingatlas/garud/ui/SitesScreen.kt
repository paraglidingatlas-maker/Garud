package com.paraglidingatlas.garud.ui

// Wave 4, P3: the Atlas site guide list and its home tile.

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paraglidingatlas.garud.data.Atlas
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.SiteGeo
import com.paraglidingatlas.garud.data.SiteRegion
import com.paraglidingatlas.garud.data.SiteStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

/** Opens an https link in the browser. False when no browser could take it. */
fun openLink(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (_: ActivityNotFoundException) { false }

/** True when the phone has a network that reaches the internet. */
fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/**
 * The guide (loaded and refreshed off the main thread) and the phone's last known position, if any. With [freshOnly],
 * a position older than [SiteGeo.FRESH_MS] counts as none (the last fix may be from days ago, somewhere else).
 */
@Composable
private fun rememberAtlasAndHere(freshOnly: Boolean = false): Pair<Atlas?, Pair<Double, Double>?> {
    val context = LocalContext.current
    val atlas by SiteStore.atlas.collectAsStateWithLifecycle()
    var here by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(Unit) {
        here = withContext(Dispatchers.IO) {
            Here.lastKnown(context)
                ?.takeIf { !freshOnly || SiteGeo.isFresh(it.time, System.currentTimeMillis()) }
                ?.let { it.latitude to it.longitude }
        }
        SiteStore.refresh(context)
    }
    return atlas to here
}

/** Home: "Sites", or "You are at Kerio Valley" within 15 km of a site's take-off (then it opens that site). */
@Composable
fun SitesHomeTile(onSites: () -> Unit, onSite: (String) -> Unit) {
    val c = LocalBento.current
    val (atlas, here) = rememberAtlasAndHere(freshOnly = true)
    val at = remember(atlas, here) { if (atlas != null && here != null) SiteGeo.atSite(atlas.sites, here.first, here.second) else null }
    BTile(Modifier.fillMaxWidth().height(84.dp), onClick = { if (at != null) onSite(at.id) else onSites() }) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Kicker(if (at != null) tr("Site guide") else tr("Sites"))
                Text(if (at != null) tr("You are at {0}", at.name) else tr("Atlas site guide"), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Kicker(if (at != null) tr("Hazards, landings, weather") else atlas?.sites?.take(3)?.joinToString(", ") { it.name } ?: tr("Works offline"), c.mu)
            }
            Text("→", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = c.mu)
        }
    }
}

@Composable
fun SitesScreen(onBack: () -> Unit, onSite: (String) -> Unit) {
    val context = LocalContext.current
    val (atlas, here) = rememberAtlasAndHere()
    SitesContent(atlas, here, onBack, onSite, onLink = { openLink(context, it) })
}

/** The list, apart from loading, so it can be checked without a phone. */
@Composable
fun SitesContent(atlas: Atlas?, here: Pair<Double, Double>?, onBack: () -> Unit, onSite: (String) -> Unit, onLink: (String) -> Unit) {
    val c = LocalBento.current
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(tr("Paragliding Atlas"), tr("Sites"), onBack)
        if (atlas == null) {
            BTile(Modifier.fillMaxWidth(), pad = 16.dp) { Body(tr("Loading the site guide…"), c.mu) }
            return@Column
        }
        Body(sitesNote(atlas.sites), c.mu, 13.sp)
        // Regions ordered by their nearest site when the position is known; sites inside each region likewise.
        val regions = if (here == null) atlas.regions else atlas.regions.sortedBy { r ->
            r.sites.minOfOrNull { SiteGeo.distanceTo(it, here.first, here.second) } ?: Double.MAX_VALUE
        }
        regions.forEach { r -> RegionTile(r, here, onSite, onLink) }
        Kicker(tr("Guide version {0}, updated {1}", atlas.version, SiteDates.day(atlas.updated)))
        Spacer(Modifier.height(12.dp))
    }
}

/** Dates in the guide are ISO (2026-12-24); the app shows them as 24 Dec 2026, or as given when not a date. */
object SiteDates {
    fun day(iso: String): String = runCatching {
        java.time.LocalDate.parse(iso.trim()).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale))
    }.getOrDefault(iso)
}

/** The note above the list, following which sites the Atlas guide has checked on the ground. */
fun sitesNote(sites: List<Site>): String = when {
    sites.isNotEmpty() && sites.all { it.checked } -> tr("Facts from paraglidingatlas.com, checked on the ground by the Atlas guide. Always ask locally before you fly.")
    sites.any { it.checked } -> tr("Facts from paraglidingatlas.com. Some sites are not yet checked on the ground by the Atlas guide: always ask locally before you fly.")
    else -> tr("Facts from paraglidingatlas.com. Not yet checked on the ground by the Atlas guide: always ask locally before you fly.")
}

@Composable
private fun RegionTile(r: SiteRegion, here: Pair<Double, Double>?, onSite: (String) -> Unit, onLink: (String) -> Unit) {
    val c = LocalBento.current
    BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (!r.country.equals(r.name, ignoreCase = true)) Kicker(r.country)
                    Text(r.name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
                }
                if (r.comingSoon) Kicker(tr("Coming soon"), c.orange)
            }
            if (r.season.isNotBlank()) Text(tr("Season: {0}", r.season), color = c.tx, fontSize = 12.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = InterTight, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (r.comingSoon) Body(tr("No site details yet."), c.mu, 14.sp)
            val sites = if (here == null) r.sites else r.sites.sortedBy { SiteGeo.distanceTo(it, here.first, here.second) }
            sites.forEach { s -> SiteRow(s, here, onSite) }
            if (r.tour.isNotBlank()) Pill(if (r.comingSoon) tr("Ask about the tour") else tr("Atlas tour page"), { onLink(r.tour) },
                Modifier.fillMaxWidth(), strong = r.comingSoon)
        }
    }
}

@Composable
private fun SiteRow(s: Site, here: Pair<Double, Double>?, onSite: (String) -> Unit) {
    val c = LocalBento.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bg)
            .clickable(role = Role.Button) { onSite(s.id) }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (s.takeoffs.isNotEmpty()) c.ok else c.mu))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Kicker(when {
                s.takeoffs.isEmpty() -> tr("No take-off position yet")
                else -> trn(s.takeoffs.size, "{0} take-off", "{0} take-offs", s.takeoffs.size) +
                    if (s.landings.isNotEmpty()) " · " + (if (s.checked) trn(s.landings.size, "{0} landing", "{0} landings", s.landings.size) else trn(s.landings.size, "{0} reported landing", "{0} reported landings", s.landings.size)) else ""
            })
        }
        here?.let { Kicker(SiteGeo.distanceText(SiteGeo.distanceTo(s, it.first, it.second)), c.tx) }
        Spacer(Modifier.width(6.dp))
        Text("›", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = c.mu)
    }
}
