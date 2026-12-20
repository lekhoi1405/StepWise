# Đăng nhập Facebook · Chương 02B

## Cấu hình trên máy làm việc

Ứng dụng dùng Facebook Login SDK `19.0.1` và Firebase Authentication của chương 02A. Trên mỗi máy, tạo `app/facebook.local.properties` theo mẫu dưới đây rồi Gradle Sync. Tệp này nằm trong `.gitignore`. Gradle đóng gói App ID và Client Token dưới dạng tài nguyên để SDK đọc.

```properties
appId=<Meta App ID>
clientToken=<Meta Client Token>
```

Nếu thiếu cấu hình cục bộ, nút Facebook bị vô hiệu hóa. App Secret được nhập tại nhà cung cấp Facebook trong Firebase Console. [Hướng dẫn SDK Meta](https://github.com/meta/facebook-android-sdk) · [Hướng dẫn Firebase Authentication](https://firebase.google.com/docs/auth/android/facebook-login)

## Đối chiếu Console

- Trong Meta App Dashboard, mở **App settings → Basic → Android**. Đối chiếu package `com.example.stepwise` và lớp khởi động `com.example.stepwise.LoginActivity`. Thêm key hash của từng chứng chỉ Debug thực sự dùng để cài APK. Mỗi máy có thể dùng một chứng chỉ khác. [Thiết lập Facebook Login trên Android](https://developers.facebook.com/docs/facebook-login/android/)
- Trong **Firebase Authentication → Sign-in method → Facebook**, đối chiếu App ID với ứng dụng Meta và kiểm tra nhà cung cấp đang bật. Sao chép đúng OAuth Redirect URI HTTPS Firebase hiển thị vào **Facebook Login → Settings → Valid OAuth Redirect URIs**. Với Chrome Custom Tabs, SDK 19.0.1 ưu tiên `fb<APP_ID>://authorize/` khi Android phân giải được URI tới `CustomTabActivity`. Manifest của StepWise khai báo bộ lọc này, còn SDK cung cấp callback dự phòng `fbconnect://cct.com.example.stepwise`. [Thiết lập nhà cung cấp Facebook](https://firebase.google.com/docs/auth/android/facebook-login) · [Cách SDK chọn callback](https://github.com/meta/facebook-android-sdk/blob/main/facebook-common/src/main/java/com/facebook/internal/CustomTabUtils.kt)
- Khi app Meta ở chế độ phát triển, tài khoản thử cần có quyền trên đúng Meta App. Kiểm tra trong **App roles** và xác nhận người thử đã chấp nhận lời mời trước khi đăng nhập. [Vai trò trong môi trường phát triển Meta](https://developers.secure.facebook.com/docs/apps/managing-development-cycle)

## Kiểm thử trên từng máy

Chạy `./gradlew.bat :app:assembleDebug :app:testDebugUnitTest`, rồi cài APK Debug trên thiết bị thử có trình duyệt hỗ trợ Custom Tabs hoặc ứng dụng Facebook.

| Ca | Thao tác | Kết quả mong đợi |
| --- | --- | --- |
| TC-01 Facebook, hủy | Bấm Facebook rồi đóng trình đăng nhập bằng Back. | Về Login, hiện thông báo hủy, hai nút hoạt động lại. |
| AUTH-02 / TC-01 Facebook | Chọn tài khoản thử có quyền. Đăng nhập, rồi đóng hẳn StepWise và mở lại. | Firebase tạo hoặc khôi phục phiên. Hiện màn hình phù hợp với hồ sơ của UID đang đăng nhập. |
| Lỗi tài khoản | Thử tài khoản Facebook chưa được cấp vai trò nếu app Meta đang ở chế độ phát triển. Nếu Firebase báo email đã dùng với phương thức khác, thử lại bằng phương thức cũ. | Luồng lỗi giữ Login và cho thử lại. App giữ nguyên tài khoản hiện có và không tự liên kết hai phương thức. |
| Lỗi mạng | Ngắt kết nối trong lượt đăng nhập Facebook, bật lại và thử lại. | Có thông báo hoặc trang lỗi từ trình xác thực. Về Login được và có thể bắt đầu lượt mới. |
| AUTH-04 và hồi quy Google | Đăng xuất phiên Facebook, bấm Back rồi mở StepWise. Thử hủy Google, sau đó đăng nhập Google. | Back rời Login. Phiên Google đi qua luồng Firebase và điều hướng theo hồ sơ của tài khoản Google. |

Ghi kết quả từng vế theo máy, phiên bản Android và bản APK. Chụp màn hình sau khi trở về StepWise và che thông tin tài khoản. Nếu lỗi trước khi trở về StepWise, đối chiếu vai trò Meta, package, key hash và trình duyệt. Nếu trở về Login với lỗi Firebase, đối chiếu Facebook provider, App ID và cấu hình Firebase trong Console. [Đặc tả 02B](../StepWise-V1-Codex/stepwise-kit/02B.md)

Nếu Chrome báo “URL đã cho không được cấu hình ứng dụng cho phép” và yêu cầu một nền tảng gốc hợp lệ, hãy mở cấu hình Android của đúng Meta App, đối chiếu package, lớp khởi động và key hash, rồi lưu lại trước khi mở một lượt Facebook mới. Giữ riêng cấu hình callback Android của SDK và OAuth Redirect URI HTTPS mà Firebase Console hiển thị. [Thiết lập Android của Meta](https://developers.facebook.com/docs/facebook-login/android/)
