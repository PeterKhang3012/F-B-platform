Link video:https://drive.google.com/drive/folders/1umcPYF6nqjUIuLT8J1RytKqeUK87AHpr
Link github:https://github.com/PeterKhang3012/F-B-platform
# D2C F&B Platform

Nền tảng đặt món và điều phối giao hàng tự động, thực hiện trong học phần Phát triển ứng dụng di động, HK1/2026–2027. Dự án phục vụ quy trình của một quán ăn, từ lúc khách chọn món đến khi nhận hàng, đánh giá hoặc đặt lại đơn.

## Tổng quan đề tài

- **Khách hàng** xem thực đơn, chọn kích cỡ và topping, ghi chú từng món, áp dụng voucher, xem phí giao hàng và đặt đơn. Sau khi đặt, khách có thể theo dõi tiến độ, xem thông tin tài xế, đánh giá và đặt lại đơn đã giao.
- **Chủ quán** quản lý thực đơn, voucher, giờ hoạt động và trạng thái nhận đơn. Chủ quán có thể xác nhận hoặc từ chối đơn, xem ghi chú cho bếp, xác nhận đóng gói và gọi tài xế.
- **Máy chủ Express** cung cấp API HTTP/JSON dùng chung cho hai vai trò và lưu trạng thái vào tệp JSON. Ứng dụng Android dùng Kotlin, Jetpack Compose và Room để lưu giỏ hàng trên thiết bị.
- **Vận chuyển và thông báo** dùng Lalamove Sandbox khi có khóa API và Firebase Cloud Messaging (FCM) khi có cấu hình gửi. Ví thử nghiệm mô phỏng thanh toán và hoàn tiền. Chuyến trên Lalamove Sandbox hiện có số tiền thu hộ bằng 0 đồng.

Xem [yêu cầu đề tài](docs/idea.md) và [hướng dẫn nghiệp vụ Chủ quán](docs/owner-workflow.md).

## Cài đặt

1. Cài **Node.js 22 trở lên** và **Android Studio** tương thích với Android Gradle Plugin 9.4.1. Dùng JDK tích hợp của Android Studio cho Gradle. Mã nguồn Android đặt mức tương thích Java 17.
2. Trong Android Studio, mở thư mục gốc của dự án, đồng bộ Gradle và cài **Android SDK Platform 35**. Tạo một thiết bị trong **Device Manager** để chạy Android Emulator. Ứng dụng hỗ trợ Android API 24 trở lên.
3. Mở terminal tại thư mục gốc và cài thư viện cho máy chủ.

   ```bash
   npm --prefix backend ci
   ```

### Cấu hình tích hợp tùy chọn

Để chạy thử luồng đặt món cục bộ, có thể bỏ qua bước này và dùng dịch vụ vận chuyển giả lập. Để bật Lalamove Sandbox hoặc gửi thông báo qua FCM, tạo tệp `backend/.env` và điền các biến cần dùng.

```dotenv
LALAMOVE_API_KEY=<api-key-sandbox>
LALAMOVE_API_SECRET=<api-secret-sandbox>
FCM_SERVICE_ACCOUNT_FILE="D:/firebase/service-account.json"
```

- Điền cả hai biến Lalamove khi bật Sandbox. Có thể đặt `LALAMOVE_MARKET` và `LALAMOVE_SERVICE_TYPE` nếu tài khoản Sandbox dùng thị trường hoặc dịch vụ khác mặc định `VN` và `MOTORCYCLE`.
- Đường dẫn trong `FCM_SERVICE_ACCOUNT_FILE` trỏ tới tệp JSON của tài khoản dịch vụ thuộc cùng dự án Firebase với `app/google-services.json`. Ứng dụng cần được cấp quyền thông báo trên thiết bị nếu phiên bản Android yêu cầu.
- Lưu khóa API, mật khẩu tùy chỉnh và tệp tài khoản dịch vụ ngoài kho mã nguồn. Khởi động lại máy chủ sau khi sửa `backend/.env`.

## Chạy dự án

### 1. Khởi động máy chủ Express

Từ thư mục gốc, chạy lệnh sau và giữ terminal mở.

```bash
npm --prefix backend start
```

Mở [http://127.0.0.1:8787/health](http://127.0.0.1:8787/health) trên máy tính để kiểm tra. Máy chủ trả về `{"ok":true}` khi hoạt động.

### 2. Chạy ứng dụng Android

Trong Android Studio, chọn cấu hình `app`, chọn Android Emulator và nhấn **Run**. Bản debug mặc định truy cập Express qua `http://10.0.2.2:8787`, là địa chỉ để trình giả lập truy cập máy tính đang chạy Express.

| Vai trò | Tài khoản mẫu | Mật khẩu mẫu |
| --- | --- | --- |
| Khách hàng | `tan.customer@gmail.com` | `123456` |
| Chủ quán | `coba_owner` | `khang-demo` |

Nếu đã đặt `OWNER_PASSWORD` trong `backend/.env`, dùng mật khẩu đó cho Chủ quán. Có thể chạy cùng ứng dụng trên hai thiết bị giả lập để theo dõi đồng thời hai vai trò.

### 3. Thử luồng đặt món

1. Đăng nhập vai trò **Chủ quán**, mở cửa quán, vào **Thực đơn**, tạo nhóm và thêm món có ít nhất một kích cỡ.
2. Đăng nhập vai trò **Khách hàng**, thêm món vào giỏ, nhập địa chỉ giao và đặt đơn. Nếu đang dùng Lalamove Sandbox, cấu hình điểm lấy hàng của quán, lấy báo giá và chọn **Thanh toán Online Sandbox**. Nếu ứng dụng không tìm được tọa độ từ địa chỉ, nhập vĩ độ và kinh độ tại màn hình thanh toán.
3. Bên **Chủ quán**, mở **Đơn & Bếp**, xác nhận và đóng gói đơn rồi chọn **Gọi Shipper**. Bên **Khách hàng**, mở đơn để xem tiến độ. Có thể dùng một đơn Online Sandbox mới để thử nhánh từ chối và hoàn tiền khi đơn còn chờ xác nhận.

Dữ liệu được lưu mặc định trong `backend/owner-state.json` khi chạy bằng lệnh trên. Dùng `OWNER_STATE_FILE` để chỉ định tệp khác khi cần một bộ dữ liệu thử riêng. Đặt `OWNER_SEED_ORDERS=0` trước lần khởi động đầu tiên với tệp mới để bỏ qua các đơn mẫu. Để giữ lịch sử và số dư ví thử nghiệm, tiếp tục dùng cùng tệp trạng thái và cùng bản cài ứng dụng phía khách.

### Kiểm thử

Từ thư mục gốc, chạy kiểm thử máy chủ và build bản Android debug.

```bash
npm --prefix backend test
bash ./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Trên Windows, dùng `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest` thay cho lệnh Gradle ở trên.

## Cây thư mục

```text
F-B-platform/
├── app/                                  # Ứng dụng Android
│   ├── build.gradle.kts
│   ├── google-services.json              # Cấu hình Firebase cho ứng dụng
│   └── src/
│       ├── main/
│       │   ├── java/com/example/d2cplatform/
│       │   │   ├── data/
│       │   │   │   ├── local/             # Room và giỏ hàng
│       │   │   │   ├── model/             # Mô hình dữ liệu
│       │   │   │   ├── remote/            # API HTTP/JSON và FCM
│       │   │   │   └── repository/        # Xử lý dữ liệu ứng dụng
│       │   │   └── ui/
│       │   │       ├── customer/         # Giao diện Khách hàng
│       │   │       └── owner/            # Giao diện Chủ quán
│       │   └── res/                      # Tài nguyên Android
│       ├── test/                         # Kiểm thử đơn vị
│       └── androidTest/                  # Kiểm thử trên thiết bị
├── backend/                              # Máy chủ Node.js / Express
│   ├── start.mjs                         # Đọc cấu hình môi trường và khởi động
│   ├── server.mjs                        # API, xử lý đơn và lưu trạng thái
│   ├── domain.mjs                        # Quy tắc trạng thái đơn và lịch quán
│   ├── lalamove.mjs                      # Tích hợp Lalamove Sandbox
│   ├── shipping.mjs                     # Các bộ kết nối vận chuyển
│   ├── integrations.mjs                 # Thông báo và tích hợp hoàn tiền
│   ├── vouchers.mjs                     # Điều kiện và cách tính giảm giá
│   ├── *.test.mjs                        # Kiểm thử máy chủ
│   └── package.json
├── docs/
│   ├── idea.md                           # Mục tiêu và yêu cầu chức năng
│   ├── owner-workflow.md                 # Luồng Chủ quán và tích hợp
│   └── schema.md                         # Tài liệu thiết kế dữ liệu
├── gradle/                               # Gradle Wrapper và phiên bản thư viện
├── gradlew
├── gradlew.bat
└── README.md
```
