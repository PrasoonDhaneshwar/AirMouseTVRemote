package com.prasoon.airmousetv.data.model

import com.prasoon.airmousetv.data.api.POINTER_TRIAL_DAYS
import com.prasoon.airmousetv.data.api.PointerAccess

/** The sheets of the pointer trial: the one-time intro, and the unlock. */
enum class PointerSheet { INTRO, UNLOCK }

/**
 * The pointer's trial and unlock as the remote shows them. [access] is LOCKED only while no
 * pointer session is running: a session that was open when the trial ran out keeps going.
 * [price] is Google Play's text for the user's country, null until Play has sent it.
 */
data class PointerUiState(
    val access: PointerAccess = PointerAccess.TRIAL,
    val daysLeft: Int = POINTER_TRIAL_DAYS,
    val trialStarted: Boolean = false,
    val price: String? = null,
    val pending: Boolean = false,
    val sheet: PointerSheet? = null,
) {
    val unlocked: Boolean get() = access == PointerAccess.BOUGHT || access == PointerAccess.KEPT_FREE
    val locked: Boolean get() = access == PointerAccess.LOCKED
}
