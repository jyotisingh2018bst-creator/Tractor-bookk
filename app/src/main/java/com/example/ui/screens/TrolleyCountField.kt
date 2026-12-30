package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.WorkRates

/** Whole trolley quantities only, with direct entry and convenient +/- controls. */
@Composable
fun TrolleyCountField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val count = value.toIntOrNull()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton(onClick = { onChange(((count ?: 2)-1).coerceAtLeast(1).toString()) },enabled=(count ?: 1)>1) {
            Icon(Icons.Default.Remove,"Decrease trolley count")
        }
        OutlinedTextField(
            value = value,
            onValueChange = { input -> if (input.length <= 6 && input.all { it in '0'..'9' }) onChange(input) },
            modifier = Modifier.weight(1f),
            label = { Text("Trolley count") },
            singleLine = true,
            isError = count?.let(WorkRates::validCount) != true,
            keyboardOptions = KeyboardOptions(keyboardType=KeyboardType.Number)
        )
        OutlinedIconButton(onClick = { onChange(((count ?: 0)+1).coerceIn(1,WorkRates.MAX_TROLLEY_COUNT).toString()) },enabled=(count ?: 0)<WorkRates.MAX_TROLLEY_COUNT) {
            Icon(Icons.Default.Add,"Increase trolley count")
        }
    }
}
