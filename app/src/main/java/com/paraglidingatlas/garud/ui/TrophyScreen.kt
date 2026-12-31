package com.paraglidingatlas.garud.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.paraglidingatlas.garud.R
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.ShareCardFormat
import com.paraglidingatlas.garud.game.Cabinet
import com.paraglidingatlas.garud.game.GameSync
import com.paraglidingatlas.garud.game.Shelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.paraglidingatlas.garud.l10n.local
import com.paraglidingatlas.garud.l10n.tr

// G1.1, builder A: one trophy (award key [key], as in files/game/state.json): the emblem, what earned it in the
// rule's words, the date, the flight it came from (opens its debrief) or the ground fact, the tiers, and a share
// image of the trophy (trophies only, never a flight's outcome: safety rule 20).

@Composable
fun TrophyScreen(key: String, onBack: () -> Unit, onScreen: (Screen) -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = LocalBento.current
    val scope = rememberCoroutineScope()
    val v = rememberCabinetView()
    LaunchedEffect(Unit) { if (v.report == null) GameSync.poke(context) }
    val r = v.report
    val item = remember(v.items, key) { v.items.firstOrNull { i -> i.tiers.any { it.key == key } } }
    val award = item?.tiers?.firstOrNull { it.key == key }
    val rule = item?.rule
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val group = rule?.let { ru -> r?.rules?.groups?.firstOrNull { it.id == ru.group }?.title?.local() }
        ScreenHeader(rule?.let { it.shelf.label + (group?.let { g -> " · $g" } ?: "") } ?: tr("Progress"), tr("Trophy"), onBack)
        Spacer(Modifier.height(2.dp))
        if (!v.show || GameSync.inAir()) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("Trophies are switched off. Turn on Show trophies in Settings to see them."), c.tx) }
            return@Column
        }
        if (r == null) { Body(tr("Looking through your flights…"), c.mu); return@Column }
        if (item == null || award == null || rule == null) {
            BTile(Modifier.fillMaxWidth()) { Body(tr("This trophy is not in your cabinet."), c.tx) }
            WidePill(tr("Back"), onBack)
            return@Column
        }
        val title = Cabinet.title(rule, award, v.names)
        val words = Cabinet.words(rule, award, v.names)
        val date = trophyDate(award.evidenceMs)

        BTile(Modifier.fillMaxWidth(), pad = 20.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Emblem(rule.shelf, 96.dp)
                Text(title, color = c.tx, fontSize = 26.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight,
                    textAlign = TextAlign.Center)
                if (words.isNotBlank()) Text(words, color = c.tx, fontSize = 15.sp, lineHeight = 20.sp, fontFamily = InterTight, textAlign = TextAlign.Center)
                Kicker(date + if (award.history) tr(" · from your history") else "")
                if (rule.retired) Body(tr("No longer offered. It stays in your cabinet."), c.mu, 13.sp)
            }
        }

        BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(tr("What earned it"))
                Body(Cabinet.evidenceLine(award, v.names, ::trophyDate), c.tx, 15.sp, FontWeight.SemiBold)
                val flightId = award.evidenceIds.firstOrNull()
                if (flightId != null && !DemoFlights.isDemo(flightId)) Pill(tr("Open the flight"), { onScreen(Screen.Debrief(flightId)) },
                    Modifier.fillMaxWidth().border(1.dp, c.ln, RoundedCornerShape(18.dp)))
            }
        }

        val tiers = remember(item, r) { Cabinet.tierRows(item, r.progress[rule.id], r.ground) }
        if (tiers.size > 1 || tiers.any { it.second == null }) BTile(Modifier.fillMaxWidth(), pad = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kicker(tr("Tiers"))
                tiers.forEach { (t, a) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(com.paraglidingatlas.garud.game.Rules.words(rule.title.local() ?: rule.id, t, v.names.each(rule, award.each)),
                            color = if (a != null) c.tx else c.mu, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight,
                            modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        val p = r.progress[rule.id]
                        Kicker(if (a != null) trophyDate(a.evidenceMs) else p?.let { tr("Next · ") + Cabinet.progressText(rule, it) } ?: tr("Next"))
                    }
                }
            }
        }

        if (trophyShareable(rule.metric)) WidePill(tr("Share image"), {
            val info = TrophyCardInfo(title, words, date, award.history, rule.shelf)
            scope.launch {
                val bmp = withContext(Dispatchers.Default) { renderTrophyCard(context, info, c) }
                val file = withContext(Dispatchers.IO) {
                    File(File(context.cacheDir, "share").apply { mkdirs() }, "garud-trophy.png").also { f ->
                        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
                shareTrophy(context, file)
            }
        }, strong = true)
        if (trophyShareable(rule.metric)) Body(tr("The image shows the trophy and its date, never the flight's numbers."), c.mu, 13.sp)
        Spacer(Modifier.height(16.dp))
    }
}

/** What the trophy's share image shows. */
data class TrophyCardInfo(val title: String, val words: String, val date: String, val history: Boolean, val shelf: Shelf)

private fun font(context: Context, id: Int, fallback: Int): Typeface =
    runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, fallback)

private fun wrapped(text: String, paint: TextPaint, width: Int): StaticLayout =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setMaxLines(4).setEllipsize(android.text.TextUtils.TruncateAt.END).build()

/** The share image: the share card's header, the emblem, the title, the words and the date, in the 4:5 post size. */
fun renderTrophyCard(context: Context, info: TrophyCardInfo, c: BentoColors): Bitmap {
    val format = ShareCardFormat.POST
    val w = format.width; val h = format.height
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    val heavy = font(context, R.font.inter_tight_extrabold, Typeface.BOLD)
    val bold = font(context, R.font.inter_tight_bold, Typeface.BOLD)
    val semi = font(context, R.font.inter_tight_semibold, Typeface.NORMAL)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    cv.drawColor(c.bg.toArgb())
    val m = 64f

    // Header, as on the flight's share card: the eagle in its orange square and "Garud".
    val icon = RectF(m, m, m + 72f, m + 72f)
    fill.color = c.orange.toArgb()
    cv.drawRoundRect(icon, 18f, 18f, fill)
    ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)?.let { d ->
        val size = icon.height() * 1.62f
        cv.save(); cv.clipRect(icon)
        d.setBounds((icon.centerX() - size / 2).toInt(), (icon.centerY() - size / 2).toInt(), (icon.centerX() + size / 2).toInt(), (icon.centerY() + size / 2).toInt())
        d.draw(cv); cv.restore()
    }
    val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    text.typeface = heavy; text.textSize = 44f; text.color = c.tx.toArgb()
    cv.drawText(tr("Garud"), icon.right + 20f, icon.centerY() + 16f, text)

    // The card itself: a plain tile with the emblem in the shelf's colour.
    val card = RectF(m, 200f, w - m, h - 160f)
    fill.color = c.tile.toArgb()
    cv.drawRoundRect(card, 40f, 40f, fill)
    val col = shelfColor(info.shelf, c).toArgb()
    val cx = w / 2f; val cy = card.top + 250f; val rad = 150f
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 26f; color = col }
    cv.drawCircle(cx, cy, rad, ring)
    val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 22f; color = col; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    for (line in EmblemShape.lines(info.shelf)) {
        val p = android.graphics.Path()
        line.forEachIndexed { i, (x, y) -> if (i == 0) p.moveTo(cx + x * (rad + 13f), cy + y * (rad + 13f)) else p.lineTo(cx + x * (rad + 13f), cy + y * (rad + 13f)) }
        cv.drawPath(p, glyph)
    }

    val inner = (card.width() - 120f).toInt()
    var y = cy + rad + 70f
    fun block(s: String, face: Typeface, size: Float, color: Color, gap: Float) {
        if (s.isBlank()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size; this.color = color.toArgb() }
        val l = wrapped(s, tp, inner)
        cv.save(); cv.translate(card.left + 60f, y); l.draw(cv); cv.restore()
        y += l.height + gap
    }
    block(info.title, heavy, 68f, c.tx, 28f)
    block(info.words, semi, 38f, c.tx, 36f)
    block(info.date + if (info.history) tr(" · from your history") else "", bold, 34f, c.mu, 0f)

    // Footer: what it is.
    text.typeface = bold; text.textSize = 30f; text.color = c.mu.toArgb(); text.textAlign = Paint.Align.CENTER
    cv.drawText(tr("{0} · a trophy in Garud", info.shelf.label), cx, h - 90f, text)
    return bmp
}

private fun shareTrophy(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, tr("My trophy"))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(tr("My trophy"), uri)
    context.startActivity(Intent.createChooser(send, tr("Share")))
}

/**
 * G1 review: no share image for a trophy whose title is a height gained ("First 100 m thermal"): the image would carry a
 * climb number to compare. Every other trophy can be shared.
 */
fun trophyShareable(metric: com.paraglidingatlas.garud.game.Metric): Boolean = metric != com.paraglidingatlas.garud.game.Metric.THERMAL_GAIN_M
