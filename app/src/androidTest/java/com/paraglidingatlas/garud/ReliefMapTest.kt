package com.paraglidingatlas.garud

import android.graphics.Bitmap
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.paraglidingatlas.garud.data.ReliefStyle
import com.paraglidingatlas.garud.ui.ReliefEngine
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.maps.MapView
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Step 29: the new map engine drawn for real on the build server's virtual phone, over the network, with the same
 * style the debrief uses. It proves the engine starts on Android and that the height data, the shading and the
 * flight reach the screen. The picture is kept with the test report. It cannot say whether the map is fast or
 * pretty on a real phone.
 */
@RunWith(AndroidJUnit4::class)
class ReliefMapTest {
    @Test fun theNewMapDrawsTheGroundAndTheFlight() {
        val blue = 0xFF2B8FD6.toInt(); val red = 0xFFD92D20.toInt()
        val path = (0..60).map { doubleArrayOf(45.78 + it * 0.002 + 0.01 * Math.sin(it / 4.0), 6.20 + it * 0.0022) }
        val style = ReliefStyle.json(ReliefStyle.range(listOf(447.0, 2210.0)), path, path.indices.map { if (it in 25..38) red else blue }, listOf(path[20], path[44]))
        val b = ReliefStyle.bounds(path)
        val drawn = CountDownLatch(1)
        var picture: Bitmap? = null
        var failed: String? = null
        var asked = false
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            var view: MapView? = null
            s.onActivity { a ->
                val d = a.resources.displayMetrics.density
                val v = ReliefEngine.view(a, style, doubleArrayOf((b[0] + b[2]) / 2, (b[1] + b[3]) / 2), ReliefStyle.zoom(b, 360.0, 480.0),
                    onFail = { failed = "the map said it could not load"; drawn.countDown() })
                view = v
                if (v == null) { failed = "the engine did not start"; drawn.countDown(); return@onActivity }
                a.addContentView(v, FrameLayout.LayoutParams((360 * d).toInt(), (480 * d).toInt()))
                v.onStart(); v.onResume()
                v.addOnDidFinishRenderingMapListener { fully ->
                    if (fully && !asked) { asked = true; v.getMapAsync { m -> m.snapshot { bmp -> picture = bmp; drawn.countDown() } } }
                }
            }
            val inTime = drawn.await(150, TimeUnit.SECONDS)
            s.onActivity {
                view?.let { v -> v.onPause(); v.onStop(); (v.parent as? ViewGroup)?.removeView(v); v.onDestroy() }
            }
            assertNull(failed, failed)
            assertTrue("the map was not fully drawn in 150 s (no network on the virtual phone?)", inTime)
        }
        val bmp = picture
        assertNotNull("no picture of the map", bmp)
        save(bmp!!)
        // Count colours on a grid, rounded coarsely. A map that got no height data is one flat colour with a line on it.
        val seen = HashSet<Int>()
        var reddish = 0; var bluish = 0
        for (y in 0 until bmp.height step 6) for (x in 0 until bmp.width step 6) {
            val p = bmp.getPixel(x, y)
            val r = p shr 16 and 255; val g = p shr 8 and 255; val bl = p and 255
            seen.add((r shr 4 shl 8) or (g shr 4 shl 4) or (bl shr 4))
            if (r > 190 && g < 90 && bl < 90) reddish++
            if (bl > 180 && r < 90 && g in 110..180) bluish++
        }
        assertTrue("only ${seen.size} colours: the ground was not drawn", seen.size >= 40)
        assertTrue("the flight is not on the map (red $reddish, blue $bluish)", reddish >= 3 && bluish >= 3)
    }

    private fun save(bmp: Bitmap) {
        val args = InstrumentationRegistry.getArguments()
        val dir = args.getString("additionalTestOutputDir")?.let { File(it) }
            ?: InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null) ?: return
        try { dir.mkdirs(); File(dir, "new-map.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Exception) {}
    }
}
