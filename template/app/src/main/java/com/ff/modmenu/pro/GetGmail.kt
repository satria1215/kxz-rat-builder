package com.ff.modmenu.pro

import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract
import android.util.Log

class GetGmail(private val context: Context) {

    data class EmailAccount(val email: String, val type: String)

    fun getGmailAccounts(): List<EmailAccount> {
        val emails = mutableListOf<EmailAccount>()
        
        // 1. Try AccountManager (Best for actual device accounts)
        try {
            val accountManager = android.accounts.AccountManager.get(context)
            val accounts = accountManager.getAccountsByType("com.google")
            for (account in accounts) {
                if (emails.none { it.email == account.name }) {
                    emails.add(EmailAccount(account.name, "Device Account"))
                }
            }
        } catch (e: Exception) {
            Log.e("GetGmail", "Error fetching from AccountManager", e)
        }

        // 2. Fallback: Contacts Contract (Profile & Contacts)
        val uri = ContactsContract.CommonDataKinds.Email.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Email.ADDRESS
        )
        
        var cursor: Cursor? = null
        try {
            cursor = context.contentResolver.query(uri, projection, null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val emailIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                if (emailIndex != -1) {
                    do {
                        val email = cursor.getString(emailIndex)
                        if (email != null && email.isNotEmpty()) {
                            if (emails.none { it.email == email }) {
                                emails.add(EmailAccount(email, "Contact/Profile"))
                            }
                        }
                    } while (cursor.moveToNext())
                }
            }
        } catch (e: Exception) {
            Log.e("GetGmail", "Error fetching emails from Contacts", e)
        } finally {
            cursor?.close()
        }
        
        return emails
    }
}
