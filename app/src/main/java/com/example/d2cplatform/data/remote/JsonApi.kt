package com.example.d2cplatform.data.remote

import java.net.HttpURLConnection
import java.net.URI
import org.json.JSONObject

internal open class JsonApi(url: String = DEFAULT_URL) {
    val base: String = run {
        val cleanUrl = url.trim().trimEnd('/')
        val formattedUrl = if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            "http://$cleanUrl"
        } else {
            cleanUrl
        }
        val uri = URI.create(formattedUrl)
        require(uri.scheme in listOf("http", "https") && uri.host != null) {
            "Địa chỉ máy chủ không hợp lệ"
        }
        uri.toString()
    }
    companion object {
        const val DEFAULT_URL = "http://10.0.2.2:8787"
    }

    var token: String = ""

    open fun request(path: String, body: JSONObject? = null, method: String = if (body == null) "GET" else "POST"): JSONObject {
        val connection = URI(base + path).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 4000
            connection.readTimeout = 5000
            connection.instanceFollowRedirects = false
            if (token.isNotEmpty()) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val result = stream?.bufferedReader(Charsets.UTF_8)?.use { JSONObject(it.readText()) } ?: JSONObject()
            if (status !in 200..299) throw ApiError(status, result.optString("error", "Lỗi HTTP $status"))
            return result
        } finally {
            connection.disconnect()
        }
    }
}

internal class ApiError(val status: Int, message: String) : IllegalStateException(message)
