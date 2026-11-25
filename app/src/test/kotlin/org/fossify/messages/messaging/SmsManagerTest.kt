package org.fossify.messages.messaging

import android.telephony.SmsManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klinker.android.send_message.Settings
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@Suppress("DEPRECATION")
@RunWith(AndroidJUnit4::class)
class SmsManagerTest {

    @Before
    fun setUp() {
        resetSmsManagerCache()
    }

    @Test
    fun `returns the sms manager of the requested subscription`() {
        assertSame(SmsManager.getSmsManagerForSubscriptionId(5), getSmsManager(5))
    }

    @Test
    fun `switching subscriptions switches sms managers`() {
        getSmsManager(5)
        assertSame(SmsManager.getSmsManagerForSubscriptionId(6), getSmsManager(6))
        assertSame(SmsManager.getSmsManagerForSubscriptionId(5), getSmsManager(5))
    }

    @Test
    fun `default subscription uses the default sms manager`() {
        getSmsManager(5)
        assertSame(SmsManager.getDefault(), getSmsManager(Settings.DEFAULT_SUBSCRIPTION_ID))
    }
}
