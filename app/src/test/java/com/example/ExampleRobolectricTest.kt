package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.LocalOfflineEngine
import com.example.ai.ShamModelTier
import com.example.data.local.ShamDatabase
import com.example.data.remote.WebSearchService
import com.example.ui.theme.ArabicFontOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and font system defaults are Sham AI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Sham AI", context.getString(R.string.app_name))
        assertEquals(ArabicFontOption.THULUTH, ArabicFontOption.fromKey(null))
        assertEquals(7, ArabicFontOption.entries.size)
        assertEquals(3, ShamModelTier.entries.size)
    }

    @Test
    fun `offline engine evaluates math and greets in Syrian Arabic`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dao = ShamDatabase.getInstance(context).shamDao()
        val engine = LocalOfflineEngine(context, dao)

        val greeting = engine.respondOffline("مرحبا شلونك")
        assertTrue(greeting.contains("أهلاً") || greeting.contains("شام"))

        val math = engine.respondOffline("احسب (12 + 8) * 3")
        assertTrue(math.contains("60"))
    }

    @Test
    fun `web search skips casual chat and triggers on factual live queries`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ws = WebSearchService(context)
        assertFalse(ws.shouldSearchInternet("مرحبا كيفك"))
        assertFalse(ws.shouldSearchInternet("عم بمزح معك"))
        assertTrue(ws.shouldSearchInternet("ما هو سعر صرف الدولار اليوم وأخبار الطقس"))
    }
}
