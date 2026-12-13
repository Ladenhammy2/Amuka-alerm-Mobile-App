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
import androidx.compose.ui.res.stringResource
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
import com.amuka.alarm.feature.setup.R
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
    val activityContext = LocalContext.current
    val context = activityContext.applicationContext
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
            stringResource(if (onboarding) R.string.setup_title_onboarding else R.string.setup_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            stringResource(R.string.setup_intro),
            style = MaterialTheme.typography.bodyMedium,
        )

        hint?.let { h ->
            SectionCard(title = stringResource(R.string.setup_diagnostics_section)) {
                Text(
                    when (h) {
                        is Diagnostics.Hint.LateFire ->
                            stringResource(R.string.diag_late_fire, h.lateByMs / 1000)
                        Diagnostics.Hint.UnfinishedRun ->
                            stringResource(R.string.diag_unfinished_run)
                    },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        SectionCard(title = stringResource(R.string.checklist_section)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.forEach { item ->
                    ChecklistRow(item) {
                        item.fixIntent?.let { runCatching { activityContext.startActivity(it) } }
                        item.runtimePermissions?.let {
                            pendingRequest = item.id
                            permLauncher.launch(it.toTypedArray())
                        }
                    }
                }
            }
        }

        val guide = remember { OemGuide.guideFor(Build.MANUFACTURER, Build.BRAND) }
        SectionCard(title = stringResource(R.string.oem_section_title, guide.vendor)) {
            Text(
                stringResource(R.string.oem_lead),
                style = MaterialTheme.typography.bodyMedium,
            )
            guide.steps.forEach { step ->
                Text("• ${stringResource(step)}", style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionCard(title = stringResource(R.string.self_check_section)) {
            Text(stringResource(R.string.self_check_lead))
            testStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            SecondaryButton(text = stringResource(R.string.test_alarm_button), onClick = {
                onTestAlarm()
                testStatus = context.getString(R.string.test_alarm_scheduled)
            })
        }

        if (onboarding) {
            PrimaryButton(text = stringResource(R.string.done), onClick = onDone)
        } else {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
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
            Text(
                stringResource(R.string.check_ok),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall,
            )
        } else {
            TextButton(onClick = onFix) {
                Text(stringResource(R.string.check_fix), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
