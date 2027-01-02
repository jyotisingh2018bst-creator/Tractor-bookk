package com.example.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.example.data.PhoneNumbers

@Composable
fun CountryPhoneField(value:String,onChange:(String)->Unit,label:String,modifier:Modifier=Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value=PhoneNumbers.display(value),
        onValueChange={ raw -> onChange(if(raw.startsWith("+")) "+"+PhoneNumbers.digits(raw).take(15) else PhoneNumbers.display(raw)) },
        label={Text(label)},singleLine=true,modifier=modifier,
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone)
    )
}
