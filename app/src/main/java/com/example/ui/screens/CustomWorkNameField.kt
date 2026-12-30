package com.example.ui.screens

import com.example.ui.L
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.WorkRates
import com.example.viewmodel.TractorViewModel
import java.util.Locale

/** Enter a new hourly work label or reuse a previously saved custom work name. */
@Composable
fun CustomWorkNameField(
    viewModel: TractorViewModel,
    name: String,
    onNameChange: (String)->Unit,
    isError: Boolean = false
) {
    val entries by viewModel.entries.collectAsState()
    val previousNames=remember(entries) {
        entries.sortedByDescending { it.timestamp }
            .map { it.workType.trim() }
            .filter(WorkRates::validCustomName)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(50)
    }
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value=name,
            onValueChange={ if(it.length<=WorkRates.MAX_CUSTOM_NAME || it.length<name.length) onNameChange(it) },
            label={Text(L("Custom काम का नाम *"))},
            placeholder={Text("जैसे Jutai, Leveling")},
            singleLine=true,
            modifier=Modifier.fillMaxWidth(),
            isError=isError,
            trailingIcon={
                if(previousNames.isNotEmpty()) IconButton(onClick={expanded=true}) {
                    Icon(Icons.Default.ArrowDropDown,contentDescription="पहले के Custom काम चुनें")
                }
            }
        )
        if(previousNames.isNotEmpty()) DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},modifier=Modifier.heightIn(max=280.dp)) {
            previousNames.forEach { work ->
                DropdownMenuItem(text={Text(work)},onClick={onNameChange(work);expanded=false})
            }
        }
    }
}
