package com.example.util

import android.content.Context
import android.widget.Toast

private var currentToast: Toast? = null

fun showAppToast(context: Context, message: String, duration: Int = Toast.LENGTH_SHORT) {
    try {
        currentToast?.cancel()
    } catch (_: Exception) {}
    currentToast = Toast.makeText(context.applicationContext, message, duration)
    currentToast?.show()
}
