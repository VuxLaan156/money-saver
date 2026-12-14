package com.example.myapplication.expense.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.debug.DemoFeatureConfig

@Composable
fun DemoSimulatorSection(
    modifier: Modifier = Modifier,
    viewModel: DemoSimulatorViewModel = hiltViewModel(),
) {
    if (!DemoFeatureConfig.IS_DEMO_SIMULATOR_AVAILABLE) return
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chế độ Demo & Trình mô phỏng",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Chạy mẫu thu/chi ngoại tuyến không cần quyền thông báo. Dữ liệu demo tách riêng và không gửi AI.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = uiState.isDemoActive,
                    onCheckedChange = viewModel::toggleDemoMode,
                )
            }

            DemoFeatureConfig.availableSamples.forEach { sample ->
                Button(
                    onClick = { viewModel.emitSample(sample) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(sample.labelVi)
                }
            }

            OutlinedButton(
                onClick = viewModel::resetDemo,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Đặt lại dữ liệu Demo")
            }

            uiState.lastStatusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
