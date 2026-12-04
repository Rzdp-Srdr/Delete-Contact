package com.example.background

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ContactChangeObserver(
    private val context: Context,
    private val scope: CoroutineScope,
    private val isWithinCooldown: () -> Boolean,
    private val onContactsChanged: suspend () -> Unit
) : ContentObserver(Handler(Looper.getMainLooper())) {

    private var isRegistered = false
    private var debounceJob: Job? = null

    fun register() {
        if (isRegistered) return
        runCatching {
            context.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                this
            )
            isRegistered = true
        }
    }

    fun unregister() {
        if (!isRegistered) return
        runCatching {
            context.contentResolver.unregisterContentObserver(this)
        }
        debounceJob?.cancel()
        isRegistered = false
    }

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        super.onChange(selfChange, uri)
        if (isWithinCooldown()) return
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(3_500L)
            if (!isWithinCooldown()) {
                onContactsChanged()
            }
        }
    }
}
