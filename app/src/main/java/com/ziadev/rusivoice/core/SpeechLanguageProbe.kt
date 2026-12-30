package com.ziadev.rusivoice.core

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Asks the device's recognition service which languages it supports, using the
 * documented ACTION_GET_LANGUAGE_DETAILS broadcast. Gives up after [TIMEOUT_MS]
 * and reports null, in which case the caller should try a real recognition
 * request and react to its error code.
 */
object SpeechLanguageProbe {

    data class Result(
        val recognizerPackage: String?,
        val languages: List<String>?
    ) {
        /** null means "unknown", so the caller keeps the mic enabled. */
        val arabicSupported: Boolean?
            get() = languages?.any { it.startsWith("ar", ignoreCase = true) }
    }

    private const val TIMEOUT_MS = 1500L

    private class DetailsReceiver(
        private val onDetails: (List<String>?) -> Unit
    ) : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val languages = try {
                getResultExtras(false)
                    ?.getStringArrayList(RecognizerIntent.EXTRA_SUPPORTED_LANGUAGES)
            } catch (_: Exception) {
                null
            }
            onDetails(languages)
        }
    }

    fun probe(context: Context, onResult: (Result) -> Unit) {
        val appContext = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        lateinit var receiver: BroadcastReceiver

        val finish: (List<String>?) -> Unit = { languages ->
            if (!finished) {
                finished = true
                try {
                    appContext.unregisterReceiver(receiver)
                } catch (_: Exception) {
                }
                onResult(Result(recognizerPackage(appContext), languages))
            }
        }

        receiver = DetailsReceiver { languages -> finish(languages) }

        try {
            appContext.registerReceiver(
                receiver,
                IntentFilter(RecognizerIntent.ACTION_GET_LANGUAGE_DETAILS)
            )
            val intent = Intent(RecognizerIntent.ACTION_GET_LANGUAGE_DETAILS).apply {
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            }
            appContext.sendOrderedBroadcast(
                intent,
                null,
                receiver,
                handler,
                Activity.RESULT_OK,
                null,
                null
            )
        } catch (_: Exception) {
            finish(null)
            return
        }

        handler.postDelayed({ finish(null) }, TIMEOUT_MS)
    }

    fun recognizerPackage(context: Context): String? {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return null
        return try {
            context.packageManager
                .queryIntentServices(Intent("android.speech.RecognitionService"), 0)
                .firstOrNull()
                ?.serviceInfo
                ?.packageName
        } catch (_: Exception) {
            null
        }
    }
}
