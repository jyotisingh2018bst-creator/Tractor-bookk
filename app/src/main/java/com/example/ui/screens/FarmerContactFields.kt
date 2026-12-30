package com.example.ui.screens

import com.example.ui.L
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.FarmerDirectory
import com.example.viewmodel.TractorViewModel

/** Shared by manual add, existing farmer's khata, and timer/trolley save. */
@Composable
fun FarmerContactFields(
    viewModel: TractorViewModel,
    name: String,
    village: String,
    mobile: String,
    onChange: (String, String, String) -> Unit,
    fixedFarmer: Boolean = false,
    allowSuggestions: Boolean = true,
    nameError: Boolean = false
) {
    val entries by viewModel.entries.collectAsState()
    val directory = remember(entries) { FarmerDirectory.fromEntries(entries) }
    val suggestions = remember(directory, name) { FarmerDirectory.suggestions(directory,name) }
    var dismissedName by rememberSaveable { mutableStateOf<String?>(null) }
    var chosenExisting by rememberSaveable { mutableStateOf(false) }

    if (fixedFarmer) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.medium
        ) {
            Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Default.Person,null,tint=MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(name,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(village.ifBlank { "गाँव दर्ज नहीं है" },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Icon(Icons.Default.Check,contentDescription="Selected farmer")
            }
        }
    } else {
        OutlinedTextField(
            value=name,
            onValueChange={ newName ->
                if (newName != name) {
                    // Avoid carrying a selected farmer's phone/address into a different farmer.
                    onChange(newName, if(chosenExisting) "" else village, if(chosenExisting) "" else mobile)
                    chosenExisting=false
                    dismissedName=null
                }
            },
            label={Text(L("Kisan Name *"))},
            leadingIcon={Icon(Icons.Default.Person,null)},
            isError=nameError,
            singleLine=true,
            modifier=Modifier.fillMaxWidth()
        )
        if (allowSuggestions && name.isNotBlank() && dismissedName != name && suggestions.isNotEmpty()) {
            Surface(modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.padding(vertical=4.dp)) {
                    Text(L("पुराने किसान • चुनकर विवरण भरें"),style=MaterialTheme.typography.labelMedium,modifier=Modifier.padding(horizontal=12.dp,vertical=6.dp))
                    suggestions.forEachIndexed { index, contact ->
                        if(index>0) HorizontalDivider(Modifier.padding(horizontal=12.dp))
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                onChange(contact.name,contact.village,contact.mobile)
                                dismissedName=contact.name
                                chosenExisting=true
                            }.padding(horizontal=12.dp,vertical=11.dp),
                            verticalAlignment=Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(contact.name,fontWeight=FontWeight.SemiBold)
                                Text(
                                    listOf(contact.village.ifBlank{"गाँव दर्ज नहीं"},contact.mobile.ifBlank{"नंबर दर्ज नहीं"}).joinToString(" • "),
                                    style=MaterialTheme.typography.bodySmall
                                )
                            }
                            Icon(Icons.Default.ChevronRight,null)
                        }
                    }
                    TextButton(onClick={ dismissedName=name; chosenExisting=false }) {
                        Icon(Icons.Default.PersonAdd,null,Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(L("नया किसान / खुद भरें"))
                    }
                }
            }
        } else if (allowSuggestions && chosenExisting) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(L("पुराना किसान चुना गया"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary,modifier=Modifier.weight(1f))
                TextButton(onClick={
                    onChange(name,"","")
                    chosenExisting=false; dismissedName=name
                }) { Text(L("नया किसान")) }
            }
        }
        OutlinedTextField(value=village,onValueChange={onChange(name,it,mobile)},label={Text(L("Village / Gaon"))},singleLine=true,modifier=Modifier.fillMaxWidth())
    }
    OutlinedTextField(
        value=mobile,onValueChange={onChange(name,village,it)},label={Text(L("Mobile Number"))},
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true,modifier=Modifier.fillMaxWidth()
    )
}
