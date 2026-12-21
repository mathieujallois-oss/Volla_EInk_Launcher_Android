package com.volla.einklauncher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

object ContactsRepository {

    fun hasPermission(ctx: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun loadContacts(ctx: Context, maxCount: Int = 500): List<ContactItem> {
        if (!hasPermission(ctx)) return emptyList()
        val list = mutableListOf<ContactItem>()
        val seen = HashSet<String>()
        try {
            val proj = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.STARRED
            )
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                proj,
                null,
                null,
                "display_name COLLATE NOCASE ASC"
            )?.use { c ->
                val idxName = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val idxPhone = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val idxStar = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
                while (c.moveToNext() && list.size < maxCount) {
                    val name = if (idxName >= 0) c.getString(idxName)?.trim() else null
                    val phone = if (idxPhone >= 0) c.getString(idxPhone)?.trim() else null
                    val starred = if (idxStar >= 0) c.getInt(idxStar) == 1 else false
                    if (name.isNullOrBlank() || phone.isNullOrBlank()) continue
                    val dedup = "${name.lowercase()}|${phone.replace(" ", "")}"
                    if (seen.add(dedup)) {
                        list.add(ContactItem(name, phone, starred))
                    }
                }
            }
        } catch (_: Exception) {}
        return list.sortedBy { AlphabetHelper.normalizeForSearch(it.name) }
    }
}
