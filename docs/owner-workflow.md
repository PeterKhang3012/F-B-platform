# Phần Chủ quán và backend (phân công v2)

Khang phụ trách 9 chức năng và 9 video demo, mỗi video tối đa 2 phút (1.1, 1.2, 3.1, 3.2, 3.3, 3.4, 4.1, 4.2, 5.2). Khang chuẩn bị dữ liệu mẫu và viết phần báo cáo Chủ quán, Bếp, Vận chuyển để ghép bản cuối. Tân phụ trách toàn bộ voucher (màn hình Chủ quán, kiểm tra phía server và áp mã), báo giá, thanh toán, hoàn tiền và đăng ký thiết bị FCM.

Cùng một app Android. Màn hình đầu có nút **Chủ quán**. Luồng Khách hàng có thể thêm điểm vào riêng trong cùng module `app/`.

## Chạy demo

Từ thư mục gốc, dùng Node.js 22 trở lên.

```bash
cd backend
npm ci
OWNER_DEMO=1 npm start
```

Mở bản debug trên Android Emulator. Chọn **Chủ quán**, giữ địa chỉ `http://10.0.2.2:8787` và dùng mật khẩu demo `khang-demo`. Với thiết bị nối ADB, có thể chạy `adb reverse tcp:8787 tcp:8787` và dùng địa chỉ `http://127.0.0.1:8787`. Bản release yêu cầu HTTPS.

Backend tự tạo hai đơn demo khi chưa có file dữ liệu. Mọi thay đổi được lưu trong `backend/owner-state.json` khi chạy theo hướng dẫn trên. Có thể chỉ định `OWNER_STATE_FILE` trỏ đến một file mới để chạy lại từ dữ liệu ban đầu.

Để thử mục 1, giữ backend đang chạy trong lúc đổi vai trò. Trong **Chủ quán → Thực đơn**, tạo nhóm rồi thêm món vào nhóm đó, nhập ít nhất một size (ví dụ `Thường=0, Lớn=10000`). Có thể bỏ trống topping hoặc nhập `Thêm chả=5000`; thêm `=hết` để tắt riêng topping. Vai trò **Khách hàng** đọc cùng menu qua `GET /menu` và tự tải lại khi mở thực đơn. Nếu backend chưa kết nối, app hiển thị menu mẫu và khóa chỉnh thực đơn/voucher phía Chủ quán.

Trong **Chủ quán → Voucher**, đặt loại giảm, đơn tối thiểu, ngày cuối còn hạn (giờ Việt Nam) và giới hạn lượt dùng. Ở **Khách hàng → Thanh toán**, nhập mã để backend kiểm tra trên tổng tiền món. Trong chế độ demo, backend tính một lượt khi app xác nhận đặt đơn với voucher. Để kiểm tra hết lượt, đặt giới hạn là 1, đặt đơn một lần rồi thử áp mã lại. Khi tắt demo, việc ghi nhận lượt qua `/vouchers/redeem` cần token tích hợp từ backend tin cậy; không đưa token vào app. Khi app đang kết nối Express ở chế độ demo, đơn và lượt dùng voucher được lưu cùng lúc trên server.


```bash
# Từ thư mục gốc
npm --prefix backend test
bash ./gradlew :app:assembleDebug :app:testDebugUnitTest
```

## Kịch bản kiểm tra

| Mã | Kịch bản demo |
|---|---|
| 1.1 | Tạo ba nhóm Món chính, Món thêm, Thức uống. Thêm món và đối chiếu dữ liệu ở API menu hoặc màn hình Khách khi đã tích hợp. |
| 1.2 | Tạo Bún riêu với `Thường=0, Lớn=10000` và topping `Thêm chả=5000`. Đánh dấu món hết hàng hoặc nhập `Thêm chả=5000=hết` để chỉ tắt topping. |
| 3.1 | Mở Chủ quán khi có đơn mới. Đưa app xuống nền để nghe chuông tiếp tục. Quay lại xác nhận và kiểm tra đơn chuyển sang đang chuẩn bị. |
| 3.2 | Kiểm tra dòng món có size, topping và cảnh báo màu vàng **Dị ứng đậu phộng**. |
| 3.3 | Từ chối đơn online với lý do Hết chả cá. Kiểm tra lý do, yêu cầu hoàn tiền và kết quả khi backend thanh toán phản hồi. |
| 3.4 | Bật chế độ bận 15 phút, thử chặn đơn, kiểm tra lịch tuần và ngoại lệ theo ngày. |
| 4.1 | Đóng gói đơn COD rồi gọi shipper. Kiểm tra hai địa chỉ, tiền thu hộ và ghi chú. Với đơn đã thanh toán online, số tiền thu hộ là 0. |
| 4.2 | Kiểm tra tên, SĐT và biển số tài xế trả từ mock hoặc webhook sandbox. |
| 5.2 | Mô phỏng bốn bước giao. Kiểm tra màn hình quán cập nhật và cảnh báo cho đơn đang giao từ phút 45 kể từ lúc tạo đơn. |

Để thử **3.1** mà không có đơn mẫu đổ chuông sẵn, khởi động demo với `OWNER_SEED_ORDERS=0` và `OWNER_STATE_FILE` trỏ tới một file mới. Tạo menu thử và chọn **Cài đặt → Mở cửa**. Mở cả hai vai trò trên hai emulator kết nối cùng Express. Sau khi Chủ quán đăng nhập, Foreground Service kiểm tra đơn mỗi 3 giây, kể cả khi đưa app Quán xuống nền. Khách đặt đơn sẽ xuất hiện ở **Đơn & Bếp**. Bấm **Xác nhận** thì chuông ngừng khi hết đơn chờ và app Khách đang mở sẽ hiện “Quán đang chuẩn bị món” qua API cục bộ.

Để thử **3.4**, dùng **Cài đặt** để mở, đóng hoặc chọn bận **15 phút, 30 phút, 1 giờ, 1 ngày**. Khi hết bận, server áp dụng lại chế độ trước đó. Chọn **Áp dụng lịch hoạt động** để dùng lịch tuần và ngày đặc biệt, tính theo giờ Việt Nam. Có thể đóng cửa cả ngày hoặc đặt một khung giờ mở. Nút **Dùng lịch tuần** bỏ lịch riêng của ngày đó. Server từ chối đơn mới khi quán đang bận hoặc đóng.

## Hợp đồng tích hợp với phần Khách hàng

Các đường dẫn `/integration/*` dành cho backend tin cậy và dùng `Authorization: Bearer <INTEGRATION_TOKEN>`. Giữ token trên server. Luồng đăng nhập mẫu chỉ có một tài khoản quán. Hệ thống dùng chung cần xác thực theo tài khoản và phân quyền theo quán, khách và đơn.

| API | Dữ liệu |
|---|---|
| `GET /integration/menu` | Hồ sơ và trạng thái quán, nhóm món, món, `sizes`, `toppings`, giá và cờ `available`. Mỗi lựa chọn có `name` và `surcharge`. Topping có thêm `available`. Hồ sơ quán có `latitude` và `longitude`. |
| `POST /integration/orders` | Nhận đơn đã được backend Khách kiểm tra và tính tiền. Trạng thái ban đầu là `PENDING`. Gửi lại cùng `id` trả về đơn đã lưu. |
| `GET /integration/orders/{id}` | Trạng thái, lý do từ chối, tài xế và trạng thái hoàn tiền. Backend Khách cần kiểm tra chủ sở hữu trước khi trả thông tin cho app. |
| `GET /integration/events` | Sự kiện trạng thái và hoàn tiền. Mỗi sự kiện có `id` để xử lý trùng. |
| `POST /integration/orders/{id}/refund` | Nhận kết quả `{"status":"REFUNDED"}` hoặc `{"status":"FAILED"}` sau khi xử lý hoàn tiền. |

Ví dụ dữ liệu tạo đơn từ backend Khách.

```json
{
  "id": "checkout-123",
  "payment": "COD",
  "paid": false,
  "total": 80000,
  "address": "25 Lê Lợi, TP.HCM",
  "note": "Gọi trước",
  "lines": [
    { "name": "Bún riêu", "size": "Lớn", "toppings": ["Thêm chả"], "quantity": 1, "note": "Không hành" }
  ]
}
```

Đơn online cần `payment: "ONLINE"` và `paid: true` sau khi xác nhận thanh toán, kèm `paymentReference` để hoàn tiền. Có thể gửi thêm `deliveryCoordinates: {latitude, longitude}` và `customerToken` (FCM token do backend Khách lấy từ khách đặt đơn). Cần chốt cấu trúc giá từng dòng và ID món/size/topping với Tân cho tính tiền và đặt lại đơn.

## Chạy Lalamove Sandbox trực tiếp

Bật backend bằng `npm --prefix backend start` từ thư mục gốc. `npm start` đọc `backend/.env` nếu file có mặt. Giữ `LALAMOVE_API_KEY` và `LALAMOVE_API_SECRET` chỉ trong file này hoặc biến môi trường của backend. Git bỏ qua `.env`. Khi có cả hai giá trị, Express gọi **Lalamove Sandbox** trực tiếp. Có thể đặt `LALAMOVE_MARKET` (mặc định `VN`) và `LALAMOVE_SERVICE_TYPE` (mặc định `MOTORCYCLE`) theo dịch vụ được cấp trong Portal. Khi chưa đặt key, luồng vận chuyển demo tiếp tục hoạt động với MockProvider.

1. Trong app Chủ quán, vào **Cài đặt → Sửa địa chỉ lấy hàng**, điền địa chỉ, vĩ độ, kinh độ và số điện thoại của điểm lấy thử nghiệm. Mở cửa quán và tạo món trong thực đơn.
2. Trong app Khách bản debug, thêm món rồi vào **Thanh toán**. Nhập địa chỉ, tên, số điện thoại và ghi chú. Nếu Android không tìm được tọa độ, nhập vĩ độ và kinh độ bằng dấu phẩy, ví dụ `10.7769, 106.7009`. Nhãn **Báo giá Lalamove Sandbox** xác nhận phí và khoảng cách đã lấy từ API. Dùng **Lấy lại báo giá** nếu giá đã hết hạn.
3. Đặt đơn với **Thanh toán Online Sandbox**. Đây là ví demo của app. Luồng Sandbox trực tiếp hiện tạo chuyến **không thu hộ**. Bên Quán, bấm **Xác nhận → Đóng gói → Gọi Shipper**. Backend lưu mã chuyến. Nếu phải báo giá lại và phí đổi, cần xác nhận phí mới với khách. Nếu kết quả tạo chuyến không rõ, kiểm tra Lalamove Portal trước khi thử lại để tránh tạo trùng.
4. Backend kiểm tra các chuyến đang giao định kỳ. Để nhận webhook ngay, đặt một giá trị ngẫu nhiên dài cho `LALAMOVE_WEBHOOK_SECRET` và đăng ký URL HTTPS công khai dạng `https://<host>/shipping/lalamove/<secret>` trong Portal. Chỉ công khai đường dẫn webhook cần thiết. Sau khi nhận webhook, backend đọc lại trạng thái và chi tiết tài xế từ Lalamove. Mốc nào xuất hiện phụ thuộc vào dữ liệu thị trường và loại xe trả về.
5. Với push, cấu hình `FCM_SERVICE_ACCOUNT_FILE` trỏ tới file tài khoản dịch vụ của cùng Firebase project với app. Sau khi đăng nhập ở vai trò Khách, cấp quyền thông báo. App gửi device token và dùng kênh `order_updates` có rung. Sau khi chuyến giao thành công, dùng **Lịch sử đơn** để đánh giá hoặc đặt lại. Lịch sử Express được khôi phục trên cùng bản cài app và cùng file dữ liệu backend.

[Xem tài liệu Lalamove API](https://developers.lalamove.com/)

## Kiểm thử từ chối đơn và hoàn tiền demo

Trong app Khách đã kết nối Express, kiểm tra ví trong tab **Tài khoản**, đặt một đơn bằng **Thanh toán Online Sandbox** rồi dùng **Chủ quán → Đơn & Bếp → Mới → Từ chối** trước khi xác nhận đơn. Nhập lý do để app Khách hiển thị ngay ở màn hình theo dõi. Express trừ tiền khi đặt và hoàn đúng số tiền đó vào ví demo khi từ chối. Gửi lại cùng yêu cầu không cộng tiền lần nữa. Ví theo bản cài app và file dữ liệu Express, nên có thể khởi động lại cả hai để kiểm tra số dư. Đơn COD chưa thu tiền chỉ có lý do từ chối. Dùng đơn online mới tạo bằng bản này để kiểm thử ví, vì đơn cũ hoặc đơn từ API tích hợp chưa có khoản trừ ví trong Express.

## Cấu hình tích hợp thật

- **Vận chuyển.** Đặt `SHIPPING_PROVIDER` là `ahamove` hoặc `lalamove`, `SHIPPING_ADAPTER_URL` (HTTPS), `SHIPPING_ADAPTER_TOKEN` và `SHIPPING_WEBHOOK_SECRET`. Adapter nhận `provider`, `orderId`, `pickupAddress`, `deliveryAddress`, `pickupCoordinates`, `deliveryCoordinates`, `cod`, `note`, cùng header `Idempotency-Key` theo mã đơn. Adapter trả `shipmentId` và có thể trả `driver: {name, phone, plate}`. Adapter đối tác xác thực webhook gốc rồi chuyển trạng thái về `POST /shipping/webhook` với bearer `SHIPPING_WEBHOOK_SECRET`, `shipmentId`, `status` và tùy chọn `driver`. Luồng v2 là `PENDING → CONFIRMED → PACKED → FINDING_DRIVER → DRIVER_ARRIVED → PICKED_UP → DELIVERING → DELIVERED`, với `REJECTED` khi từ chối đơn mới. Webhook `DRIVER_ASSIGNED` cập nhật thông tin tài xế trong `FINDING_DRIVER`. Mapping và thông tin bắt buộc theo AhaMove/Lalamove cần chốt theo nhà cung cấp và sandbox.
- **FCM.** Đặt `FCM_SERVICE_ACCOUNT_FILE` trỏ tới file tài khoản dịch vụ có quyền gửi FCM. Backend gửi thông báo tới `customerToken` đã lưu trên đơn. Phần Khách cần tạo notification channel `order_updates` có rung, xin quyền thông báo và cung cấp token hợp lệ.
- **Hoàn tiền.** Đặt `REFUND_CALLBACK_URL` (HTTPS) và `REFUND_CALLBACK_TOKEN`. Hàm của Tân nhận `orderId`, `eventId`, `amount`, `paymentReference` và header `Idempotency-Key`. Phản hồi 2xx xác nhận đã nhận yêu cầu, sau đó báo kết quả qua API refund ở trên.
- **Triển khai dùng chung.** Cần chốt Firebase Authentication/Firestore với nhóm nếu chọn stack trong bảng phân công. Backend hiện chạy một tiến trình Node.js/Express với file JSON và phiên đăng nhập trong bộ nhớ, phù hợp demo và tích hợp cục bộ. Cấu hình mật khẩu bằng `OWNER_PASSWORD` ngoài chế độ demo và giữ khóa tích hợp ngoài Git.
