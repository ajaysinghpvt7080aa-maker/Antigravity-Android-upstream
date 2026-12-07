package dev.agentic.workspace.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.agentic.core.network.diagnostics.PerformanceDiagnosticsTracker
import java.io.File

@Composable
fun PerformanceDiagnosticsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val frameStats = remember(refreshTick) { PerformanceDiagnosticsTracker.getFrameStats() }
    val maxFrameMs = remember(refreshTick) { PerformanceDiagnosticsTracker.getMaxFrameMs() }
    val events = remember(refreshTick) { PerformanceDiagnosticsTracker.getEventsSnapshot().reversed() }
    var exportedPath by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Performance Diagnostics", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = onBack) { Text("Back") }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                val (total, slow, frozen) = frameStats
                Text("Frame Metrics", style = MaterialTheme.typography.titleMedium)
                Text("Total: $total | Slow (>16ms): $slow | Frozen (>700ms): $frozen | Max: ${maxFrameMs}ms")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { refreshTick++ }) { Text("Refresh") }
            OutlinedButton(onClick = {
                PerformanceDiagnosticsTracker.clear()
                exportedPath = null
                refreshTick++
            }) { Text("Clear") }
            Button(onClick = {
                val report = PerformanceDiagnosticsTracker.buildReportText()
                val dir = context.getExternalFilesDir(null) ?: context.filesDir
                val outFile = File(dir, "antigravity_perf_report_${System.currentTimeMillis()}.txt")
                outFile.writeText(report)
                exportedPath = outFile.absolutePath

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Antigravity Performance Report")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Performance Report"))
            }) { Text("Export") }
        }

        exportedPath?.let { path ->
            Spacer(modifier = Modifier.height(6.dp))
            Text("Saved: $path", style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("Events (${events.size})", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(events) { e ->
                val tag = if (e.isMainThread) "MAIN" else "BG"
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "[$tag:${e.threadName}] [${e.category}] ${e.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${e.durationMs} ms",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}
