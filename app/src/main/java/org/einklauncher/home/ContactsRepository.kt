package org.einklauncher.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class RecipientSuggestion(
    val name: String,
    val value: String,
    val isEmail: Boolean,
    val starred: Boolean = false
)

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

    /** Numéros ET adresses e-mail du répertoire, pour l'autocomplétion « Rédiger ». */
    fun loadRecipientSuggestions(ctx: Context, maxCount: Int = 1500): List<RecipientSuggestion> {
        if (!hasPermission(ctx)) return emptyList()
        val list = mutableListOf<RecipientSuggestion>()
        val seen = HashSet<String>()
        fun add(name: String?, value: String?, isEmail: Boolean, starred: Boolean = false) {
            val n = name?.trim().orEmpty()
            val v = value?.trim().orEmpty()
            if (n.isBlank() || v.isBlank()) return
            val dedup = "${n.lowercase()}|${v.replace(" ", "").lowercase()}"
            if (seen.add(dedup)) list.add(RecipientSuggestion(n, v, isEmail, starred))
        }
        for (c in loadContacts(ctx, maxCount)) add(c.name, c.phone, false, c.starred)
        try {
            val proj = arrayOf(
                ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Email.ADDRESS
            )
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                proj,
                null,
                null,
                "display_name COLLATE NOCASE ASC"
            )?.use { c ->
                val idxName = c.getColumnIndex(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME)
                val idxAddr = c.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (c.moveToNext() && list.size < maxCount) {
                    add(
                        if (idxName >= 0) c.getString(idxName) else null,
                        if (idxAddr >= 0) c.getString(idxAddr) else null,
                        true
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    fun searchRecipients(
        all: List<RecipientSuggestion>,
        query: String,
        limit: Int = 6
    ): List<RecipientSuggestion> {
        val q = AlphabetHelper.normalizeForSearch(query)
        if (q.isBlank()) return emptyList()
        val qDigits = q.filter { it.isDigit() }
        return all.mapNotNull { s ->
            val name = AlphabetHelper.normalizeForSearch(s.name)
            val value = AlphabetHelper.normalizeForSearch(s.value)
            val valueDigits = s.value.filter { it.isDigit() }
            val score = when {
                name.startsWith(q) -> 0
                name.split(' ', '-', '\'').any { it.startsWith(q) } -> 1
                name.contains(q) -> 2
                value.startsWith(q) -> 3
                qDigits.length >= 3 && valueDigits.contains(qDigits) -> 4
                value.contains(q) -> 5
                else -> return@mapNotNull null
            }
            Triple(if (s.starred) score - 1 else score, name, s)
        }.sortedWith(compareBy({ it.first }, { it.second }))
            .take(limit)
            .map { it.third }
    }
}
