package com.example.d2cplatform.ui.customer.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.d2cplatform.data.model.MenuItem
import com.example.d2cplatform.data.model.OptionItem
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailBottomSheet(
    menuItem: MenuItem,
    onDismiss: () -> Unit,
    onAddToCart: (MenuItem, OptionItem?, List<OptionItem>, String, Int) -> Unit
) {
    val sizeGroup = menuItem.optionGroups.find { it.isRequired }
    val toppingGroup = menuItem.optionGroups.find { !it.isRequired }

    var selectedSize by remember { mutableStateOf(sizeGroup?.options?.firstOrNull()) }
    var selectedToppings by remember { mutableStateOf<Set<OptionItem>>(emptySet()) }
    var note by remember { mutableStateOf("") }
    var quantity by remember { mutableIntStateOf(1) }

    val currencyFormat = remember { NumberFormat.getCurrencyInstance(Locale("vi", "VN")) }

    val unitPrice = menuItem.basePrice + (selectedSize?.priceExtra ?: 0.0) + selectedToppings.sumOf { it.priceExtra }
    val totalPrice = unitPrice * quantity

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = menuItem.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng")
                }
            }

            if (menuItem.description.isNotEmpty()) {
                Text(
                    text = menuItem.description,
                    fontSize = 14.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            Text(
                text = "Giá gốc: ${currencyFormat.format(menuItem.basePrice)}",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Size Options (Requirement 1.1 - Chọn 1 Bắt buộc)
            if (sizeGroup != null && sizeGroup.options.isNotEmpty()) {
                Text(
                    text = sizeGroup.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                sizeGroup.options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedSize = option }
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = (selectedSize == option),
                            onClick = { selectedSize = option }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = option.name, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        if (option.priceExtra > 0) {
                            Text(
                                text = "+${currencyFormat.format(option.priceExtra)}",
                                fontSize = 14.sp,
                                color = Color.Gray
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Topping Options (Requirement 1.1 - Chọn nhiều Không bắt buộc)
            if (toppingGroup != null && toppingGroup.options.isNotEmpty()) {
                Text(
                    text = toppingGroup.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                toppingGroup.options.forEach { option ->
                    val isChecked = selectedToppings.contains(option)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedToppings = if (isChecked) {
                                    selectedToppings - option
                                } else {
                                    selectedToppings + option
                                }
                            }
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                selectedToppings = if (checked) selectedToppings + option else selectedToppings - option
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = option.name, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(
                            text = "+${currencyFormat.format(option.priceExtra)}",
                            fontSize = 14.sp,
                            color = Color.Gray
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Note TextField (Requirement 1.1 & 2.2 - Ghi chú đặc biệt)
            Text(
                text = "Ghi chú đặc biệt cho bếp",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = { Text("Ví dụ: Không hành, ít cay, dị ứng đậu phộng...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Quantity selector + Submit Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (quantity > 1) quantity-- },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.LightGray.copy(alpha = 0.3f))
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Giảm")
                    }
                    Text(
                        text = "$quantity",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    IconButton(
                        onClick = { quantity++ },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Tăng")
                    }
                }

                Button(
                    onClick = {
                        onAddToCart(menuItem, selectedSize, selectedToppings.toList(), note, quantity)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).padding(start = 16.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Text(
                        text = "Thêm • ${currencyFormat.format(totalPrice)}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}