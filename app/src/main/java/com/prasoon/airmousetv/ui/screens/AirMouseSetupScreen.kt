package com.prasoon.airmousetv.ui.screens

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.prasoon.airmousetv.airmouse.model.AirMouseSetupStep
import com.prasoon.airmousetv.airmouse.model.AirMouseUiState
import com.prasoon.airmousetv.airmouse.model.NearbyDevice
import com.prasoon.airmousetv.airmouse.model.PointerLinkState
import com.prasoon.airmousetv.airmouse.model.TvSearch
import com.prasoon.airmousetv.data.model.KeyAction
import com.prasoon.airmousetv.data.model.TvKey
import com.prasoon.airmousetv.presentation.RemoteViewModel
import com.prasoon.airmousetv.ui.theme.AirMouseTVRemoteTheme
import com.prasoon.airmousetv.ui.theme.Amber
import com.prasoon.airmousetv.ui.theme.PadSurface
import com.prasoon.airmousetv.R
import androidx.compose.ui.res.stringResource

/**
 * How long the phone asks to stay visible to the TV, in seconds. Two minutes is Android's own
 * default and enough to walk through the TV's settings; the user can ask again if it runs out.
 */
private const val VISIBLE_FOR_S = 120

/** The permissions the air mouse needs on Android 12 and later, where Bluetooth is asked for at runtime. */
@RequiresApi(Build.VERSION_CODES.S)
private val BLUETOOTH_PERMISSIONS = arrayOf(
    Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE
)

/** True if the app may use Bluetooth. Before Android 12 the permission comes with the install. */
internal fun Context.hasBluetoothPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    BLUETOOTH_PERMISSIONS.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

/** What came of asking for the Bluetooth permission: nothing yet, a refusal, or a refusal Android won't ask about again. */
internal enum class BluetoothRefusal { NONE, REFUSED, FOR_GOOD }

/** Set once the Bluetooth permission has been refused, so a later silent refusal can be told to mean "for good". */
private const val PREF_BLUETOOTH_REFUSED = "bluetooth_refused"

/** Starts a Bluetooth permission request with `request()`; [refusal] says how the last one ended. */
internal class BluetoothPermissionRequest(val refusal: BluetoothRefusal, private val start: () -> Unit) {
    operator fun invoke() = start()
}

/**
 * Asks for the Bluetooth permission if it is still needed, then runs [onGranted]. A refusal is kept
 * in [BluetoothPermissionRequest.refusal] for the screen to show: the remote works without it. Once
 * Android won't show its dialog again, the request opens the app's settings instead, as the mic does.
 */
@Composable
internal fun rememberBluetoothPermissionRequest(onGranted: () -> Unit): BluetoothPermissionRequest {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("remote_ui", Context.MODE_PRIVATE) }
    var refusal by rememberSaveable { mutableStateOf(BluetoothRefusal.NONE) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) {
            refusal = BluetoothRefusal.NONE
            onGranted()
        } else {
            // Android stops showing its dialog after a second refusal and then reports no rationale.
            // A dialog closed without an answer also reports none, which is why an earlier refusal must be on record
            val activity = context.findActivity()
            val wouldAskAgain = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activity != null &&
                BLUETOOTH_PERMISSIONS.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
            refusal = if (prefs.getBoolean(PREF_BLUETOOTH_REFUSED, false) && !wouldAskAgain) BluetoothRefusal.FOR_GOOD else BluetoothRefusal.REFUSED
            prefs.edit { putBoolean(PREF_BLUETOOTH_REFUSED, true) }
        }
    }
    return BluetoothPermissionRequest(refusal) {
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.hasBluetoothPermission() -> {
                refusal = BluetoothRefusal.NONE
                onGranted()
            }
            refusal == BluetoothRefusal.FOR_GOOD -> context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            else -> launcher.launch(BLUETOOTH_PERMISSIONS)
        }
    }
}

/** Returns a function that shows Android's own "turn on Bluetooth?" prompt. Needs the Bluetooth permission. */
@Composable
internal fun rememberBluetoothEnableRequest(): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    return { launcher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
}

/**
 * The one-time setup that pairs the TV with the phone as a Bluetooth mouse. The pairing itself is
 * the system's (the TV's Bluetooth settings, and Android's pairing dialog on the phone), so these
 * screens only say what to do next and move on by themselves when the TV has connected.
 */
@Composable
internal fun AirMouseSetupScreen(
    viewModel: RemoteViewModel,
    airMouse: AirMouseUiState,
    tvName: String,
    onKey: (TvKey, KeyAction) -> Unit,
    onDiagnostics: () -> Unit
) {
    val step = airMouse.setup ?: return
    BackHandler(onBack = viewModel::backInAirMouseSetup)

    val begin = rememberBluetoothPermissionRequest(onGranted = viewModel::beginAirMouseSetup)
    val turnOnBluetooth = rememberBluetoothEnableRequest()
    val makeVisible = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        // Android answers with how long the phone stays visible, or "cancelled" if the user said no
        if (result.resultCode != Activity.RESULT_CANCELED) viewModel.awaitTvPairing()
    }
    val askToBeVisible = {
        makeVisible.launch(
            Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, VISIBLE_FOR_S)
        )
    }

    // Bluetooth turns out to be off once the setup starts: ask once, and leave a button for a second try
    var askedToTurnOn by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(airMouse.link) {
        if (airMouse.link == PointerLinkState.BLUETOOTH_OFF && !askedToTurnOn) {
            askedToTurnOn = true
            turnOnBluetooth()
        }
    }

    AirMouseSetupContent(
        step = step,
        link = airMouse.link,
        phoneName = airMouse.phoneName,
        search = airMouse.search,
        tvName = tvName,
        needsPermission = !LocalContext.current.hasBluetoothPermission(),
        refusal = begin.refusal,
        onKey = onKey,
        onBegin = { begin() },
        onTurnOnBluetooth = turnOnBluetooth,
        onTvSearching = askToBeVisible,
        onPair = viewModel::pairAirMouseWith,
        onRetrySearch = viewModel::retryAirMouseSearch,
        onBack = viewModel::backInAirMouseSetup,
        onClose = viewModel::closeAirMouseSetup,
        onDone = viewModel::finishAirMouseSetup,
        onDiagnostics = onDiagnostics
    )
}

@Composable
private fun AirMouseSetupContent(
    step: AirMouseSetupStep,
    link: PointerLinkState,
    phoneName: String?,
    search: TvSearch,
    tvName: String,
    needsPermission: Boolean,
    refusal: BluetoothRefusal,
    onKey: (TvKey, KeyAction) -> Unit,
    onBegin: () -> Unit,
    onTurnOnBluetooth: () -> Unit,
    onTvSearching: () -> Unit,
    onPair: (address: String) -> Unit,
    onRetrySearch: () -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit,
    onDiagnostics: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
    ) {
        when (step) {
            AirMouseSetupStep.INTRO -> Intro(link, needsPermission, refusal, onBegin, onTurnOnBluetooth, onClose)
            AirMouseSetupStep.ON_TV, AirMouseSetupStep.WAITING -> {
                val pairingWith = search.pairingWith
                when {
                    // Whatever step the user is on: a pairing the phone has started is what to say something about.
                    // (In a measured run the screen kept saying "pick the phone in the TV's list" through it)
                    pairingWith != null -> Pairing(pairingWith, onKey, onBack, onDiagnostics)
                    step == AirMouseSetupStep.WAITING -> Waiting(phoneName, onKey, onTvSearching, onBack, onDiagnostics)
                    search.possible -> FindTv(tvName, search.candidates, search.over, onKey, onPair, onRetrySearch, onTvSearching, onBack, onDiagnostics)
                    // The phone can't look for the TV (before Android 12), so the TV looks for the phone
                    else -> OnTv(onKey, onTvSearching, onBack, onDiagnostics)
                }
            }
            AirMouseSetupStep.DONE -> Done(tvName, onDone)
            AirMouseSetupStep.UNSUPPORTED -> Unsupported(blocked = link == PointerLinkState.BLOCKED, onClose, onDiagnostics)
        }
    }
}

/** The top row of a setup screen: a way out on the left, and the progress bars once the steps have begun. */
@Composable
private fun TopRow(icon: ImageVector, description: String, onClick: () -> Unit, stepsDone: Int?, onDiagnostics: (() -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().height(48.dp)) {
        // Pulled left so the icon, not its touch area, lines up with the text below
        IconButton(onClick = onClick, modifier = Modifier.offset(x = (-12).dp).size(48.dp)) {
            Icon(icon, contentDescription = description)
        }
        if (stepsDone != null) StepBars(stepsDone, Modifier.align(Alignment.Center))
        // For a setup that gets stuck: the user can share what the Bluetooth link did without leaving it
        if (onDiagnostics != null) {
            TextButton(onClick = onDiagnostics, modifier = Modifier.align(Alignment.CenterEnd).offset(x = 12.dp)) {
                Text(stringResource(R.string.setup_send_log), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StepBars(done: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.setup_step_of, done)
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(3) { index ->
            val color = if (index < done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
            Box(Modifier.size(24.dp, 4.dp).background(color, CircleShape))
        }
    }
}

/** The part of a setup screen above its buttons; scrolls if large text makes it taller than the screen. */
@Composable
private fun ColumnScope.Body(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), content = content)
}

@Composable
private fun StepCaption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun Headline(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold), modifier = modifier)
}

@Composable
private fun Explanation(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

/** Where "Add accessory" sits in the TV's settings, as a numbered card. */
@Composable
private fun AddAccessoryPath(modifier: Modifier = Modifier) = NumberedCard(
    listOf(stringResource(R.string.setup_tv_settings), stringResource(R.string.setup_tv_remotes), stringResource(R.string.setup_tv_add_accessory)),
    modifier
)

/** A card of short numbered lines. */
@Composable
private fun NumberedCard(lines: List<String>, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PadSurface)
            .border(1.dp, MaterialTheme.colorScheme.surfaceVariant, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        lines.forEachIndexed { index, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${index + 1}", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                Text(line, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp))
            }
        }
    }
}

@Composable
private fun ColumnScope.Intro(
    link: PointerLinkState,
    needsPermission: Boolean,
    refusal: BluetoothRefusal,
    onBegin: () -> Unit,
    onTurnOnBluetooth: () -> Unit,
    onClose: () -> Unit
) {
    TopRow(Icons.Default.Close, stringResource(R.string.close), onClose, stepsDone = null)
    Body {
        PointAtTvDrawing(Modifier.padding(top = 12.dp).fillMaxWidth().height(150.dp))
        Headline(stringResource(R.string.setup_intro_title), Modifier.padding(top = 20.dp))
        Explanation(stringResource(R.string.setup_intro_body), Modifier.padding(top = 10.dp))
        Column(Modifier.padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            IntroPoint(Icons.Default.Bluetooth, stringResource(R.string.setup_intro_bluetooth))
            IntroPoint(Icons.Default.Schedule, stringResource(R.string.setup_intro_time))
            IntroPoint(Icons.Default.SettingsRemote, stringResource(R.string.setup_intro_keys))
        }
    }
    when (link) {
        // The setup has started and Android hasn't yet said whether this phone can be a mouse
        PointerLinkState.CONNECTING -> Row(
            Modifier.fillMaxWidth().height(56.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
            Text(stringResource(R.string.setup_checking_phone), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PointerLinkState.BLUETOOTH_OFF -> {
            SetupNote(stringResource(R.string.setup_bluetooth_off))
            PrimaryAction(stringResource(R.string.turn_on_bluetooth), onTurnOnBluetooth)
        }
        // A refusal stays on screen until it is answered, with the main button the way to answer it
        else -> when {
            !needsPermission || refusal == BluetoothRefusal.NONE -> {
                if (needsPermission) SetupNote(stringResource(R.string.setup_bluetooth_ask))
                PrimaryAction(stringResource(R.string.set_up_air_mouse), onBegin)
            }
            refusal == BluetoothRefusal.REFUSED -> {
                PermissionRefusedCard(stringResource(R.string.setup_permission_refused))
                PrimaryAction(stringResource(R.string.pad_allow), onBegin)
            }
            else -> {
                PermissionRefusedCard(stringResource(R.string.setup_permission_off))
                PrimaryAction(stringResource(R.string.setup_open_settings), onBegin)
            }
        }
    }
    TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(48.dp)) {
        Text(stringResource(R.string.not_now), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The Nearby devices permission was refused: says what that costs, above the button that asks again. */
@Composable
private fun PermissionRefusedCard(text: String) {
    NoticeCard(Modifier.padding(bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Amber, modifier = Modifier.padding(top = 2.dp).size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SetupNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
    )
}

@Composable
private fun IntroPoint(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp))
    }
}

/** The D-pad's size inside the setup: big enough to hit without looking, small enough to leave the instructions on screen. */
private val SETUP_DPAD_SIZE = 190.dp

/**
 * The few remote keys it takes to walk through the TV's settings, on the setup screens that ask
 * for exactly that. Without them the user would have to leave the setup, or pick up the TV's own
 * remote, to follow the steps the screen is showing.
 */
@Composable
private fun SetupRemote(onKey: (TvKey, KeyAction) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LabeledKey(stringResource(R.string.setup_key_back), enabled = true, onClick = null, key = TvKey.BACK, onKey = onKey) {
            KeyIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.setup_back_on_tv))
        }
        DPad(onKey, enabled = true, size = SETUP_DPAD_SIZE)
        LabeledKey(stringResource(R.string.setup_key_home), enabled = true, onClick = null, key = TvKey.HOME, onKey = onKey) {
            KeyIcon(Icons.Default.Home, stringResource(R.string.setup_home_on_tv))
        }
    }
}

@Composable
private fun ColumnScope.FindTv(
    tvName: String,
    candidates: List<NearbyDevice>,
    searchOver: Boolean,
    onKey: (TvKey, KeyAction) -> Unit,
    onPair: (address: String) -> Unit,
    onRetry: () -> Unit,
    onLetTvFindPhone: () -> Unit,
    onBack: () -> Unit,
    onDiagnostics: () -> Unit
) {
    TopRow(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack, stepsDone = 1, onDiagnostics = onDiagnostics)
    Body {
        Spacer(Modifier.height(28.dp))
        StepCaption(stringResource(R.string.setup_step1_find))
        Headline(if (searchOver && candidates.isEmpty()) stringResource(R.string.setup_not_found, tvName) else stringResource(R.string.setup_looking, tvName), Modifier.padding(top = 6.dp))
        if (candidates.isEmpty() && searchOver) {
            // A TV that has been on for hours can stop answering Bluetooth scans; measured on a Hisense Android TV 9,
            // where a restart brought it back at once. So the likeliest fix goes first
            Explanation(
                stringResource(R.string.setup_tv_silent),
                Modifier.padding(top = 10.dp)
            )
            AddAccessoryPath(Modifier.padding(top = 16.dp))
        } else if (candidates.isEmpty()) {
            Explanation(
                stringResource(R.string.setup_not_found_yet),
                Modifier.padding(top = 10.dp)
            )
            AddAccessoryPath(Modifier.padding(top = 16.dp))
        } else {
            // Found, but under a name the app can't match to the connected TV, so the user says which it is
            Explanation(stringResource(R.string.setup_is_this_your_tv), Modifier.padding(top = 10.dp))
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                candidates.forEach { device ->
                    SecondaryAction(stringResource(R.string.setup_pair_with, device.name ?: device.address), { onPair(device.address) })
                }
            }
        }
        SetupRemote(onKey, Modifier.padding(top = 20.dp))
    }
    if (searchOver) {
        PrimaryAction(stringResource(R.string.setup_search_again), onRetry)
    } else {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.5.dp)
            Text(stringResource(R.string.setup_searching), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    // The older way round, for a TV the phone can't find: the TV looks for the phone
    TextButton(onClick = onLetTvFindPhone, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Text(stringResource(R.string.setup_reverse), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Shown while a pairing the phone started is waiting to be accepted. Both sides ask: the TV with a
 * screen of its own, which the keys here can answer, and the phone with a dialog or, when Android
 * decides so, only a notification.
 */
@Composable
private fun ColumnScope.Pairing(deviceName: String, onKey: (TvKey, KeyAction) -> Unit, onBack: () -> Unit, onDiagnostics: () -> Unit) {
    TopRow(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack, stepsDone = 2, onDiagnostics = onDiagnostics)
    Body {
        Spacer(Modifier.height(28.dp))
        StepCaption(stringResource(R.string.setup_step2_accept))
        Headline(stringResource(R.string.setup_pairing_with, deviceName), Modifier.padding(top = 6.dp))
        NumberedCard(
            listOf(
                stringResource(R.string.setup_accept_on_tv),
                stringResource(R.string.setup_accept_on_phone)
            ),
            Modifier.padding(top = 16.dp)
        )
        SetupRemote(onKey, Modifier.padding(top = 20.dp))
    }
    Row(
        Modifier.fillMaxWidth().height(56.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.5.dp)
        Text(stringResource(R.string.setup_waiting_both), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ColumnScope.OnTv(onKey: (TvKey, KeyAction) -> Unit, onTvSearching: () -> Unit, onBack: () -> Unit, onDiagnostics: () -> Unit) {
    TopRow(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack, stepsDone = 1, onDiagnostics = onDiagnostics)
    Body {
        Spacer(Modifier.height(28.dp))
        StepCaption(stringResource(R.string.setup_step1_on_tv))
        Headline(stringResource(R.string.setup_open_add_accessory), Modifier.padding(top = 6.dp))
        AddAccessoryPath(Modifier.padding(top = 16.dp))
        Explanation(stringResource(R.string.setup_names_vary), Modifier.padding(top = 12.dp))
        SetupRemote(onKey, Modifier.padding(top = 20.dp))
    }
    SetupNote(stringResource(R.string.setup_visible_ask))
    PrimaryAction(stringResource(R.string.setup_tv_is_searching), onTvSearching)
}

@Composable
private fun ColumnScope.Waiting(phoneName: String?, onKey: (TvKey, KeyAction) -> Unit, onMakeVisibleAgain: () -> Unit, onBack: () -> Unit, onDiagnostics: () -> Unit) {
    // The TV lists the phone under its Bluetooth name, which the user may never have seen
    val name = phoneName?.takeIf { it.isNotBlank() }
    TopRow(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack, stepsDone = 2, onDiagnostics = onDiagnostics)
    Body {
        Spacer(Modifier.height(28.dp))
        StepCaption(stringResource(R.string.setup_step2_on_tv))
        Headline(if (name != null) stringResource(R.string.setup_pick_name, name) else stringResource(R.string.setup_pick_phone), Modifier.padding(top = 6.dp))
        Explanation(
            stringResource(R.string.setup_check_code),
            Modifier.padding(top = 10.dp)
        )
        SetupRemote(onKey, Modifier.padding(top = 20.dp))
    }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.5.dp)
        Text(stringResource(R.string.setup_waiting_tv), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SecondaryAction(stringResource(R.string.setup_visible_again), onMakeVisibleAgain)
}

@Composable
private fun ColumnScope.Done(tvName: String, onDone: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) { StepBars(3) }
    Body {
        Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val teal = MaterialTheme.colorScheme.primary
            Box(Modifier.size(150.dp).background(teal.copy(alpha = 0.08f), CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(110.dp).background(teal.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(80.dp).background(teal, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(42.dp))
                    }
                }
            }
            Headline(stringResource(R.string.setup_ready), Modifier.padding(top = 24.dp))
            Explanation(stringResource(R.string.setup_linked_to, tvName), Modifier.padding(top = 6.dp))
        }
        NumberedCard(
            listOf(stringResource(R.string.setup_tip_hold), stringResource(R.string.setup_tip_point), stringResource(R.string.setup_tip_lift)),
            Modifier.padding(top = 32.dp)
        )
    }
    PrimaryAction(stringResource(R.string.setup_try_it), onDone)
}

@Composable
private fun ColumnScope.Unsupported(blocked: Boolean, onClose: () -> Unit, onDiagnostics: () -> Unit) {
    TopRow(Icons.Default.Close, stringResource(R.string.close), onClose, stepsDone = null)
    Body {
        Headline(
            if (blocked) stringResource(R.string.setup_blocked_title) else stringResource(R.string.setup_unsupported_title),
            Modifier.padding(top = 24.dp)
        )
        Explanation(
            if (blocked) {
                stringResource(R.string.setup_blocked_body)
            } else {
                stringResource(R.string.setup_unsupported_body)
            },
            Modifier.padding(top = 10.dp)
        )
    }
    PrimaryAction(stringResource(R.string.setup_back_to_remote), onClose)
    SecondaryAction(stringResource(R.string.setup_copy_diagnostics), onDiagnostics, Modifier.padding(top = 10.dp))
}

@Composable
private fun SetupPreview(
    step: AirMouseSetupStep,
    link: PointerLinkState = PointerLinkState.IDLE,
    search: TvSearch = TvSearch(),
    refusal: BluetoothRefusal = BluetoothRefusal.NONE
) {
    AirMouseTVRemoteTheme {
        AirMouseSetupContent(step, link, "Pixel 8", search, "Living Room TV", needsPermission = true, refusal, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: intro")
@Composable
private fun SetupIntroPreview() = SetupPreview(AirMouseSetupStep.INTRO)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: Nearby devices refused")
@Composable
private fun SetupRefusedPreview() = SetupPreview(AirMouseSetupStep.INTRO, refusal = BluetoothRefusal.REFUSED)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: Nearby devices refused for good")
@Composable
private fun SetupRefusedForGoodPreview() = SetupPreview(AirMouseSetupStep.INTRO, refusal = BluetoothRefusal.FOR_GOOD)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: checking the phone")
@Composable
private fun SetupCheckingPreview() = SetupPreview(AirMouseSetupStep.INTRO, PointerLinkState.CONNECTING)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: 1 on the TV")
@Composable
private fun SetupOnTvPreview() = SetupPreview(AirMouseSetupStep.ON_TV, PointerLinkState.NEEDS_PAIRING)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: 2 waiting for the TV")
@Composable
private fun SetupWaitingPreview() = SetupPreview(AirMouseSetupStep.WAITING, PointerLinkState.NEEDS_PAIRING)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: ready")
@Composable
private fun SetupDonePreview() = SetupPreview(AirMouseSetupStep.DONE, PointerLinkState.READY)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: phone not supported")
@Composable
private fun SetupUnsupportedPreview() = SetupPreview(AirMouseSetupStep.UNSUPPORTED, PointerLinkState.UNSUPPORTED)

@Preview(showBackground = true, widthDp = 320, heightDp = 568, name = "Setup: small screen")
@Composable
private fun SetupSmallScreenPreview() = SetupPreview(AirMouseSetupStep.ON_TV, PointerLinkState.NEEDS_PAIRING)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: 1 looking for the TV")
@Composable
private fun SetupFindTvPreview() = SetupPreview(AirMouseSetupStep.ON_TV, PointerLinkState.NEEDS_PAIRING, TvSearch(possible = true))

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: 1 search over, TV not answering")
@Composable
private fun SetupSearchOverPreview() = SetupPreview(
    AirMouseSetupStep.ON_TV, PointerLinkState.NEEDS_PAIRING, TvSearch(possible = true, over = true)
)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: 1 which one is the TV")
@Composable
private fun SetupPickTvPreview() = SetupPreview(
    AirMouseSetupStep.ON_TV, PointerLinkState.NEEDS_PAIRING,
    TvSearch(possible = true, candidates = listOf(NearbyDevice("00:11:22:33:44:55", "Bedroom TV", looksLikeTv = true)))
)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: 2 accept the pairing, after tapping The TV is searching")
@Composable
private fun SetupPairingWhileWaitingPreview() = SetupPreview(
    AirMouseSetupStep.WAITING, PointerLinkState.NEEDS_PAIRING, TvSearch(possible = true, pairingWith = "Living Room TV")
)

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Setup: 2 accept the pairing")
@Composable
private fun SetupPairingPreview() = SetupPreview(
    AirMouseSetupStep.ON_TV, PointerLinkState.NEEDS_PAIRING, TvSearch(possible = true, pairingWith = "Living Room TV")
)
