package com.amuka.alarm.feature.missions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.common.LocalizedDigits
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.R
import com.amuka.alarm.feature.missions.math.MathUiState
import java.util.Locale

/** Math mission screen: problem + numeric keypad, submits answers to the mission. */
@Composable
fun MathMissionScreen(ctx: MissionContext, modifier: Modifier = Modifier) {
    val ui by ctx.uiState.collectAsState()
    val state = ui as? MathUiState
    var entry by remember { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val digits = remember(locale) { LocalizedDigits.digitsFor(locale) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state != null) {
            Text(
                stringResource(R.string.math_problem_count, state.index + 1, state.total),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                LocalizedDigits.localize(state.problem.display, digits),
                style = MaterialTheme.typography.displayMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (state.attemptsLeft > 1) {
                    stringResource(R.string.math_tries_left, state.attemptsLeft)
                } else {
                    stringResource(R.string.math_last_try)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (state.attemptsLeft > 1) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            LocalizedDigits.localize(entry.ifBlank { "—" }, digits),
            style = MaterialTheme.typography.displayMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        Keypad(
            digits = digits,
            onDigit = { if (entry.length < 6) entry += it },
            onClear = { entry = "" },
            onSubmit = {
                if (entry.isNotBlank()) {
                    ctx.submit(entry)
                    entry = ""
                }
            },
        )
    }
}

@Composable
private fun Keypad(
    digits: CharArray,
    onDigit: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
) {
    // Keys submit ASCII digits (answer parsing is locale-independent); labels
    // render the locale's own digit set.
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
    rows.forEach { row ->
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            row.forEach { d ->
                OutlinedButton(
                    onClick = { onDigit(d) },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                ) {
                    Text(
                        LocalizedDigits.localize(d, digits),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onClear,
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
        ) { Text("C", style = MaterialTheme.typography.headlineMedium) }
        OutlinedButton(
            onClick = { onDigit("0") },
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
        ) {
            Text(
                LocalizedDigits.localize("0", digits),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        Button(
            onClick = onSubmit,
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
        ) { Text("OK", style = MaterialTheme.typography.headlineMedium) }
    }
}
