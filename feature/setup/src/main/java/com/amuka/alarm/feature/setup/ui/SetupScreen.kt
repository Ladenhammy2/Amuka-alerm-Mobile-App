package com.amuka.alarm.feature.setup.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.amuka.alarm.core.data.local.AlarmEventDao
import com.amuka.alarm.core.designsystem.components.PrimaryButton
import com.amuka.alarm.core.designsystem.components.SecondaryButton
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.feature.setup.Diagnostics
import com.amuka.alarm.feature.setup.OemGuide
import com.amuka.alarm.feature.setup.SetupChecklist
import com.amuka.alarm.feature.setup.SetupChecklist.CheckItem
import kotlinx.coroutines.launch

/**
 * Reliability setup (T-0901–0905): per-capability checklist with fix actions,
 * OEM guide for this device, morning diagnostics card, "test alarm in 1
 * minute". [onTestAlarm] is supplied by the app layer (scheduler lives in
 * feature:alarm); [onDone] completes onboarding.
 */
@Composable
fun SetupScreen(
    eventDao: AlarmEventDao,
    onboarding: Boolean,
    onTestAlarm: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf(SetupChecklist.evaluate(context)) }
    var hint by remember { mutableStateOf<Diagnostics.Hint?>(null) }
    var testStatus by remember { mutableStateOf<String?>(null) }

    // Re-evaluate when returning from a system settings deep link.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                items = SetupChecklist.evaluate(context)
                scope.launch { hint = Diagnostics.diagnose(eventDao.recent(10)) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pendingRequest by remember { mutableStateOf<String?>(null) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        items = SetupChecklist.evaluate(context)
        pendingRequest = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            if (onboarding) "Make Amuka unmissable" else "Reliability setup",
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            "Alarms only work if the system lets them. Each row below is a real check — fix what shows red.",
            style = MaterialTheme.typography.bodyMedium,
        )

        hint?.let { h ->
            SectionCard(title = "Diagnostics") {
                Text(
                    when (h) {
                        is Diagnostics.Hint.LateFire ->
                            "Last alarm fired ${h.lateByMs / 1000}s late — battery optimization is the usual cause."
                        Diagnostics.Hint.UnfinishedRun ->
                            "Last alarm ended without a completed mission — check battery + autostart below."
                    },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        SectionCard(title = "Checklist") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.forEach { item ->
                    ChecklistRow(item) {
                        item.fixIntent?.let { context.startActivity(it) }
                        item.runtimePermissions?.let {
                            pendingRequest = item.id
                            permLauncher.launch(it.toTypedArray())
                        }
                    }
                }
            }
        }

        val guide = remember { OemGuide.guideFor(Build.MANUFACTURER, Build.BRAND) }
        SectionCard(title = "This device: ${guide.vendor}") {
            Text(
                "Vendor battery managers kill alarms even with everything above green:",
                style = MaterialTheme.typography.bodyMedium,
            )
            guide.steps.forEach { step -> Text("• $step", style = MaterialTheme.typography.bodyMedium) }
        }

        SectionCard(title = "Self-check") {
            Text("Schedule a real alarm ~1 minute out to prove the chain end-to-end.")
            testStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            SecondaryButton(text = "Test alarm in 1 minute", onClick = {
                onTestAlarm()
                testStatus = "Scheduled — it will ring shortly. Result appears in History."
            })
        }

        if (onboarding) {
            PrimaryButton(text = "Done", onClick = onDone)
        } else {
            TextButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun ChecklistRow(item: CheckItem, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall)
            Text(item.rationale, style = MaterialTheme.typography.bodySmall)
        }
        if (item.ok) {
            Text("OK", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
        } else {
            TextButton(onClick = onFix) { Text("Fix", color = MaterialTheme.colorScheme.error) }
        }
    }
}
