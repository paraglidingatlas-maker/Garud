package com.paraglidingatlas.garud

import android.Manifest
import android.os.Build
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Run on a virtual phone by the build server after every change (.github/workflows/phone.yml). It does not judge
 * how anything looks: it catches the build that does not start at all, or dies when Android rebuilds the screen,
 * which no test on a desk computer can see.
 */
@RunWith(AndroidJUnit4::class)
class StartUpTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(*buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray())

    @Test fun theAppIsTheOneBuilt() {
        assertEquals("com.paraglidingatlas.garud", InstrumentationRegistry.getInstrumentation().targetContext.packageName)
    }

    @Test fun itStartsAndStaysUp() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            Thread.sleep(6_000) // the first screens, the settings load, the background refreshes
            assertEquals(Lifecycle.State.RESUMED, s.state)
        }
    }

    @Test fun itSurvivesAndroidRebuildingTheScreen() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            Thread.sleep(3_000)
            s.recreate()
            Thread.sleep(3_000)
            assertEquals(Lifecycle.State.RESUMED, s.state)
            s.moveToState(Lifecycle.State.CREATED) // sent to the background
            s.moveToState(Lifecycle.State.RESUMED) // and brought back
            Thread.sleep(1_000)
            assertTrue(s.state.isAtLeast(Lifecycle.State.RESUMED))
        }
    }

    @Test fun theSiteWatchJobCanBeSetAndCleared() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        // With nothing watched this cancels the job; it must never throw on a real phone.
        com.paraglidingatlas.garud.record.SiteWatchJob.sync(ctx)
    }
}
