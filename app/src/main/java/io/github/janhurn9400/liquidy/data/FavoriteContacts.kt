package io.github.janhurn9400.liquidy.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.Contacts
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat

/** The starred contacts of the address book, for the Contacts widget. */
object FavoriteContacts {
    data class Person(val name: String, val photo: ImageBitmap?, val uri: Uri?) {
        val first get() = name.trim().substringBefore(' ')
        val initials get() = name.split(' ').filter { it.firstOrNull()?.isLetterOrDigit() == true }
            .let { words -> listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull()) }
            .joinToString("") { it.take(1).uppercase() }
    }

    fun allowed(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** null = no permission. Blocking. */
    fun load(context: Context, limit: Int): List<Person>? {
        if (!allowed(context)) return null
        return runCatching {
            context.contentResolver.query(Contacts.CONTENT_URI,
                arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI),
                "${Contacts.STARRED} = 1", null, "${Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED")?.use { c ->
                buildList {
                    while (size < limit && c.moveToNext()) {
                        val photo = c.getString(3)?.let { uri ->
                            runCatching { context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
                        }
                        add(Person(c.getString(2).orEmpty(), photo?.asImageBitmap(), Contacts.getLookupUri(c.getLong(0), c.getString(1))))
                    }
                }
            }
        }.getOrNull() ?: emptyList()
    }
}
