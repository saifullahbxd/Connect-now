package com.example.data

import android.content.Context
import android.provider.ContactsContract
import com.example.model.PublicProfile
import com.example.model.normalizePhoneNumber
import com.example.model.phoneMatchKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceContact(
    val name: String,
    val rawPhone: String,
    val normalizedPhone: String,
    val matchKeys: List<String>
)

data class MatchedRegisteredContact(
    val profile: PublicProfile,
    val deviceContactName: String,
    val matchedPhone: String
)

object LocalContactsSync {

    suspend fun readDeviceContacts(context: Context): List<DeviceContact> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val byNormalized = linkedMapOf<String, DeviceContact>()

        runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val rawNumber = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    val normalized = normalizePhoneNumber(rawNumber)
                    if (normalized.isEmpty() || byNormalized.containsKey(normalized)) continue
                    val contactName = if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.trim().orEmpty()
                    } else {
                        ""
                    }
                    byNormalized[normalized] = DeviceContact(
                        name = contactName.ifBlank { rawNumber },
                        rawPhone = rawNumber,
                        normalizedPhone = normalized,
                        matchKeys = phoneMatchKeys(rawNumber)
                    )
                }
            }
        }
        byNormalized.values.toList()
    }

    fun matchContactsAgainstProfiles(
        deviceContacts: List<DeviceContact>,
        profiles: List<PublicProfile>,
        currentUserId: String
    ): List<MatchedRegisteredContact> {
        if (deviceContacts.isEmpty() || profiles.isEmpty()) return emptyList()

        val contactByKey = hashMapOf<String, DeviceContact>()
        deviceContacts.forEach { contact ->
            contact.matchKeys.forEach { key ->
                contactByKey.putIfAbsent(key, contact)
            }
        }

        val matched = linkedMapOf<String, MatchedRegisteredContact>()
        profiles.forEach { profile ->
            if (profile.uid == currentUserId || profile.suspended) return@forEach
            val profileKeys = buildSet {
                profile.normalizedPhone?.takeIf { it.isNotBlank() }?.let { addAll(phoneMatchKeys(it)) }
                profile.phoneNumber?.takeIf { it.isNotBlank() }?.let { addAll(phoneMatchKeys(it)) }
            }
            val hit = profileKeys.firstNotNullOfOrNull { contactByKey[it] }
            if (hit != null && !matched.containsKey(profile.uid)) {
                matched[profile.uid] = MatchedRegisteredContact(
                    profile = profile,
                    deviceContactName = hit.name,
                    matchedPhone = profile.phoneNumber ?: hit.rawPhone
                )
            }
        }
        return matched.values.sortedBy { it.deviceContactName.lowercase() }
    }
}
