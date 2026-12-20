# Firebase, Google và cách ly tài khoản

## Cấu hình Firebase trên hai máy

1. Mở đúng project Firebase dùng chung. Vào **Project settings → General → Your apps**, chọn Android app đã đăng ký với package `com.example.stepwise`. Hai máy sử dụng cùng bản đăng ký Android này.
2. Trên từng máy, chạy `./gradlew.bat :app:signingReport` tại gốc project. Trong mục **Variant debug**, lấy SHA-1 của máy đó và thêm vào **SHA certificate fingerprints** cho Android app. Có thể thêm SHA-256 debug cùng máy nếu dịch vụ yêu cầu. Giữ kết quả báo cáo ký trên máy làm việc.
3. Vào **Authentication → Sign-in method**, bật **Google**, chọn email hỗ trợ của project và lưu. Xác nhận Web client ID trong cấu hình Google là loại **Web application**. Google Services Gradle plugin dùng OAuth client loại `3` của Android app trong JSON để tạo `default_web_client_id`. OAuth client Android gắn package và SHA-1 của máy dùng để kiểm tra chữ ký. [Firebase Authentication cho Google trên Android](https://firebase.google.com/docs/auth/android/google-signin)
4. Vào **Realtime Database**. Nếu project thử chưa có database, chọn **Create Database**, chọn vùng phù hợp và **Start in locked mode**. Đối chiếu database thuộc cùng Firebase project. Chạy bộ test Rules cục bộ trước. Khi nhóm cho phép dùng trên project thử, vào tab **Rules**, dán nội dung [database.rules.json](../database.rules.json), xem lại quyền rồi mới **Publish**. Rules chỉ cấp quyền đọc và ghi ở `users/{uid}` cho chủ sở hữu. [Thiết lập Realtime Database](https://firebase.google.com/docs/database/android/start)
5. Tải lại `google-services.json` từ Android app đã chọn, sau khi hoàn tất Google provider, SHA và Realtime Database. Thay tệp cục bộ tại `app/google-services.json` trên từng máy. Kiểm tra package, Web OAuth client và trường `project_info.firebase_url` khớp endpoint Realtime Database trong Console. Nếu tải lại vẫn thiếu trường, kiểm tra database và Android app có thuộc cùng project. Giữ nội dung JSON, email và thông tin ký ngoài report và ảnh chia sẻ. [Cách Google Services xử lý tệp cấu hình](https://firebase.google.com/docs/android/google-services-plugin-and-file)
6. Gradle Sync và chạy `./gradlew.bat :app:assembleDebug :app:testDebugUnitTest`. Chọn máy ảo có Google Play services hoặc thiết bị thử đã được phép. Thiếu Web client ID sẽ hiện thông báo cấu hình tại màn hình đăng nhập. Thiếu URL Realtime Database sau khi đăng nhập sẽ hiện thông báo riêng và vẫn có thể đăng xuất.

## Phiên và bộ nhớ đệm

- `LoginActivity` kiểm tra phiên Firebase hiện tại. Nút Google gọi Credential Manager. Firebase Authentication xác thực credential Google. Người dùng hủy chọn tài khoản vẫn ở Login. Lỗi đăng nhập cho phép thử lại.
- `MainActivity` chỉ mở cho phiên có người dùng. Lớp `UserDatabase` bật disk persistence trước lần tạo database reference đầu tiên và chỉ đọc hồ sơ ở `users/{uid}/profile`, lấy UID từ Firebase Auth. Hồ sơ có sẵn dẫn đến giao diện chương 01. Hồ sơ được xác nhận chưa tồn tại dẫn đến trạng thái trung gian chờ chương 03. Khi đọc lỗi hoặc chờ quá 10 giây, app hiện **Thử lại** và **Đăng xuất**.
- Khi đăng xuất, app ẩn giao diện theo phiên cũ, gỡ lắng nghe Auth, vô hiệu hóa kết quả đọc đến trễ, kết thúc phiên Firebase và yêu cầu Credential Manager xóa trạng thái credential. Android xóa ngăn xếp Activity cũ, nên Back từ Login đưa người dùng ra khỏi app. Cache đĩa do SDK quản lý, được truy cập theo đường dẫn UID hiện hành. Bước 02A chỉ đọc hồ sơ. Kiểm tra lại việc dừng service trước khi đổi UID ở chương 08, khi đã có service. [Offline cache của Realtime Database](https://firebase.google.com/docs/database/android/offline-capabilities)

## Kiểm thử trên từng máy

| Mã | Thao tác | Kết quả mong đợi |
| --- | --- | --- |
| AUTH-01 / TC-01 Google | Khi chưa có phiên, bấm Google, hủy trình chọn. Bấm lại, chọn tài khoản thử A. | Hủy xong vẫn ở Login. Chọn A tạo phiên Firebase và hiển thị trạng thái phù hợp hồ sơ của A. |
| AUTH-01 lỗi mạng | Ngắt mạng trong một lượt đăng nhập từ trạng thái đã đăng xuất, sau đó bật mạng và thử lại. | App giữ màn hình Login, báo lỗi và cho thử lại. |
| AUTH-03 | Khi A đã đăng nhập, đóng app rồi mở lại. Lặp lại sau khi A đã đăng xuất. | Phiên còn hiệu lực đưa A về màn hình theo hồ sơ. Sau đăng xuất, mở lại ở Login. |
| AUTH-04 | Từ màn hình của A, bấm Đăng xuất rồi Back. Mở app lại, bấm Google. | Back rời Login. Mở lại không thấy dữ liệu A và có thể chọn tài khoản. |
| AUTH-05 / TC-02 | Sau A, đăng nhập B trên cùng thiết bị. Trong môi trường thử, kiểm tra Rules bằng tài khoản B với đường dẫn hồ sơ A. | Giao diện chỉ dùng dữ liệu của B. Rules từ chối cả đọc và ghi vào nhánh A. Chủ sở hữu vẫn đọc và ghi được nhánh của mình. |
| Lỗi đọc hồ sơ | Dùng phiên thử đã đăng nhập, không có hồ sơ đã lưu trong cache, rồi mất mạng hoặc gặp từ chối quyền đọc. | Hiện lỗi và **Thử lại**. Khôi phục kết nối hoặc sửa cấu hình quyền trong môi trường thử rồi chạy lại. |

Mỗi máy ghi bản dựng, phiên bản Android và kết quả của từng vế. Chụp màn hình hủy, mở lại, đăng xuất và chuyển A sang B, che email và thông tin nhận dạng. Đính kèm kết quả Rules cho TC-02. Nếu lỗi trước khi trao đổi credential Firebase, kiểm tra Google Play services, Web client ID và SHA-1 debug. Nếu đăng nhập được nhưng đọc lỗi, đối chiếu endpoint, Rules và UID trong môi trường thử.

## Chạy Rules trên localhost

Dùng Node.js 22 trở lên và JDK 25 hiện có cho Firebase CLI. Các lệnh dưới đây chạy ở gốc project và sử dụng `demo-stepwise`, với Realtime Database Emulator chỉ lắng nghe trên loopback.

```powershell
Push-Location firebase-tests
npm.cmd ci
Pop-Location
npx.cmd --yes --package firebase-tools@16.0.1 firebase emulators:exec --project demo-stepwise --only database "node --test firebase-tests/database-rules.test.cjs"
```

Bộ test kiểm tra chủ sở hữu, truy cập chéo cả hai chiều, cập nhật nhiều đường dẫn có nhánh của UID khác, khách chưa đăng nhập và các đường dẫn ngoài phạm vi. Hai UID trong test là fixture của emulator. [Kiểm thử Firebase Security Rules](https://firebase.google.com/docs/rules/unit-tests)

## Chạy kiểm thử phiên trên máy ảo Android 17

Mở Firebase Auth và Realtime Database Emulator từ gốc project. Bài instrumentation dùng project `demo-stepwise` và hai tài khoản fixture của Auth Emulator. Kiểm thử mở lại phiên, đăng xuất, chuyển UID và thử đọc hồ sơ lại khi kết nối Realtime Database được khôi phục. Ca Google thật thực hiện theo bảng kiểm thử ở trên. [Kết nối Auth Emulator](https://firebase.google.com/docs/emulator-suite/connect_auth) · [Kết nối Realtime Database Emulator](https://firebase.google.com/docs/emulator-suite/connect_rtdb)

```powershell
npx.cmd --yes --package firebase-tools@16.0.1 firebase emulators:start --project demo-stepwise --only auth,database
```

Trong terminal khác, thay `emulator-5554` bằng mã máy ảo từ `adb devices`. Dùng `adb` từ Android SDK Platform-Tools. Ứng dụng và APK test đều cần được cài.

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5554 reverse --no-rebind tcp:9099 tcp:9099
adb -s emulator-5554 reverse --no-rebind tcp:9000 tcp:9000
adb -s emulator-5554 shell am instrument -w -e stepwiseLocalFirebase true -e class com.example.stepwise.LocalFirebaseSessionTest com.example.stepwise.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 reverse --remove tcp:9099
adb -s emulator-5554 reverse --remove tcp:9000
```

## Phiên bản Android

Google Services Gradle Plugin `4.6.0`, Firebase Android BoM `35.3.0`, AndroidX Credential Manager và Play Services adapter `1.6.0`, Google ID `1.1.1`. Gradle Wrapper `9.5.0`, AGP `9.3.3` và SDK `37/37/26` của chương 01 được giữ nguyên. [Thiết lập Firebase Android](https://firebase.google.com/docs/android/setup) · [AndroidX Credentials](https://developer.android.com/jetpack/androidx/releases/credentials)
