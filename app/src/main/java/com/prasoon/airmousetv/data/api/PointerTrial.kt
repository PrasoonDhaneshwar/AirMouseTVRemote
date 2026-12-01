package com.prasoon.airmousetv.data.api

/**
 * Days of pointer use the free trial gives. Counted as days on which the pointer actually
 * connected, not calendar days, so someone who uses the TV at weekends gets the same real use as a
 * daily user (docs/design/air-mouse.md section 11.2).
 */
const val POINTER_TRIAL_DAYS = 7

/** The Play Console product that unlocks the pointer. It can never be changed or reused once created. */
const val POINTER_PRODUCT_ID = "pointer_unlock"

/** Whether the pointer may be used right now, and why. */
enum class PointerAccess {
    /** Bought through Google Play (or received with Play Pass). */
    BOUGHT,

    /** The air mouse was already set up before the paid unlock existed, so it stays free on this phone. */
    KEPT_FREE,

    /** Within the trial: fewer than [POINTER_TRIAL_DAYS] days used, or today is one of them. */
    TRIAL,

    /** The trial is used up and nothing was bought. */
    LOCKED,
}

/** What the trial needs to know to decide [PointerAccess]. [usedDays] are local epoch days. */
data class PointerTrialState(
    val bought: Boolean = false,
    val keptFree: Boolean = false,
    val usedDays: Set<Long> = emptySet(),
)

/**
 * The access on [today]. The last day counted stays usable to its end, so a session started on
 * the last trial day isn't cut off by the count. Only the last one: an earlier counted day would
 * let a phone whose clock is set back to it use the pointer for ever.
 */
fun PointerTrialState.accessOn(today: Long): PointerAccess = when {
    bought -> PointerAccess.BOUGHT
    keptFree -> PointerAccess.KEPT_FREE
    usedDays.size < POINTER_TRIAL_DAYS || today == usedDays.maxOrNull() -> PointerAccess.TRIAL
    else -> PointerAccess.LOCKED
}

/** Trial days not yet used, never below zero. */
val PointerTrialState.daysLeft: Int get() = (POINTER_TRIAL_DAYS - usedDays.size).coerceAtLeast(0)

/** True once the pointer has connected on at least one trial day. */
val PointerTrialState.trialStarted: Boolean get() = usedDays.isNotEmpty()

/**
 * The state after the pointer connected on [today]: the day is counted if the trial is what
 * allows it. Owners aren't counted, and a locked day is never added (the pointer shouldn't have
 * connected, and counting it would not give more days anyway).
 */
fun PointerTrialState.afterUseOn(today: Long): PointerTrialState =
    if (accessOn(today) == PointerAccess.TRIAL && today !in usedDays) copy(usedDays = usedDays + today) else this

/**
 * The local calendar day of [millis] as days since 1970-01-01, given the time zone's offset from
 * UTC at that moment. java.time needs API 26 and the app supports 24, so the day is worked out by
 * hand. Days before 1970 never occur here, so plain division is enough.
 */
fun localEpochDay(millis: Long, zoneOffsetMillis: Int): Long = Math.floorDiv(millis + zoneOffsetMillis, MILLIS_PER_DAY)

private const val MILLIS_PER_DAY = 86_400_000L
