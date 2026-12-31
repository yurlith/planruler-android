package com.planruler.designsystem.component

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue

/** The first keystroke replaces the old dimension. A second tap lets the user edit individual digits. */
@Composable
fun MeasurementNumberField(
    value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier, invalid: Boolean = false,
) {
    val focus = LocalFocusManager.current
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (focused) field = TextFieldValue(value, TextRange(0, value.length))
    }
    OutlinedTextField(
        value = field.copy(text = value),
        onValueChange = { next ->
            field = next
            // Let the form validate the exact input, including a pasted sign or unit.
            if (value != next.text) onValue(next.text)
        },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        isError = invalid,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.onFocusChanged { focused = it.isFocused },
    )
}
