package com.scotty.paramounttv

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import com.scotty.paramounttv.catalog.ParamountClient
import java.io.EOFException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** Media and license bytes only. Account cookies are not attached. License redirects off the returned host fail. */
@UnstableApi
class SecureMediaDataSource(root: String, private val token: String, private val license: Boolean) : BaseDataSource(true) {
    private val authorizedHost = Uri.parse(root).host
    private val unset = C.LENGTH_UNSET.toLong()
    private var connection: HttpURLConnection? = null
    private var input: java.io.InputStream? = null
    private var uri: Uri? = null
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        var address = dataSpec.uri.toString()
        try {
            for (hop in 0 until 5) {
                if (!ParamountClient.https(address)) throw IOException("HTTPS media required")
                val target = URI.create(address)
                if (license && authorizedHost != target.host) throw IOException("License origin changed")
                val connection = target.toURL().openConnection() as HttpURLConnection
                this.connection = connection
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.setRequestProperty("User-Agent", "SmoothParamount/${BuildConfig.VERSION_NAME} (Android TV)")
                connection.requestMethod = dataSpec.httpMethodString
                for ((key, value) in dataSpec.httpRequestHeaders) {
                    if (!key.equals("Authorization", true) && !key.equals("Cookie", true)) connection.setRequestProperty(key, value)
                }
                if (token.isNotEmpty() && authorizedHost == target.host) connection.setRequestProperty("Authorization", "Bearer $token")
                if (dataSpec.position > 0 || dataSpec.length != unset) {
                    val end = if (dataSpec.length == unset) "" else (dataSpec.position + dataSpec.length - 1).toString()
                    connection.setRequestProperty("Range", "bytes=${dataSpec.position}-$end")
                }
                if (dataSpec.httpBody != null) {
                    connection.doOutput = true
                    connection.setFixedLengthStreamingMode(dataSpec.httpBody!!.size)
                    connection.outputStream.use { it.write(dataSpec.httpBody) }
                }
                val status = connection.responseCode
                if (status in 300..399) {
                    val next = connection.getHeaderField("Location") ?: throw IOException("Redirect without location")
                    address = target.resolve(next).toString()
                    connection.disconnect()
                    this.connection = null
                    continue
                }
                if (status !in 200..299) throw IOException("Media HTTP $status")
                var stream = connection.inputStream
                if (status == 200 && dataSpec.position > 0) {
                    var skip = dataSpec.position
                    val discard = ByteArray(8192)
                    while (skip > 0) {
                        val count = stream.read(discard, 0, minOf(skip, discard.size.toLong()).toInt())
                        if (count < 0) throw EOFException()
                        skip -= count
                    }
                }
                input = stream
                uri = Uri.parse(address)
                val length = connection.contentLengthLong
                remaining = when {
                    dataSpec.length != unset -> dataSpec.length
                    length < 0 -> unset
                    else -> (length - if (status == 200) dataSpec.position else 0L).coerceAtLeast(0)
                }
                opened = true
                transferStarted(dataSpec)
                return remaining
            }
            throw IOException("Too many media redirects")
        } catch (error: Exception) {
            close()
            if (error is IOException) throw error
            throw IOException("Media transport failed", error)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val stream = input ?: return C.RESULT_END_OF_INPUT
        val count = stream.read(buffer, offset, if (remaining == unset) length else minOf(length.toLong(), remaining).toInt())
        if (count < 0) return C.RESULT_END_OF_INPUT
        if (remaining != unset) remaining -= count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        try { input?.close() } finally {
            input = null
            connection?.disconnect()
            connection = null
            uri = null
            if (opened) { opened = false; transferEnded() }
        }
    }
}
