package com.amuka.alarm.feature.missions.vision.qr

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.local.QrRegistrationEntity
import com.amuka.alarm.core.data.repository.QrSpotRepository
import com.amuka.alarm.core.designsystem.components.PrimaryButton
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.core.designsystem.components.SecondaryButton
import com.amuka.alarm.feature.missions.vision.R
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * QR spot management (T-0703): list registered spots, delete, and register a
 * new one — scan the code, label it, store only SHA-256(salt:payload).
 */
@Composable
fun QrSpotsScreen(db: AmukaDatabase, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { QrSpotRepository(db.qrRegistrationDao()) }
    val controller = remember { QrCameraController(context.applicationContext) }
    val owner = LocalLifecycleOwner.current

    var spots by remember { mutableStateOf<List<QrRegistrationEntity>>(emptyList()) }
    var registering by remember { mutableStateOf(false) }
    var scannedPayload by remember { mutableStateOf<String?>(null) }
    var label by remember { mutableStateOf("") }
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> cameraGranted = granted }

    fun refresh() {
        scope.launch { spots = repo.all() }
    }
    LaunchedEffect(Unit) { refresh() }

    // While registering, the first detected payload freezes into the form.
    LaunchedEffect(registering) {
        if (registering && scannedPayload == null) {
            scannedPayload = controller.scans().first()
        }
    }
    DisposableEffect(Unit) {
        onDispose { controller.unbind() }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.qr_spots_title), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
            }

            if (!cameraGranted) {
                SectionCard(title = stringResource(R.string.camera_perm_section)) {
                    Text(
                        stringResource(R.string.camera_perm_body),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        stringResource(R.string.grant_camera),
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    )
                }
            }

            SectionCard(title = stringResource(R.string.registered_spots)) {
                if (spots.isEmpty()) {
                    Text(
                        stringResource(R.string.no_spots),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                spots.forEach { spot ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(spot.label, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                DateFormat.getDateInstance().format(Date(spot.createdAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { scope.launch { repo.delete(spot.regId); refresh() } },
                        ) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }

            if (!registering) {
                PrimaryButton(
                    text = stringResource(R.string.register_new),
                    enabled = cameraGranted,
                    onClick = {
                        scannedPayload = null
                        label = ""
                        registering = true
                    },
                )
            } else {
                SectionCard(title = stringResource(R.string.scan_qr_section)) {
                    if (scannedPayload == null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(280.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AndroidView(
                                factory = { context ->
                                    PreviewView(context).apply {
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                        controller.bind(owner, surfaceProvider)
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                Modifier
                                    .size(180.dp)
                                    .border(3.dp, Color.White, RoundedCornerShape(16.dp)),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(
                            stringResource(R.string.cancel),
                            onClick = {
                                controller.unbind()
                                registering = false
                            },
                        )
                    } else {
                        Text(
                            stringResource(R.string.code_captured),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it.take(40) },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.spot_name_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        PrimaryButton(
                            text = stringResource(R.string.save_spot),
                            enabled = label.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    repo.register(label.trim(), scannedPayload!!)
                                    controller.unbind()
                                    registering = false
                                    refresh()
                                }
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(
                            stringResource(R.string.rescan),
                            onClick = { scannedPayload = null },
                        )
                    }
                }
            }
        }
    }
}
