package org.fossify.messages.helpers

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fossify.messages.extensions.config
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RobolectricSmokeTest {
    @Test
    fun `config round trips through shared preferences`() {
        val config = ApplicationProvider.getApplicationContext<android.content.Context>().config
        config.sendOnEnter = true
        assertEquals(true, config.sendOnEnter)
    }
}
