package com.prasoon.airmousetv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prasoon.airmousetv.R
import com.prasoon.airmousetv.data.api.POINTER_TRIAL_DAYS
import com.prasoon.airmousetv.data.api.PointerAccess
import com.prasoon.airmousetv.data.model.PointerUiState
import com.prasoon.airmousetv.ui.theme.AirMouseTVRemoteTheme
import com.prasoon.airmousetv.ui.theme.Faint
import com.prasoon.airmousetv.ui.theme.Muted
import com.prasoon.airmousetv.ui.theme.SheetSurface
import com.prasoon.airmousetv.ui.theme.SurfaceMid

/**
 * Shown once, the first time the pointer is opened: what the trial gives, that the remote stays
 * free, and the way into the Bluetooth setup. The days count from the first pointer connection,
 * not from this sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrialIntroSheet(onStartSetup: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetSurface,
        dragHandle = { SheetHandle() }
    ) {
        TrialIntroContent(onStartSetup)
    }
}

@Composable
private fun TrialIntroContent(onStartSetup: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PointAtTvDrawing(Modifier.fillMaxWidth().height(104.dp))
        Text(
            pluralStringResource(R.plurals.pointer_intro_title, POINTER_TRIAL_DAYS, POINTER_TRIAL_DAYS),
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
        )
        Text(
            stringResource(R.string.pointer_intro_body),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.pointer_intro_free), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp))
        }
        Text(
            pluralStringResource(R.plurals.pointer_intro_note, POINTER_TRIAL_DAYS, POINTER_TRIAL_DAYS),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = Muted
        )
        PrimaryAction(stringResource(R.string.pointer_intro_start), onStartSetup)
    }
}

/** What [UnlockSheet] tells the rest of the app. */
internal class UnlockActions(
    val onBuy: () -> Unit = {},
    val onRestore: () -> Unit = {},
)

/**
 * Sells the pointer: what it does, Google Play's price for the user's country, Buy and Restore.
 * Opened when the pointer is chosen after the trial is used up, or from the menu at any time
 * before buying. Without a price from Play (offline, or a build not installed from Play) Buy waits.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UnlockSheet(pointer: PointerUiState, actions: UnlockActions, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetSurface,
        dragHandle = { SheetHandle() }
    ) {
        UnlockContent(pointer, actions)
    }
}

@Composable
private fun UnlockContent(pointer: PointerUiState, actions: UnlockActions) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            stringResource(R.string.pointer_unlock_title),
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
        )
        Text(
            if (pointer.locked) pluralStringResource(R.plurals.pointer_unlock_used_up, POINTER_TRIAL_DAYS, POINTER_TRIAL_DAYS)
            else pluralStringResource(R.plurals.pointer_unlock_in_trial, pointer.daysLeft, pointer.daysLeft),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Feature(Icons.Default.TouchApp, stringResource(R.string.pointer_unlock_trackpad_label), stringResource(R.string.pointer_unlock_trackpad))
            Feature(Icons.Default.NearMe, stringResource(R.string.pointer_unlock_air_label), stringResource(R.string.pointer_unlock_air))
            Feature(Icons.Default.Settings, stringResource(R.string.pointer_unlock_click_label), stringResource(R.string.pointer_unlock_click))
        }
        val price = pointer.price
        val priceLine = price?.let { stringResource(R.string.pointer_price_line, it) }
        val teal = MaterialTheme.colorScheme.primary
        when {
            pointer.pending -> Text(
                stringResource(R.string.pointer_payment_pending),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = Muted,
                modifier = Modifier.padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }
            )
            price != null && priceLine != null -> Text(
                // The price stands out in teal wherever the translation puts it
                buildAnnotatedString {
                    val at = priceLine.indexOf(price)
                    if (at < 0) append(priceLine) else {
                        append(priceLine.substring(0, at))
                        withStyle(SpanStyle(color = teal, fontWeight = FontWeight.Bold)) { append(price) }
                        append(priceLine.substring(at + price.length))
                    }
                },
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
                modifier = Modifier.padding(vertical = 4.dp)
            )
            else -> Row(
                Modifier.padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.5.dp, trackColor = SurfaceMid)
                Text(stringResource(R.string.pointer_waiting_for_play), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = Muted)
            }
        }
        PrimaryAction(stringResource(R.string.pointer_buy), actions.onBuy, enabled = price != null && !pointer.pending)
        TextButton(onClick = actions.onRestore, modifier = Modifier.fillMaxWidth().height(44.dp)) {
            Text(stringResource(R.string.pointer_restore), style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            stringResource(R.string.pointer_paid_through_play),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** One thing the unlock gives: an icon tile, a short bold name and what it does. Wraps, never truncates. */
@Composable
private fun Feature(icon: ImageVector, label: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(36.dp).background(SurfaceMid, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(label) }
                append(" ")
                append(text)
            },
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
            modifier = Modifier.padding(top = 7.dp)
        )
    }
}

/**
 * The small muted line under the mode switch while the pointer is on trial: "5 of 7 trial days
 * left", or that today is the last one. Not shown before the first trial day or once bought.
 */
@Composable
internal fun TrialDaysLeft(pointer: PointerUiState, modifier: Modifier = Modifier) {
    val text = if (pointer.daysLeft == 0) stringResource(R.string.pointer_last_trial_day)
    else pluralStringResource(R.plurals.pointer_days_left, pointer.daysLeft, pointer.daysLeft, POINTER_TRIAL_DAYS)
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        color = Muted,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

/** True when [TrialDaysLeft] has something to say. */
internal val PointerUiState.showsDaysLeft: Boolean get() = access == PointerAccess.TRIAL && trialStarted

@Composable
private fun SheetHandle() {
    Box(Modifier.padding(top = 10.dp, bottom = 12.dp).size(36.dp, 4.dp).background(Faint, CircleShape))
}

@Preview(showBackground = true, backgroundColor = 0xFF20252C, widthDp = 390, name = "Trial intro")
@Composable
private fun TrialIntroPreview() {
    AirMouseTVRemoteTheme { Box(Modifier.background(SheetSurface)) { TrialIntroContent(onStartSetup = {}) } }
}

@Preview(showBackground = true, backgroundColor = 0xFF20252C, widthDp = 390, name = "Unlock: trial used up")
@Composable
private fun UnlockPreview() {
    AirMouseTVRemoteTheme {
        Box(Modifier.background(SheetSurface)) {
            UnlockContent(PointerUiState(access = PointerAccess.LOCKED, daysLeft = 0, trialStarted = true, price = "₹329.00"), UnlockActions())
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF20252C, widthDp = 390, name = "Unlock: no price from Play yet")
@Composable
private fun UnlockNoPricePreview() {
    AirMouseTVRemoteTheme {
        Box(Modifier.background(SheetSurface)) {
            UnlockContent(PointerUiState(access = PointerAccess.LOCKED, daysLeft = 0, trialStarted = true), UnlockActions())
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF20252C, widthDp = 390, name = "Unlock: from the menu, during the trial")
@Composable
private fun UnlockInTrialPreview() {
    AirMouseTVRemoteTheme {
        Box(Modifier.background(SheetSurface)) {
            UnlockContent(PointerUiState(access = PointerAccess.TRIAL, daysLeft = 5, trialStarted = true, price = "$3.99"), UnlockActions())
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF161A1F, widthDp = 330, name = "Days left")
@Composable
private fun TrialDaysLeftPreview() {
    AirMouseTVRemoteTheme { TrialDaysLeft(PointerUiState(daysLeft = 5, trialStarted = true), Modifier.fillMaxWidth()) }
}
