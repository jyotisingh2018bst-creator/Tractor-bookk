package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguages
import com.example.ui.L
import com.example.viewmodel.TractorViewModel

@Composable
fun AppLanguageSelector(viewModel: TractorViewModel) {
    val current by viewModel.appLanguage.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(L("App language"), style = MaterialTheme.typography.titleMedium)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(AppLanguages.names[current] ?: "हिंदी")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                AppLanguages.names.forEach { (code,name) ->
                    DropdownMenuItem(text = { Text(name) }, onClick = {
                        viewModel.setAppLanguage(code)
                        expanded = false
                    })
                }
            }
        }
    }
}
