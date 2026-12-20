package dev.celmaxx.monetshift.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.celmaxx.monetshift.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditModeScreen(vm: MainViewModel, m: Mode) {
    var error by remember { mutableStateOf<String?>(null) }
    val pickHome = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) vm.importImage(u, "home") }
    val pickLock = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) vm.importImage(u, "lock") }
    val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    Scaffold(topBar = { TopAppBar(title = { Text(if (m.name.isBlank()) "new mode" else m.name) }) }) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(m.name, { vm.editing = m.copy(name = it) }, label = { Text("name") },
                singleLine = true, modifier = Modifier.fillMaxWidth())

            Section("wallpaper") {
                Text("apply to")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WallpaperTarget.values().forEach { t ->
                        FilterChip(m.target == t, { vm.editing = m.copy(target = t) }, label = { Text(t.name) })
                    }
                }
                OutlinedButton(onClick = { pickHome.launch(req) }) { Text("pick home image") }
                Text(m.homePath?.substringAfterLast('/') ?: "no home image", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { pickLock.launch(req) }) { Text("pick separate lock image (optional)") }
                Text(m.lockPath?.substringAfterLast('/') ?: "lock uses home image", style = MaterialTheme.typography.bodySmall)
            }

            Section("material you") {
                Text("colour source")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ColorSource.values().forEach { s ->
                        FilterChip(m.colorSource == s, { vm.editing = m.copy(colorSource = s) },
                            label = { Text(if (s == ColorSource.WALLPAPER) "extract from wallpaper" else "forced preset") })
                    }
                }
                if (m.colorSource == ColorSource.PRESET) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Swatch(m.seedHex, 56.dp)
                        OutlinedTextField(
                            m.seedHex,
                            { vm.editing = m.copy(seedHex = it.filter { c -> c.isLetterOrDigit() }.take(6).uppercase()) },
                            label = { Text("seed RRGGBB") }, prefix = { Text("#") }, singleLine = true,
                            isError = !isValidHex(m.seedHex),
                        )
                    }
                }
                Text("theme style")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeStyle.values().forEach { s ->
                        FilterChip(m.style == s, { vm.editing = m.copy(style = s) }, label = { Text(s.name) })
                    }
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { error = vm.saveEditing() }) { Text("save") }
                OutlinedButton(onClick = { vm.editing = null }) { Text("cancel") }
                if (m.id != "default" && vm.modes.any { it.id == m.id })
                    TextButton(onClick = { vm.deleteEditing() }) { Text("delete") }
            }
            Spacer(Modifier.height(48.dp))
        }
    }
}
