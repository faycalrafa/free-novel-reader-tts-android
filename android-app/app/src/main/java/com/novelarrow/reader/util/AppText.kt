package com.novelarrow.reader.util

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.novelarrow.reader.ReaderApplication

/**
 * Texts in the interface language for code without a composition: ViewModels, services, notifications, data classes.
 * Composables use `stringResource` and `pluralStringResource`.
 */
object AppText {
    // Always made from the application context.
    @SuppressLint("StaticFieldLeak")
    @Volatile
    private var localized: Context? = null

    fun get(@StringRes id: Int, vararg args: Any): String =
        context()?.getString(id, *args).orEmpty()

    /** [count] only picks the form; pass it in [args] too when the text shows it. */
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        context()?.resources?.getQuantityString(id, count, *args).orEmpty()

    /** To call when the chosen language or the phone's language changes. */
    fun refresh(context: Context) {
        localized = AppLanguage.context(context.applicationContext ?: context)
    }

    /** Null in plain unit tests, which have no resources: the texts are empty there. */
    private fun context(): Context? =
        localized ?: ReaderApplication.instanceOrNull?.let { AppLanguage.context(it) }
}
