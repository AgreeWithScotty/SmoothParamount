package com.scotty.paramounttv

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ReportActions(model: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-ndjson")) { uri ->
        if (uri == null) model.browse.playbackEvent("report_export", "canceled")
        else scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "w")!!.use { output -> output.write(model.browse.diagnostics().toByteArray()) }
                }
                model.status = "Diagnostic report saved"
                model.browse.playbackEvent("report_export", "success")
            } catch (error: Exception) {
                model.status = "Could not save the report"
                model.browse.playbackEvent("report_export", error.javaClass.simpleName)
            }
        }
    }
    LaunchedEffect(model.reportAction) {
        val action = model.reportAction
        if (action.isBlank()) return@LaunchedEffect
        try {
            if (action == "save") {
                val picker = Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/x-ndjson").addCategory(Intent.CATEGORY_OPENABLE)
                val handler = context.packageManager.resolveActivity(picker, 0)?.activityInfo
                val usablePicker = handler != null && handler.packageName != "com.android.tv.frameworkpackagestubs"
                if (usablePicker) save.launch("diagnostic-report.jsonl")
                else if (android.os.Build.VERSION.SDK_INT >= 29) {
                    withContext(Dispatchers.IO) { saveToDownloads(context, model.browse.diagnostics()) }
                    model.status = "Diagnostic report saved to Downloads"
                    model.browse.playbackEvent("report_export", "downloads_success")
                } else model.status = "No document provider is available. Use Share diagnostic report."
            }
            else {
                val original = model.browse.reportFile ?: error("Report unavailable")
                val file = java.io.File(java.io.File(original.parentFile, "share").apply { mkdirs() }, "diagnostic-report.jsonl")
                withContext(Dispatchers.IO) { file.writeText(model.browse.diagnostics()) }
                val uri = FileProvider.getUriForFile(context, context.packageName + ".reports", file)
                val intent = Intent(Intent.ACTION_SEND).setType("application/x-ndjson").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(intent, "Share diagnostic report"))
                model.browse.playbackEvent("report_share", "chooser_opened")
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            model.status = "No application is available to save or share this report"
            model.browse.playbackEvent("report_action", error.javaClass.simpleName)
        } finally { model.reportAction = "" }
    }
}

@androidx.annotation.RequiresApi(29)
private fun saveToDownloads(context: android.content.Context, text: String) {
    val resolver = context.contentResolver
    val values = android.content.ContentValues().apply {
        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "diagnostic-report.jsonl")
        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/x-ndjson")
        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Download unavailable")
    try {
        resolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
        resolver.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    } catch (error: Exception) { resolver.delete(uri, null, null); throw error }
}
