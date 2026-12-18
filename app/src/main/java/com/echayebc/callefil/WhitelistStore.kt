package com.echayebc.callefil

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils

object WhitelistStore {
    private const val PREFS = "callefil_prefs"
    private const val KEY_LIST = "whitelist_numbers"
    private const val KEY_ENABLED = "block_all_enabled"
    private const val KEY_ALLOW_CONTACTS = "allow_contacts_enabled"

    fun normalize(raw: String): String =
        raw.filter { it.isDigit() || it == '+' }.removePrefix("00")

    fun isBlockAllEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setBlockAllEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isAllowContactsEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ALLOW_CONTACTS, true)

    fun setAllowContactsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ALLOW_CONTACTS, enabled).apply()
    }

    fun getWhitelist(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_LIST, emptySet())
            ?.map(::normalize)
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()

    fun addNumber(context: Context, raw: String): Set<String> {
        val n = normalize(raw)
        if (n.isEmpty()) return getWhitelist(context)
        val updated = getWhitelist(context) + n
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_LIST, updated).apply()
        return updated
    }

    fun removeNumber(context: Context, number: String): Set<String> {
        val updated = getWhitelist(context) - normalize(number)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_LIST, updated).apply()
        return updated
    }

    fun isWhitelisted(context: Context, raw: String): Boolean {
        val target = normalize(raw)
        if (target.isEmpty()) return false
        return getWhitelist(context).any { entry ->
            entry == target ||
                PhoneNumberUtils.compare(entry, target) ||
                target.endsWith(entry) ||
                entry.endsWith(target)
        }
    }

    fun lookupContactName(context: Context, phone: String): String? {
        if (phone.isBlank()) return null
        val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI
            .buildUpon()
            .appendPath(Uri.encode(phone))
            .build()
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
