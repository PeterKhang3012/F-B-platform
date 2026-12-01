package com.example.d2cplatform.ui.owner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.d2cplatform.data.remote.objects
import com.example.d2cplatform.ui.common.PriceText
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal typealias CatalogChange = (String, JSONObject, String, (String?) -> Unit) -> Unit

private data class EditCatalog(val resource: String, val row: JSONObject? = null, val groupId: String? = null) {
    val path get() = row?.let { "$resource/${it.getString("id")}" } ?: resource
}

@Composable
internal fun OwnerMenu(data: JSONObject?, connected: Boolean, change: CatalogChange) {
    var edit by remember { mutableStateOf<EditCatalog?>(null) }
    val groups = data?.optJSONArray("groups").objects()
    val items = data?.optJSONArray("items").objects().groupBy { it.getString("groupId") }

    Text("Thực đơn", style = MaterialTheme.typography.titleLarge)
    if (!connected) {
        Text("Đăng nhập với máy chủ để quản lý thực đơn.")
        return
    }
    Button(onClick = { edit = EditCatalog("groups") }) { Text("Thêm nhóm món") }
    if (groups.isEmpty()) Text("Chưa có nhóm món.")
    for (group in groups) {
        val id = group.getString("id")
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(group.getString("name"), fontWeight = FontWeight.Bold)
                for (item in items[id].orEmpty()) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(item.getString("name") + if (item.optBoolean("available")) "" else " · Hết hàng")
                            PriceText(item.getLong("price"))
                        }
                        TextButton(onClick = { edit = EditCatalog("items", item, id) }) { Text("Sửa món") }
                    }
                }
                Row {
                    TextButton(onClick = { edit = EditCatalog("items", groupId = id) }) { Text("Thêm món") }
                    TextButton(onClick = { edit = EditCatalog("groups", group) }) { Text("Sửa nhóm") }
                }
            }
        }
    }
    edit?.let { entry ->
        if (entry.resource == "groups") {
            var name by remember(entry) { mutableStateOf(entry.row?.getString("name").orEmpty()) }
            CatalogDialog(entry, "Nhóm món", change, { edit = null }, {
                require(name.isNotBlank()) { "Nhập tên nhóm" }
                JSONObject().put("name", name.trim())
            }) {
                CatalogField(name, { name = it }, "Tên nhóm")
            }
        } else {
            ItemDialog(entry, groups, change) { edit = null }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemDialog(entry: EditCatalog, groups: List<JSONObject>, change: CatalogChange, dismiss: () -> Unit) {
    val row = entry.row
    var groupId by remember(entry) { mutableStateOf(entry.groupId.orEmpty()) }
    var groupMenuOpen by remember { mutableStateOf(false) }
    var name by remember(entry) { mutableStateOf(row?.getString("name").orEmpty()) }
    var price by remember(entry) { mutableStateOf(row?.optLong("price")?.toString().orEmpty()) }
    var sizes by remember(entry) { mutableStateOf(row.optionText("sizes")) }
    var toppings by remember(entry) { mutableStateOf(row.optionText("toppings")) }
    var available by remember(entry) { mutableStateOf(row?.optBoolean("available") ?: true) }

    CatalogDialog(entry, "Món ăn", change, dismiss, {
        require(name.isNotBlank()) { "Nhập tên món" }
        require(groupId.isNotBlank()) { "Chọn nhóm món" }
        JSONObject().put("name", name.trim()).put("groupId", groupId)
            .put("price", price.nonNegative("Giá món")).put("sizes", parseOptions(sizes, false))
            .put("toppings", parseOptions(toppings, true)).put("available", available)
    }) {
        val group = groups.find { it.getString("id") == groupId }?.getString("name")
        Box {
            OutlinedButton(onClick = { groupMenuOpen = true }) { Text(group ?: "Chọn nhóm món") }
            DropdownMenu(expanded = groupMenuOpen, onDismissRequest = { groupMenuOpen = false }) {
                groups.forEach {
                    DropdownMenuItem(text = { Text(it.getString("name")) }, onClick = {
                        groupId = it.getString("id")
                        groupMenuOpen = false
                    })
                }
            }
        }
        CatalogField(name, { name = it }, "Tên món")
        CatalogField(price, { price = it }, "Giá món (đ)", numeric = true)
        CatalogField(sizes, { sizes = it }, "Size, ví dụ Thường=0, Lớn=10000")
        CatalogField(toppings, { toppings = it }, "Topping, ví dụ Thêm chả=5000=hết")
        Row {
            Checkbox(checked = available, onCheckedChange = { available = it })
            Text(if (available) "Còn hàng" else "Hết hàng", modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
internal fun OwnerVouchers(data: JSONObject?, connected: Boolean, change: CatalogChange) {
    var edit by remember { mutableStateOf<EditCatalog?>(null) }
    Text("Voucher", style = MaterialTheme.typography.titleLarge)
    if (!connected) {
        Text("Đăng nhập với máy chủ để quản lý voucher.")
        return
    }

    Button(onClick = { edit = EditCatalog("vouchers") }) { Text("Tạo voucher") }
    val vouchers = data?.optJSONArray("vouchers").objects()
    if (vouchers.isEmpty()) Text("Chưa có voucher.")
    for (row in vouchers) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp)) {
                Column(Modifier.weight(1f)) {
                    val unit = if (row.getString("type") == "PERCENT") "%" else "đ"
                    Text("${row.getString("code")} · ${row.getLong("discountValue")}$unit", fontWeight = FontWeight.Bold)
                    Text("Đã dùng ${row.getInt("timesUsed")}/${row.getInt("usageLimit")} · Hạn ${displayDate(row.getLong("expiresAt"))}")
                }
                TextButton(onClick = { edit = EditCatalog("vouchers", row) }) { Text("Sửa") }
            }
        }
    }
    edit?.let { VoucherDialog(it, change) { edit = null } }
}

@Composable
private fun VoucherDialog(entry: EditCatalog, change: CatalogChange, dismiss: () -> Unit) {
    val row = entry.row
    var code by remember(entry) { mutableStateOf(row?.optString("code").orEmpty()) }
    var description by remember(entry) { mutableStateOf(row?.optString("description").orEmpty()) }
    var percent by remember(entry) { mutableStateOf(row?.optString("type") != "FIXED_AMOUNT") }
    var value by remember(entry) { mutableStateOf(row?.optString("discountValue").orEmpty()) }
    var minimum by remember(entry) { mutableStateOf(row?.optString("minOrderAmount") ?: "0") }
    var cap by remember(entry) { mutableStateOf(row?.takeUnless { it.isNull("maxDiscount") }?.optString("maxDiscount").orEmpty()) }
    var limit by remember(entry) { mutableStateOf(row?.optString("usageLimit") ?: "100") }
    var date by remember(entry) { mutableStateOf(row?.let { displayDate(it.getLong("expiresAt")) }.orEmpty()) }

    CatalogDialog(entry, "Voucher", change, dismiss, {
        require(code.isNotBlank()) { "Nhập mã voucher" }
        JSONObject().put("code", code.trim()).put("description", description.trim())
            .put("type", if (percent) "PERCENT" else "FIXED_AMOUNT")
            .put("discountValue", value.nonNegative("Mức giảm"))
            .put("minOrderAmount", minimum.nonNegative("Đơn tối thiểu"))
            .put("maxDiscount", if (percent && cap.isNotBlank()) cap.nonNegative("Giảm tối đa") else JSONObject.NULL)
            .put("usageLimit", limit.nonNegative("Giới hạn lượt dùng"))
            .put("expiresAt", expiration(date))
    }) {
        CatalogField(code, { code = it }, "Mã voucher")
        CatalogField(description, { description = it }, "Mô tả")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = percent, onClick = { percent = true }, label = { Text("Phần trăm") })
            FilterChip(selected = !percent, onClick = { percent = false }, label = { Text("Số tiền") })
        }
        CatalogField(value, { value = it }, if (percent) "Mức giảm (%)" else "Mức giảm (đ)", numeric = true)
        CatalogField(minimum, { minimum = it }, "Đơn tối thiểu (đ)", numeric = true)
        if (percent) CatalogField(cap, { cap = it }, "Giảm tối đa (đ, tùy chọn)", numeric = true)
        CatalogField(limit, { limit = it }, "Giới hạn lượt dùng", numeric = true)
        CatalogField(date, { date = it }, "Ngày cuối còn hạn (YYYY-MM-DD)")
    }
}

@Composable
private fun CatalogField(value: String, update: (String) -> Unit, label: String, numeric: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = update, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CatalogDialog(
    entry: EditCatalog,
    title: String,
    change: CatalogChange,
    dismiss: () -> Unit,
    payload: () -> JSONObject,
    fields: @Composable ColumnScope.() -> Unit
) {
    var error by remember(entry) { mutableStateOf<String?>(null) }
    var saving by remember(entry) { mutableStateOf(false) }
    var deleting by remember(entry) { mutableStateOf(false) }

    fun submit(body: JSONObject, method: String) {
        saving = true
        error = null
        change(entry.path, body, method) { message ->
            saving = false
            if (message == null) dismiss() else {
                deleting = false
                error = message
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) dismiss() },
        title = { Text(if (deleting) "Xóa dữ liệu?" else title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (deleting) Text("Bạn muốn xóa mục này khỏi cửa hàng?") else fields()
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !saving, onClick = {
                try {
                    if (deleting) submit(JSONObject(), "DELETE") else submit(payload(), "POST")
                } catch (failure: IllegalArgumentException) {
                    error = failure.message
                }
            }) {
                Text(if (saving) "Đang lưu…" else if (deleting) "Xóa" else "Lưu")
            }
        },
        dismissButton = {
            Row {
                if (entry.row != null && !deleting) {
                    TextButton(enabled = !saving, onClick = { deleting = true }) { Text("Xóa") }
                }
                TextButton(enabled = !saving, onClick = { if (deleting) deleting = false else dismiss() }) { Text("Hủy") }
            }
        }
    )
}

private fun String.nonNegative(label: String): Long =
    trim().toLongOrNull()?.takeIf { it >= 0 } ?: throw IllegalArgumentException("$label phải là số nguyên không âm")

private fun JSONObject?.optionText(key: String): String =
    this?.optJSONArray(key).objects().joinToString { option ->
        "${option.getString("name")}=${option.getLong("surcharge")}" +
            if (option.optBoolean("available", true)) "" else "=hết"
    }

private fun parseOptions(input: String, toppings: Boolean): JSONArray {
    if (input.isBlank()) {
        require(toppings) { "Nhập ít nhất một size, ví dụ Thường=0" }
        return JSONArray()
    }
    return JSONArray(input.split(",").map { option ->
        val parts = option.split("=").map(String::trim)
        val unavailable = toppings && parts.size == 3 && parts[2].equals("hết", ignoreCase = true)
        require((parts.size == 2 || unavailable) && parts[0].isNotBlank()) {
            "Nhập mỗi lựa chọn theo dạng Tên=Phụ thu, cách nhau bằng dấu phẩy"
        }
        JSONObject().put("name", parts[0]).put("surcharge", parts[1].nonNegative("Phụ thu"))
            .put("available", !unavailable)
    })
}

private fun dateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
    isLenient = false
    timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
}

private fun displayDate(expiresAt: Long): String = dateFormat().format(Date(expiresAt - 1))

private fun expiration(input: String): Long {
    val raw = input.trim()
    val format = dateFormat()
    val date = runCatching { format.parse(raw) }.getOrNull()
    require(date != null && format.format(date) == raw) { "Hạn dùng phải theo dạng YYYY-MM-DD" }
    return Calendar.getInstance(format.timeZone).apply {
        time = date
        add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis
}
