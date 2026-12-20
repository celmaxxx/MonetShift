package dev.celmaxx.monetshift.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.celmaxx.monetshift.Mode
import dev.celmaxx.monetshift.isValidHex

@Composable
fun AppRoot(vm: MainViewModel) {
    val editing = vm.editing
    BackHandler(enabled = editing != null) { vm.editing = null }
    if (editing != null) EditModeScreen(vm, editing) else HomeScreen(vm)
}

@Composable
fun Swatch(hex: String, size: Dp = 36.dp) {
    val c = if (isValidHex(hex)) Color(android.graphics.Color.parseColor("#$hex")) else Color.Gray
    Box(Modifier.size(size).clip(CircleShape).background(c))
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("MonetShift") }) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { vm.startNew() }) { Text("+ new mode") } },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Section("root & system") {
                    val pf = vm.preflight
                    if (pf == null) Text("checking...") else {
                        Text(if (pf.rootOk) "root: OK  ${pf.idLine}" else "root: NOT available",
                            color = if (pf.rootOk) Color.Unspecified else MaterialTheme.colorScheme.error)
                        Text("selinux: ${pf.selinux}  |  android ${pf.androidRelease} (sdk ${pf.sdk})")
                        Text(pf.ksuHint, style = MaterialTheme.typography.bodySmall)
                        pf.problems.forEach { Text("! $it", color = MaterialTheme.colorScheme.error) }
                    }
                    OutlinedButton(onClick = vm::checkRoot) { Text("run pre-flight") }
                }
            }

            item {
                Section("apply options") {
                    var delayText by remember(vm.options.delayMs) { mutableStateOf(vm.options.delayMs.toString()) }
                    OutlinedTextField(
                        value = delayText,
                        onValueChange = { t ->
                            delayText = t.filter(Char::isDigit).take(5)
                            delayText.toLongOrNull()?.let { vm.setOptions(vm.options.copy(delayMs = it)) }
                        },
                        label = { Text("wallpaper -> overlay delay (ms)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    SwitchRow("auto-backup before apply", vm.options.autoBackup) { vm.setOptions(vm.options.copy(autoBackup = it)) }
                    SwitchRow("re-apply overlay once (anti-clobber)", vm.options.reapplyOverlay) { vm.setOptions(vm.options.copy(reapplyOverlay = it)) }
                    SwitchRow("restart SystemUI after apply", vm.options.restartSystemUi) { vm.setOptions(vm.options.copy(restartSystemUi = it)) }
                    if (vm.options.restartSystemUi)
                        Text("warning: kills com.android.systemui; screen flickers, notifications/QS reset.",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    SwitchRow("dry-run (log commands, change nothing)", vm.options.dryRun) { vm.setOptions(vm.options.copy(dryRun = it)) }
                }
            }

            items(vm.modes, key = { it.id }) { m -> ModeCard(vm, m) }

            item {
                Section("rollback") {
                    Button(onClick = vm::restore, enabled = vm.hasBackup && !vm.busy) { Text("restore previous state") }
                    if (!vm.hasBackup) Text("no snapshot yet; one is taken before the first apply.", style = MaterialTheme.typography.bodySmall)
                }
            }

            item {
                Section("external triggers") {
                    var tok by remember(vm.token) { mutableStateOf(vm.token) }
                    OutlinedTextField(
                        value = tok, onValueChange = { tok = it; vm.setToken(it.trim()) },
                        label = { Text("optional token (required as --es token ...)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "am broadcast -n dev.celmaxx.monetshift/.ModeReceiver \\\n  -a dev.celmaxx.monetshift.action.APPLY_MODE --es mode night\n\n" +
                            "am start -n dev.celmaxx.monetshift/.ApplyModeActivity --es mode night\n\n" +
                            "--es mode next | restore    --ez dry true    --el delay_ms 2000",
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            item {
                Section("last log") {
                    Text(vm.log.ifBlank { "(no runs yet)" }, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Section("credits") {
                    val uriHandler = LocalUriHandler.current
                    Text("MonetShift by celmaxx")
                    TextButton(onClick = { uriHandler.openUri("https://github.com/celmaxxx") }) { Text("github.com/celmaxxx") }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
fun ModeCard(vm: MainViewModel, m: Mode) {
    val active = vm.activeId == m.id
    ElevatedCard(
        Modifier.fillMaxWidth(),
        colors = if (active) CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        else CardDefaults.elevatedCardColors(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Swatch(m.seedHex)
                Column(Modifier.weight(1f)) {
                    Text(m.name + if (active) "  (active)" else "", style = MaterialTheme.typography.titleMedium)
                    Text("#${m.seedHex} | ${m.style} | ${m.colorSource} | wp: ${m.target}", style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.apply(m.id) }, enabled = !vm.busy) { Text(if (vm.busy) "working..." else "apply") }
                OutlinedButton(onClick = { vm.apply(m.id, forceDry = true) }, enabled = !vm.busy) { Text("preview") }
                TextButton(onClick = { vm.startEdit(m) }) { Text("edit") }
            }
        }
    }
}
