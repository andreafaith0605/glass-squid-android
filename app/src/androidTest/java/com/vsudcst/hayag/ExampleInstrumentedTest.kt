package com.vsudcst.hayag

import android.content.pm.ApplicationInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.vsudcst.hayag", appContext.packageName)
    }

    @Test
    fun allowBackupIsDisabledForAuthSafety() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(0, appContext.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun mainActivitySurvivesLifecycleRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.recreate()
            scenario.onActivity { activity ->
                assertEquals("com.vsudcst.hayag", activity.packageName)
            }
        }
    }
}
