package com.unsa.vicscanner

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Buscador por nombre. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text("Buscar por nombre") },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = { ClearButton(value, "Borrar búsqueda") { onChange("") } },
        singleLine = true,
        shape = ButtonShape,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = colors.surfaceVariant,
            unfocusedContainerColor = colors.surfaceVariant,
        ),
    )
}

/** Nombre del PDF nuevo: si se deja vacío se usa el sugerido, que se ve de fondo. */
@Composable
fun NameField(value: String, suggested: String, enabled: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("Nombre del nuevo PDF (opcional)") },
        placeholder = { if (suggested.isNotEmpty()) Text(suggested, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        enabled = enabled,
        leadingIcon = { Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp)) },
        trailingIcon = { ClearButton(value, "Borrar nombre") { onChange("") } },
        modifier = Modifier.fillMaxWidth().testTag("campo_nombre"),
    )
}

/** Contraseña con el botón del ojo. Dos campos pueden compartir [visible]: entonces solo uno lleva el botón. */
@Composable
fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Contraseña",
    help: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    visible: MutableState<Boolean> = remember { mutableStateOf(false) },
    toggle: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = help?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (visible.value) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = if (!toggle) null else ({
            IconButton(onClick = { visible.value = !visible.value }) {
                Icon(
                    if (visible.value) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    if (visible.value) "Ocultar contraseña" else "Mostrar contraseña",
                )
            }
        }),
        modifier = modifier.fillMaxWidth(),
    )
}

/** X para vaciar un campo; solo aparece si hay algo escrito. */
@Composable
fun ClearButton(value: String, label: String, onClear: () -> Unit) {
    if (value.isNotEmpty()) IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, label, Modifier.size(20.dp)) }
}
