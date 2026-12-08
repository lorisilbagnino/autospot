package io.github.lorisilbagnino.autospot.ui

import android.app.LocaleConfig
import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** Lingua dell'app (API di sistema "lingua per app", Android 13+). */
object Language {
    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Tag delle lingue in cui l'app è tradotta (generate dal build). */
    fun available(context: Context): List<String> {
        if (!supported) return emptyList()
        val list = runCatching { LocaleConfig(context).supportedLocales }.getOrNull() ?: return listOf("en", "it")
        return (0 until list.size()).map { list[it].toLanguageTag() }.distinct()
    }

    /** Lingua scelta nell'app, null = segue il sistema. */
    fun current(context: Context): String? {
        if (!supported) return null
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        return if (locales.isEmpty) null else locales[0].toLanguageTag()
    }

    fun set(context: Context, tag: String?) {
        if (!supported) return
        context.getSystemService(LocaleManager::class.java).applicationLocales =
            if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }

    /** Nome della lingua scritto nella lingua stessa (es. "Italiano", "English"). */
    fun displayName(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }
}
