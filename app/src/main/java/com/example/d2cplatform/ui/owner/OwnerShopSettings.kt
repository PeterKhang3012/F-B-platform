package com.example.d2cplatform.ui.owner

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val weekDays = listOf("Chủ nhật", "Thứ hai", "Thứ ba", "Thứ tư", "Thứ năm", "Thứ sáu", "Thứ bảy")
private val busyOptions = listOf(15 to "15 phút", 30 to "30 phút", 60 to "1 giờ", 1440 to "1 ngày")

private data class ScheduleEdit(val day: Int? = null, val date: String = "", val hours: JSONObject? = null)

@Composable
internal fun OwnerShopSettings(shop: JSONObject?, connected: Boolean, change: CatalogChange) {
    var editProfile by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<ScheduleEdit?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun mode(value: String, minutes: Int? = null) {
        saving = true
        statusMessage = null
        val body = JSONObject().put("mode", value)
        minutes?.let { body.put("minutes", it) }
        change("shop/mode", body, "POST") { error ->
            saving = false
            statusMessage = error
        }
    }

    Text("Trạng thái & lịch quán", style = MaterialTheme.typography.titleLarge)
    val busyUntil = shop?.optLong("busyUntil") ?: 0L
    if (shop?.optString("status") == "BUSY" && busyUntil > 0) {
        val format = SimpleDateFormat("HH:mm dd/MM", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
        }
        Text("Bận đến ${format.format(Date(busyUntil))}")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = !saving, onClick = { mode("OPEN") }) { Text("Mở cửa") }
        OutlinedButton(enabled = !saving, onClick = { mode("CLOSED") }) { Text("Đóng cửa") }
    }
    busyOptions.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { (minutes, label) ->
                OutlinedButton(enabled = !saving && (connected || minutes == 15), onClick = { mode("BUSY", minutes) }) {
                    Text("Bận $label")
                }
            }
        }
    }
    statusMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (!connected) {
        Text("Kết nối backend để chỉnh lịch và tự hết bận theo thời gian.")
        return
    }

    if (shop != null) {
        TextButton(onClick = { editProfile = true }) { Text("Sửa địa chỉ lấy hàng") }
        if (editProfile) PickupDialog(shop, change) { editProfile = false }
    }
    Button(enabled = !saving, onClick = { mode("SCHEDULE") }) { Text("Áp dụng lịch hoạt động") }
    val week = shop?.optJSONArray("week")
    if (week != null) {
        Text("Lịch hằng tuần (giờ Việt Nam)", style = MaterialTheme.typography.titleMedium)
        (1..7).map { it % 7 }.forEach { day ->
            val hours = week.optJSONObject(day)
            ScheduleRow(weekDays[day], hours) { edit = ScheduleEdit(day = day, hours = hours) }
        }
    }
    Text("Lịch theo ngày", style = MaterialTheme.typography.titleMedium)
    TextButton(onClick = { edit = ScheduleEdit(hours = JSONObject().put("from", "08:00").put("to", "21:00")) }) {
        Text("Thêm ngày đặc biệt")
    }
    val overrides = shop?.optJSONObject("overrides")
    overrides?.keys()?.asSequence()?.sorted()?.forEach { date ->
        val hours = overrides.optJSONObject(date)
        ScheduleRow(date, hours) { edit = ScheduleEdit(date = date, hours = hours) }
    }
    edit?.let { ScheduleDialog(it, change) { edit = null } }
}

@Composable
private fun ScheduleRow(label: String, hours: JSONObject?, edit: () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        val description = hours?.let { "${it.optString("from")} – ${it.optString("to")}" } ?: "Đóng cửa"
        Text("$label · $description", modifier = Modifier.weight(1f).padding(top = 12.dp))
        TextButton(onClick = edit) { Text("Sửa") }
    }
}

@Composable
private fun ScheduleDialog(entry: ScheduleEdit, change: CatalogChange, dismiss: () -> Unit) {
    var date by remember(entry) { mutableStateOf(entry.date) }
    var closed by remember(entry) { mutableStateOf(entry.hours == null) }
    var from by remember(entry) { mutableStateOf(entry.hours?.optString("from") ?: "08:00") }
    var to by remember(entry) { mutableStateOf(entry.hours?.optString("to") ?: "21:00") }
    var saving by remember(entry) { mutableStateOf(false) }
    var error by remember(entry) { mutableStateOf<String?>(null) }

    fun submit(reset: Boolean) {
        saving = true
        error = null
        val body = JSONObject()
        if (entry.day != null) body.put("day", entry.day) else body.put("date", date.trim())
        if (reset) body.put("reset", true)
        else body.put("hours", if (closed) JSONObject.NULL else JSONObject().put("from", from.trim()).put("to", to.trim()))
        change("shop/schedule", body, "POST") { message ->
            saving = false
            if (message == null) dismiss() else error = message
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) dismiss() },
        title = { Text(entry.day?.let { weekDays[it] } ?: "Lịch theo ngày") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.day == null) {
                    OutlinedTextField(date, { date = it }, label = { Text("Ngày (YYYY-MM-DD)") }, singleLine = true,
                        enabled = entry.date.isBlank() && !saving)
                }
                Row {
                    Checkbox(checked = closed, onCheckedChange = { closed = it }, enabled = !saving)
                    Text("Đóng cửa cả ngày", modifier = Modifier.padding(top = 12.dp))
                }
                if (!closed) {
                    OutlinedTextField(from, { from = it }, label = { Text("Giờ mở (HH:mm)") }, singleLine = true, enabled = !saving)
                    OutlinedTextField(to, { to = it }, label = { Text("Giờ đóng (HH:mm)") }, singleLine = true, enabled = !saving)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { Button(enabled = !saving, onClick = { submit(false) }) { Text("Lưu") } },
        dismissButton = {
            if (entry.date.isNotBlank()) TextButton(enabled = !saving, onClick = { submit(true) }) { Text("Dùng lịch tuần") }
            else TextButton(enabled = !saving, onClick = dismiss) { Text("Hủy") }
        }
    )
}


@Composable
private fun PickupDialog(shop: JSONObject, change: CatalogChange, dismiss: () -> Unit) {
    var name by remember { mutableStateOf(shop.optString("name")) }
    var phone by remember { mutableStateOf(shop.optString("phone")) }
    var address by remember { mutableStateOf(shop.optString("address")) }
    var latitude by remember { mutableStateOf(shop.optString("latitude")) }
    var longitude by remember { mutableStateOf(shop.optString("longitude")) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!saving) dismiss() },
        title = { Text("Điểm lấy hàng") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Tên người gửi") }, singleLine = true)
                OutlinedTextField(phone, { phone = it }, label = { Text("Số điện thoại") }, singleLine = true)
                OutlinedTextField(address, { address = it }, label = { Text("Địa chỉ quán") }, singleLine = true)
                OutlinedTextField(latitude, { latitude = it }, label = { Text("Vĩ độ") }, singleLine = true)
                OutlinedTextField(longitude, { longitude = it }, label = { Text("Kinh độ") }, singleLine = true)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !saving, onClick = {
                val lat = latitude.toDoubleOrNull()
                val lng = longitude.toDoubleOrNull()
                if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                    error = "Nhập tọa độ hợp lệ, dùng dấu chấm cho phần thập phân."
                } else {
                    val body = JSONObject().put("name", name).put("phone", phone).put("address", address)
                        .put("latitude", lat).put("longitude", lng)
                    saving = true
                    change("shop/profile", body, "POST") { message ->
                        saving = false
                        if (message == null) dismiss() else error = message
                    }
                }
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = dismiss) { Text("Hủy") } }
    )
}
