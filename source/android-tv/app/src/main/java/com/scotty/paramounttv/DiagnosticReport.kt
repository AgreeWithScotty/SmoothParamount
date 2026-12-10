package com.scotty.paramounttv

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.time.Instant

/** Only controlled stage/outcome strings enter this journal; never response bodies or URLs. */
class DiagnosticReport(context: Context) {
    val file = File(File(context.filesDir, "reports").apply { mkdirs() }, "diagnostic-report.jsonl")
    @Synchronized fun append(line: String) {
        val safe = line.replace(Regex("https?://\\S+"), "[url]").replace(Regex("(?i)\\b(password|pin|activationCode|deviceToken|authorization|cookie|token|email|userId|profileId|ls_session)\\s*[:=]\\s*[^ ]+")) { it.groupValues[1] + "=[redacted]" }
        val match = Regex("^([a-zA-Z0-9_]+) (.{0,350}) http=([0-9]+)$").matchEntire(safe)
        val record = JSONObject().put("time", Instant.now().toString()).put("version", BuildConfig.VERSION_NAME)
        if (match != null) {
            record.put("stage", match.groupValues[1]).put("outcome", match.groupValues[2]).put("http", match.groupValues[3].toInt())
        } else record.put("stage", "diagnostic_format").put("outcome", "UNRECOGNIZED_EVENT_OMITTED")
        try { file.appendText(record.toString() + "\n") }
        catch (error: Exception) { Log.e("SmoothParamount", "diagnostic_write_failed ${error.javaClass.simpleName}") }
        Log.i("SmoothParamount", record.optString("stage") + " " + record.optString("outcome"))
    }
    @Synchronized fun read(): String = try { if (file.isFile) file.readText() else "" }
        catch (error: Exception) { "diagnostic_read_failed ${error.javaClass.simpleName}" }
}
