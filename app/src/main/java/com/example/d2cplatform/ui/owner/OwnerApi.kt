package com.example.d2cplatform.ui.owner

import java.net.HttpURLConnection
import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

internal open class OwnerApi(url: String) {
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
            if (status !in 200..299) throw OwnerApiError(status, result.optString("error", "Lỗi HTTP $status"))
            return result
        } finally {
            connection.disconnect()
        }
    }
}

internal class MockOwnerApi : OwnerApi("http://10.0.2.2:8787") {
    private var isBusy = false
    private var isOpen = true
    private var ordersList = mutableListOf(
        JSONObject().apply {
            put("id", "ORD_889912")
            put("status", "PENDING")
            put("total", 137000)
            put("payment", "Thanh toán Online Sandbox")
            put("address", "123 Nguyễn Huệ, Quận 1, TP.HCM")
            put("note", "Giao trước 12h trưa giúp em")
            put("late", false)
            put("lines", JSONArray().apply {
                put(JSONObject().apply {
                    put("quantity", 2)
                    put("name", "Bún Riêu Cua Trồng Đồng")
                    put("size", "Tô lớn (+15.000đ)")
                    put("toppings", JSONArray().apply { put("Thêm chả cá"); put("Thêm giò heo") })
                    put("note", "KHÔNG CAY, DỊ ỨNG ĐẬU PHỘNG")
                })
            })
        }
    )

    override fun request(path: String, body: JSONObject?, method: String): JSONObject {
        if (path == "/owner/login") return JSONObject().put("token", "mock_token")
        if (path == "/owner/dashboard") {
            return JSONObject().apply {
                put("demo", true)
                put("shop", JSONObject().apply {
                    put("name", "Bún Riêu & Chả Cá Cô Ba")
                    put("phone", "0912345678")
                    put("address", "123 Nguyễn Huệ, Q.1, TP.HCM")
                    put("status", if (!isOpen) "CLOSED" else if (isBusy) "BUSY" else "OPEN")
                })
                put("orders", JSONArray(ordersList))
                put("categories", JSONArray())
                put("vouchers", JSONArray())
            }
        }
        if (path.contains("accept")) {
            ordersList.firstOrNull()?.put("status", "CONFIRMED")
        } else if (path.contains("pack")) {
            ordersList.firstOrNull()?.put("status", "PACKED")
        } else if (path.contains("dispatch")) {
            ordersList.firstOrNull()?.apply {
                put("status", "DELIVERING")
                put("driver", JSONObject().apply {
                    put("name", "Nguyễn Văn Tài")
                    put("phone", "0909123456")
                    put("plate", "59-P1 123.45")
                })
            }
        } else if (path.contains("mode")) {
            val mode = body?.optString("mode")
            if (mode == "BUSY") isBusy = true
            if (mode == "OPEN") { isBusy = false; isOpen = true }
            if (mode == "CLOSED") isOpen = false
        }
        return JSONObject().put("success", true)
    }
}

internal class OwnerApiError(val status: Int, message: String) : IllegalStateException(message)
