package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DeviceContact
import com.example.data.LocalContactsSync
import com.example.model.CallStatus
import com.example.model.ChatType
import com.example.model.MediaType
import com.example.model.PublicProfile
import com.example.model.buildSearchKeywords
import com.example.model.normalizePhoneNumber
import com.example.model.phoneMatchKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and firestore database id are configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Connect Now", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `search keywords and enum deserialization fall back safely`() {
        val keywords = buildSearchKeywords("Alice Vance", "alice_v")
        assertTrue("al" in keywords)
        assertTrue("alice" in keywords)
        assertTrue("vance" in keywords)

        assertEquals(ChatType.DIRECT, ChatType.fromWire("unknown_type"))
        assertEquals(MediaType.TEXT, MediaType.fromWire("legacy"))
        assertEquals(CallStatus.ENDED, CallStatus.fromWire(null))
        assertTrue(CallStatus.ENDED.isTerminal)
        assertTrue(CallStatus.DECLINED.isTerminal)
    }

    @Test
    fun `phone normalization and contact matching resolve registered users`() {
        assertEquals("15552345678", normalizePhoneNumber("+1 (555) 234-5678"))
        assertEquals("5552345678", normalizePhoneNumber("555-234-5678"))
        assertEquals("", normalizePhoneNumber("12345"))

        assertTrue("5552345678" in phoneMatchKeys("+1 (555) 234-5678"))
        assertTrue("15552345678" in phoneMatchKeys("555-234-5678"))

        val deviceContacts = listOf(
            DeviceContact(
                name = "Mom",
                rawPhone = "+1 (555) 234-5678",
                normalizedPhone = normalizePhoneNumber("+1 (555) 234-5678"),
                matchKeys = phoneMatchKeys("+1 (555) 234-5678")
            ),
            DeviceContact(
                name = "Suspended User",
                rawPhone = "5559990000",
                normalizedPhone = normalizePhoneNumber("5559990000"),
                matchKeys = phoneMatchKeys("5559990000")
            )
        )

        val profiles = listOf(
            PublicProfile(
                uid = "u1",
                displayName = "Self",
                phoneNumber = "+1 555 234 5678",
                normalizedPhone = "15552345678"
            ),
            PublicProfile(
                uid = "u2",
                displayName = "Jane Doe",
                handle = "jane_d",
                phoneNumber = "555-234-5678",
                normalizedPhone = "5552345678"
            ),
            PublicProfile(
                uid = "u3",
                displayName = "Suspended Account",
                phoneNumber = "5559990000",
                normalizedPhone = "5559990000",
                suspended = true
            )
        )

        val matched = LocalContactsSync.matchContactsAgainstProfiles(
            deviceContacts = deviceContacts,
            profiles = profiles,
            currentUserId = "u1"
        )
        assertEquals(1, matched.size)
        assertEquals("u2", matched.first().profile.uid)
        assertEquals("Mom", matched.first().deviceContactName)
    }
}
