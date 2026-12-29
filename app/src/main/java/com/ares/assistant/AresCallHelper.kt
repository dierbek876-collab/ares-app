package com.ares.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.core.content.ContextCompat

object AresCallHelper {

    private const val MAX_PACKAGE = "ru.oneme.app"

    fun findPhoneByName(context: Context, nameQuery: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        val uri = Uri.withAppendedPath(
            ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI,
            Uri.encode(nameQuery.trim())
        )
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)

        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(0)
            }
        }
        return null
    }

    fun callByPhone(context: Context, contactOrNumber: String) {
        val rawNumber = if (contactOrNumber.any { it.isDigit() }) {
            contactOrNumber
        } else {
            findPhoneByName(context, contactOrNumber)
        }

        if (rawNumber.isNullOrBlank()) {
            Toast.makeText(context, "Контакт «$contactOrNumber» не найден", Toast.LENGTH_SHORT).show()
            return
        }

        val cleanNumber = rawNumber.replace(Regex("[^+0-9]"), "")
        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val action = if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$cleanNumber")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun callInMax(context: Context, nameQuery: String) {
        val hasContactsPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasContactsPermission) {
            val dataId = findMaxCallDataId(context, nameQuery)
            if (dataId != null) {
                val dataUri = Uri.withAppendedPath(ContactsContract.Data.CONTENT_URI, dataId.toString())
                val callIntent = Intent(Intent.ACTION_VIEW, dataUri).apply {
                    setPackage(MAX_PACKAGE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (callIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(callIntent)
                    return
                }
            }
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(MAX_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        } else {
            Toast.makeText(context, "Приложение MAX не установлено", Toast.LENGTH_SHORT).show()
        }
    }

    private fun findMaxCallDataId(context: Context, nameQuery: String): Long? {
        val selection = "${ContactsContract.Data.DISPLAY_NAME_PRIMARY} LIKE ? AND " +
            "${ContactsContract.Data.MIMETYPE} LIKE ?"
        val selectionArgs = arrayOf("%${nameQuery.trim()}%", "%oneme%")
        val projection = arrayOf(ContactsContract.Data._ID)

        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getLong(0)
            }
        }
        return null
    }
}
