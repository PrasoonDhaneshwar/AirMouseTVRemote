package com.prasoon.airmousetv.data.repository

import android.content.Context
import androidx.core.content.edit
import com.prasoon.airmousetv.data.api.PointerTrialState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val PREFS = "pointer_trial"
private const val KEY_CHECKED = "kept_free_checked"
private const val KEY_KEPT_FREE = "kept_free"
private const val KEY_BOUGHT = "bought"
private const val KEY_USED_DAYS = "used_days"
private const val KEY_INTRO_SEEN = "intro_seen"

/**
 * The pointer trial on this phone: the days it was used, whether it was bought, and whether it
 * stays free because the air mouse was set up before the paid unlock existed.
 *
 * Kept on the phone only. Clearing the app's data resets the trial, which is accepted: backup is
 * off, so it also wipes every TV pairing and the client certificate, and starting over means
 * pairing each TV again by code and by Bluetooth.
 */
@Singleton
class PointerTrialStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): PointerTrialState = PointerTrialState(
        bought = prefs.getBoolean(KEY_BOUGHT, false),
        keptFree = prefs.getBoolean(KEY_KEPT_FREE, false),
        usedDays = prefs.getStringSet(KEY_USED_DAYS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    )

    fun saveUsedDays(days: Set<Long>) {
        prefs.edit { putStringSet(KEY_USED_DAYS, days.map { it.toString() }.toSet()) }
    }

    /**
     * Remembers what Google Play last said about the purchase, so a phone that starts offline still
     * knows the pointer is paid for. Only a successful answer from Play changes it.
     */
    fun saveBought(bought: Boolean) {
        prefs.edit { putBoolean(KEY_BOUGHT, bought) }
    }

    /**
     * Decides once, the first time this version runs, whether the pointer stays free: it does if
     * [airMouseWasUsed] (in 2.0 or 3.0, when the air mouse was free). Asked only once, so use
     * during the trial never counts.
     */
    fun decideKeptFreeOnce(airMouseWasUsed: () -> Boolean) {
        if (prefs.getBoolean(KEY_CHECKED, false)) return
        prefs.edit {
            putBoolean(KEY_KEPT_FREE, airMouseWasUsed())
            putBoolean(KEY_CHECKED, true)
        }
    }

    var introSeen: Boolean
        get() = prefs.getBoolean(KEY_INTRO_SEEN, false)
        set(value) = prefs.edit { putBoolean(KEY_INTRO_SEEN, value) }

    /** Debug builds only: puts the trial back to [days] used days, without touching the purchase. */
    fun debugSetUsedDays(days: Set<Long>) {
        prefs.edit {
            putStringSet(KEY_USED_DAYS, days.map { it.toString() }.toSet())
            putBoolean(KEY_KEPT_FREE, false)
            if (days.isEmpty()) remove(KEY_INTRO_SEEN)
        }
    }
}
