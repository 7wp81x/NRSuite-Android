package com.swp81x.nrsuite.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swp81x.nrsuite.MainViewModel

/** Compact phone-only UI. ESP BadUSB/PIN screens and their device selectors remain separate. */
@Composable fun NativeUsbHidScreen(viewModel:MainViewModel,pinMode:Boolean=false) {
    var script by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("0000") }
    var last by remember { mutableStateOf("0000") }
    var error by remember { mutableStateOf<String?>(null) }
    val running by viewModel.phoneUsbRunning.collectAsState()
    DisposableEffect(Unit) { onDispose { viewModel.stopPhoneUsbScript() } }
    Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(if(pinMode) "Supervised USB PIN input" else "Phone USB keyboard",style=MaterialTheme.typography.titleLarge)
        Text("Uses an already configured NetHunter boot-keyboard endpoint at /dev/hidg0. It leaves the USB configuration unchanged. Keep the app open.")
        if(pinMode) {
            Text("Enter a same-width PIN range of at most five values. Each value is followed by Enter and a one-second pause. Check the host yourself before another run.")
            OutlinedTextField(value=first,onValueChange={ first=it.filter(Char::isDigit).take(8) },label={ Text("First PIN") },enabled=!running)
            OutlinedTextField(value=last,onValueChange={ last=it.filter(Char::isDigit).take(8) },label={ Text("Last PIN") },enabled=!running)
        } else {
            Text("US keyboard layout. Supports STRING, STRINGLN, key chords, DELAY, DEFAULT_DELAY, REM and bounded REPEAT. Each run is limited to 7.5 seconds.")
            OutlinedTextField(value=script,onValueChange={ script=it.take(4096) },label={ Text("DuckyScript") },enabled=!running,modifier=Modifier.fillMaxWidth().weight(1f))
        }
        error?.let { Text(it,color=MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Button(enabled=!running,onClick={
                runCatching {
                    val payload=if(pinMode) {
                        require(first.length in 4..8 && first.length==last.length) { "Choose PINs with the same width, 4-8 digits" }
                        val start=first.toLong();val end=last.toLong()
                        require(end>=start && end-start<5) { "Use a range of at most five values" }
                        (start..end).joinToString("\n") { "STRING ${it.toString().padStart(first.length,'0')}\nENTER\nDELAY 1000" }
                    } else script
                    com.swp81x.nrsuite.core.hardware.NativeHidScript.parse(payload)
                    error=null;viewModel.runPhoneUsbScript(payload)
                }.onFailure { error=it.message }
            }) { Text("Run") }
            OutlinedButton(enabled=running,onClick=viewModel::stopPhoneUsbScript) { Text("Stop and release keys") }
        }
    }
}
