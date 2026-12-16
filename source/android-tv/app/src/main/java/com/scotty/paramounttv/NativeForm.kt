package com.scotty.paramounttv

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

data class FormField(val key: String, val label: String, val secret: Boolean = false, val options: List<String> = emptyList(), val initial: String = "")

class NativeForm(val title: String, val description: String, val action: String, val fields: List<FormField>, val submit: String = "Continue", val metadata: Map<String, String> = emptyMap()) {
    val values = mutableStateMapOf<String, String>().apply { fields.forEach { put(it.key, it.initial.ifBlank { it.options.firstOrNull().orEmpty() }) } }
    var busy by mutableStateOf(false)
    var notice by mutableStateOf("")
    fun clearSecrets() { fields.filter { it.secret }.forEach { values[it.key] = "" } }
}
