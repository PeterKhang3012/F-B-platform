# Cấu trúc Cơ sở Dữ liệu Cloud Firestore (D2C F&B Platform)

Tài liệu này mô tả chi tiết các collection, field, kiểu dữ liệu và ví dụ JSON cho dự án.
*Lưu ý quan trọng:* Tất cả số tiền được lưu dạng **số nguyên (Long - VND)**, không dùng số thực (Float/Double) để tránh sai số tài chính.

---

## 1. Collection `users/{uid}` (Tài Khoản & Phân Quyền)
Lưu trữ thông tin hồ sơ tài khoản người dùng sau khi Đăng ký / Đăng nhập qua Firebase Authentication.

### Các Field:
- `uid` (String): ID độc nhất do Firebase Auth cấp (vd: `"user_tan_123"`)
- `email` (String): Địa chỉ email đăng ký
- `displayName` (String): Họ và tên hiển thị
- `phone` (String): Số điện thoại liên hệ
- `role` (String): Vai trò phân quyền (`"customer"` - Khách hàng, `"owner"` - Chủ quán)
- `fcmToken` (String): Mã token nhận Push Notification FCM
- `savedAddresses` (Array of Object): Danh sách các địa chỉ giao hàng đã lưu:
  - `address` (String): Địa chỉ chi tiết (vd: `"123 Nguyễn Huệ, Quận 1, TP.HCM"`)
  - `recipientName` (String): Tên người nhận
  - `recipientPhone` (String): SĐT người nhận
  - `isDefault` (Boolean): Địa chỉ mặc định

### Ví dụ JSON:
```json
{
  "uid": "cust_tan_123",
  "email": "tan.customer@gmail.com",
  "displayName": "Nguyễn Văn Tân",
  "phone": "0912345678",
  "role": "customer",
  "fcmToken": "fcm_token_sample_123456",
  "savedAddresses": [
    {
      "address": "123 Nguyễn Huệ, Phường Bến Nghé, Quận 1, TP.HCM",
      "recipientName": "Nguyễn Văn Tân",
      "recipientPhone": "0912345678",
      "isDefault": true
    }
  ]
}
```

---

## 2. Collection `shops` (Thông tin Quán)
Lưu trữ thông tin cửa hàng, vị trí địa lý, trạng thái hoạt động và lịch chạy hằng tuần.

### Các Field:
- `id` (String): ID độc nhất của quán (vd: `"shop_01"`)
- `name` (String): Tên quán ăn
- `phone` (String): Số điện thoại liên hệ
- `address` (String): Địa chỉ chi tiết của quán
- `latitude` (Number - Double): Vĩ độ tọa độ GPS
- `longitude` (Number - Double): Kinh độ tọa độ GPS
- `mode` (String): Trạng thái quán (`"OPEN"`, `"BUSY"`, `"CLOSED"`, `"SCHEDULE"`)
- `busyUntil` (Number - Long): Thời điểm hết bận (timestamp ms, = 0 nếu không bận)
- `weeklySchedule` (Map): Lịch mở/đóng cửa cố định từ Thứ 2 đến Chủ nhật

### Ví dụ JSON:
```json
{
  "id": "shop_01",
  "name": "Bún Riêu & Chả Cá Cô Ba",
  "phone": "0912345678",
  "address": "123 Nguyễn Huệ, Phường Bến Nghé, Quận 1, TP.HCM",
  "latitude": 10.7769,
  "longitude": 106.7009,
  "mode": "OPEN",
  "busyUntil": 0,
  "weeklySchedule": {
    "monday": { "from": "06:00", "to": "21:00", "isOpen": true },
    "tuesday": { "from": "06:00", "to": "21:00", "isOpen": true },
    "wednesday": { "from": "06:00", "to": "21:00", "isOpen": true },
    "thursday": { "from": "06:00", "to": "21:00", "isOpen": true },
    "friday": { "from": "06:00", "to": "21:00", "isOpen": true },
    "saturday": { "from": "06:00", "to": "21:00", "isOpen": true },
    "sunday": { "from": "06:00", "to": "12:00", "isOpen": true }
  }
}
```

---

## 3. Collection `categories` (Nhóm Thực đơn)
Phân loại các món ăn thành nhóm (Món chính, Món thêm, Thức uống...).

### Các Field:
- `id` (String): ID nhóm món
- `name` (String): Tên nhóm món
- `displayOrder` (Number - Int): Thứ tự hiển thị trên ứng dụng

### Ví dụ JSON:
```json
{
  "id": "cat_01",
  "name": "Món Chính",
  "displayOrder": 1
}
```

---

## 4. Collection `menuItems` (Danh sách Món ăn)
Danh sách thực đơn bán tại quán.

### Các Field:
- `id` (String): ID món ăn
- `categoryId` (String): ID thuộc nhóm món nào
- `name` (String): Tên món ăn
- `description` (String): Mô tả món ăn
- `basePrice` (Number - Long): Giá gốc (đơn vị: VND số nguyên)
- `imageUrl` (String): Đường dẫn hình ảnh món
- `isAvailable` (Boolean): Còn bán (true) hay hết hàng (false)
- `optionGroupIds` (Array of String): Danh sách ID các nhóm option tùy chỉnh áp dụng cho món này

### Ví dụ JSON:
```json
{
  "id": "menu_01",
  "categoryId": "cat_01",
  "name": "Bún Riêu Cua Đồng",
  "description": "Bún riêu cua đồng thơm ngon, nước dùng đậm đà",
  "basePrice": 45000,
  "imageUrl": "https://images.unsplash.com/photo-1596797038530-2c107229654b",
  "isAvailable": true,
  "optionGroupIds": ["grp_size", "grp_topping"]
}
```

---

## 5. Collection `optionGroups` (Nhóm Tùy chọn Món)
Các tùy chỉnh dành cho món ăn (Size, Topping...).

### Các Field:
- `id` (String): ID nhóm option
- `title` (String): Tiêu đề nhóm option
- `isRequired` (Boolean): `true` (Chọn một, bắt buộc - vd: Size) / `false` (Chọn nhiều, không bắt buộc - vd: Topping)
- `options` (Array of Object): Danh sách các lựa chọn chi tiết:
  - `id` (String): ID lựa chọn
  - `name` (String): Tên lựa chọn (vd: "Tô lớn")
  - `priceExtra` (Number - Long): Phụ thu thêm (đơn vị: VND)

### Ví dụ JSON:
```json
{
  "id": "grp_size",
  "title": "Kích cỡ phần ăn (Bắt buộc chọn 1)",
  "isRequired": true,
  "options": [
    { "id": "sz_regular", "name": "Tô thường", "priceExtra": 0 },
    { "id": "sz_large", "name": "Tô lớn", "priceExtra": 15000 },
    { "id": "sz_special", "name": "Tô đặc biệt", "priceExtra": 25000 }
  ]
}
```

---

## 6. Collection `vouchers` (Mã Giảm Giá)
Quản lý mã khuyến mãi của chủ quán.

### Các Field:
- `code` (String): Mã voucher (Primary key, viết hoa, vd: `"GIAM10"`)
- `description` (String): Mô tả khuyến mãi
- `type` (String): Loại giảm giá (`"PERCENT"` - phần trăm, `"FIXED_AMOUNT"` - số tiền cố định)
- `discountValue` (Number - Long): Giá trị giảm (vd: 10 nghĩa là 10%, hoặc 20000 nghĩa là 20.000đ)
- `minOrderAmount` (Number - Long): Giá trị đơn hàng tối thiểu áp dụng (VND)
- `maxDiscount` (Number - Long): Mức giảm tối đa (VND, áp dụng cho loại PERCENT)
- `usageLimit` (Number - Int): Số lượng mã tối đa được phát hành
- `timesUsed` (Number - Int): Số lượt đã sử dụng
- `expiredAt` (Number - Long): Thời điểm hết hạn (timestamp ms)

### Ví dụ JSON:
```json
{
  "code": "GIAM10",
  "description": "Giảm 10% cho đơn từ 100k (Tối đa 30k)",
  "type": "PERCENT",
  "discountValue": 10,
  "minOrderAmount": 100000,
  "maxDiscount": 30000,
  "usageLimit": 100,
  "timesUsed": 15,
  "expiredAt": 1772496000000
}
```

---

## 7. Collection `orders` (Đơn Hàng) & Subcollection `items`
Lưu trữ thông tin đơn hàng. *Lưu ý:* Lưu snapshot giá tiền, thông tin món và options tại thời điểm đặt đơn để tránh bị ảnh hưởng khi chủ quán đổi giá món về sau.

### Các Field trong Document `orders/{orderId}`:
- `id` (String): Mã đơn hàng (vd: `"ORD_889912"`)
- `customerId` (String): ID tài khoản khách đặt
- `customerName` (String): Tên người nhận
- `customerPhone` (String): Số điện thoại người nhận
- `deliveryAddress` (String): Địa chỉ giao hàng chi tiết
- `subtotal` (Number - Long): Tổng tiền món + món thêm (VND)
- `shippingFee` (Number - Long): Phí giao hàng AhaMove (VND)
- `voucherCode` (String - Optional): Mã giảm giá đã dùng (null nếu không dùng)
- `discountAmount` (Number - Long): Số tiền giảm giá từ voucher (VND, chỉ trừ vào tiền món)
- `totalAmount` (Number - Long): Tổng tiền hóa đơn `= (subtotal - discountAmount) + shippingFee`
- `codAmount` (Number - Long): Số tiền thu hộ (`totalAmount` nếu COD, `0` nếu thanh toán online)
- `paymentMethod` (String): Phương thức thanh toán (`"COD"`, `"ONLINE_SANDBOX"`)
- `paymentStatus` (String): Trạng thái thanh toán (`"UNPAID"`, `"PAID"`, `"REFUNDED"`)
- `isPaid` (Boolean): Đã thanh toán tiền chưa (`true`/`false`)
- `status` (String): Trạng thái đơn hàng chuẩn theo quy tắc:
  - `"PLACED"`: Khách vừa đặt đơn
  - `"CONFIRMED"`: Quán xác nhận nhận đơn
  - `"PACKED"`: Bếp đóng gói xong
  - `"FINDING_DRIVER"`: Đang tìm tài xế giao hàng
  - `"DRIVER_ARRIVED"`: Tài xế đã đến quán
  - `"PICKED_UP"`: Tài xế đã lấy món
  - `"DELIVERING"`: Tài xế đang giao hàng
  - `"DELIVERED"`: Giao hàng thành công
  - `"REJECTED"`: Quán từ chối đơn
  - `"CANCELLED"`: Đơn đã tự hủy
- `rejectionReason` (String - Optional): Lý do quán từ chối đơn
- `refundStatus` (String - Optional): Trạng thái hoàn tiền (`"NOT_NEEDED"`, `"PENDING"`, `"REFUNDED"`, `"FAILED"`)
- `driverInfo` (Map - Optional): Thông tin tài xế do AhaMove/Webhook gửi về:
  - `name` (String): Tên tài xế
  - `phone` (String): SĐT tài xế
  - `licensePlate` (String): Biển số xe
- `createdAt` (Number - Long): Thời gian tạo đơn (timestamp ms)
- `updatedAt` (Number - Long): Thời gian cập nhật trạng thái gần nhất (timestamp ms)

### Subcollection `orders/{orderId}/items/{itemId}` (Snapshot các dòng món):
- `cartItemId` (String): Key phân biệt dòng giỏ hàng
- `menuItemId` (String): ID món ăn
- `menuItemName` (String): Tên món ăn
- `basePrice` (Number - Long): Giá gốc tại thời điểm đặt
- `selectedSize` (Map - Optional): `{ "name": "Tô lớn", "priceExtra": 15000 }`
- `selectedToppings` (Array of Map): `[{ "name": "Thêm chả", "priceExtra": 10000 }]`
- `note` (String): Ghi chú đặc biệt cho bếp (vd: "Không hành, dị ứng đậu phộng")
- `quantity` (Number - Int): Số lượng
- `unitPrice` (Number - Long): Đơn giá 1 phần `= basePrice + sizePrice + toppingPrices`
- `totalPrice` (Number - Long): Tổng giá dòng `= unitPrice * quantity`

### Ví dụ JSON Document `orders/ORD_889912`:
```json
{
  "id": "ORD_889912",
  "customerId": "cust_tan_123",
  "customerName": "Nguyễn Văn Tân",
  "customerPhone": "0912345678",
  "deliveryAddress": "123 Nguyễn Huệ, Phường Bến Nghé, Quận 1, TP.HCM",
  "subtotal": 130000,
  "shippingFee": 20000,
  "voucherCode": "GIAM10",
  "discountAmount": 13000,
  "totalAmount": 137000,
  "codAmount": 0,
  "paymentMethod": "ONLINE_SANDBOX",
  "paymentStatus": "PAID",
  "isPaid": true,
  "status": "PLACED",
  "rejectionReason": null,
  "refundStatus": "NOT_NEEDED",
  "driverInfo": null,
  "createdAt": 1772490000000,
  "updatedAt": 1772490000000
}
```

---

## 8. Collection `reviews` (Đánh giá Đơn hàng)
Lưu trữ đánh giá từ khách hàng sau khi đơn chuyển trạng thái `DELIVERED`.

### Các Field:
- `orderId` (String): Mã đơn hàng (Primary key, mỗi đơn chỉ được đánh giá 1 lần)
- `customerId` (String): ID khách hàng đánh giá
- `rating` (Number - Int): Số sao (1 đến 5)
- `comment` (String): Nhận xét chi tiết
- `createdAt` (Number - Long): Thời gian đánh giá

### Ví dụ JSON:
```json
{
  "orderId": "ORD_889912",
  "customerId": "cust_tan_123",
  "rating": 5,
  "comment": "Món ăn nóng hổi, nước dùng đậm đà, giao hàng rất nhanh!",
  "createdAt": 1772493600000
}
```
