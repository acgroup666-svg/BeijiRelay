package com.beiji.relay.core

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import com.beiji.relay.data.Prefs

object ContactResolver {
    fun name(ctx: Context, number: String?): String? {
        if (number.isNullOrBlank() || !Prefs.contactName || !ctx.has(Manifest.permission.READ_CONTACTS)) return null
        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }
}
