# Nền tảng StepWise V1.0

## Project Android

| Mục | Giá trị |
| --- | --- |
| Thư mục mở trong Android Studio | `StepWise/`, nơi có `settings.gradle.kts` và `gradlew.bat` |
| Module | `:app` tại `app/`, manifest tại `app/src/main/AndroidManifest.xml` |
| Application ID và namespace | `com.example.stepwise` |
| Launcher | `com.example.stepwise.LoginActivity`, khai báo `MAIN` và `LAUNCHER` từ chương 02A |
| Giao diện | Java, AppCompatActivity, XML, View Binding, theme Material 3 DayNight |
| Gradle Wrapper và AGP | Gradle 9.5.0, Android Gradle Plugin 9.3.3 |
| Java | Mã ứng dụng tương thích Java 11, tiêu chí JDK của Gradle daemon là 25 |
| Android SDK | compileSdk 37, targetSdk 37, minSdk 26 |
| Bản nghiệm thu | Debug, versionName `1.0`, versionCode `1` |

## Mở, build và kiểm tra trên từng máy

1. Mở thư mục `StepWise/` trong Android Studio và chờ Gradle Sync. Dùng cấu hình Gradle của project và JDK đáp ứng tiêu chí daemon. Kiểm tra bộ Android SDK của máy có platform 37 và các công cụ Gradle yêu cầu. Để Android Studio xác định SDK cục bộ trên từng máy.
2. Trong PowerShell tại gốc project, chạy các lệnh dưới đây. APK debug nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Xem báo cáo ký ngay trong terminal cục bộ và lấy SHA-1 của biến thể `debug` trên chính máy đó. Ghi nhận SHA-256 nếu dịch vụ tích hợp yêu cầu. Chứng thư debug của hai máy có thể khác nhau.

   ```powershell
   .\gradlew.bat :app:assembleDebug
   .\gradlew.bat :app:testDebugUnitTest
   .\gradlew.bat :app:signingReport
   ```

3. Chọn cấu hình Run `app` và máy ảo thử nghiệm của máy đang dùng. Bấm **Run**. Từ chương 02A, lần mở chưa có phiên hiển thị màn hình đăng nhập. Sau khi đăng nhập với tài khoản đã có hồ sơ, `MainActivity` giữ ba dòng của chương 01 “StepWise”, “Theo dõi vận động hằng ngày” và “Chưa có dữ liệu vận động”. Xem luồng đăng nhập và cách thử trong [FIREBASE-02A.md](FIREBASE-02A.md). Xoay ngang, xoay dọc, thoát bằng Back rồi mở lại từ launcher để kiểm tra chữ nằm trong vùng an toàn.
4. Chụp màn hình đầu của đúng bản dựng trên từng máy. Có thể dùng tên `01_mayA_man-hinh-dau.png` và `01_mayB_man-hinh-dau.png`. Ghi phiên bản Android, kết quả thực tế và lỗi nếu có. Nếu Run lỗi, xem Gradle Sync hoặc Build Output, xác nhận máy ảo đã boot rồi lọc Logcat theo `com.example.stepwise`. Che thông tin cá nhân khỏi minh chứng.

## Chuẩn bị cho các chương sau

- [ ] A xác nhận cả hai máy sẽ dùng cùng Firebase project và cùng bản đăng ký Android app với application ID `com.example.stepwise`.
- [ ] A và B chạy `signingReport` riêng, xác nhận SHA-1 debug của từng máy và SHA-256 nếu cần, rồi bổ sung vào cùng Android app khi tới bước cấu hình Firebase.
- [ ] A xác nhận Meta app dùng chung và đăng ký key hash debug tương ứng với chứng thư ký trên cả hai máy ở bước Facebook Login.
- [ ] A và B xác nhận tài khoản thử cho Google và Facebook, quyền tester trên Meta và khả năng thử tách dữ liệu giữa hai UID.
- [ ] B xác minh model `.tflite` và phiên bản thư viện theo Lab 5. Đối chiếu kiểu, kích thước đầu vào và đầu ra, tần số lấy mẫu, cửa sổ, chuẩn hóa và thứ tự ba nhãn đứng yên, đi bộ, chạy.

Giữ khóa, mật khẩu, thông tin tài khoản và cấu hình nhạy cảm ngoài tài liệu, log chia sẻ và ảnh nghiệm thu.

## Phân công và các điểm chờ nhóm duyệt

- **A** phụ trách cấu hình Firebase, lớp đọc/ghi dữ liệu và `MainActivity`. A ánh xạ dữ liệu buổi chạy vào nhánh của UID hiện tại và bảo đảm thao tác lưu lặp dùng cùng `runId`.
- **B** phụ trách cảm biến, service và model. B chuyển cho A `runId` ổn định, thời điểm bắt đầu, trạng thái, thời lượng hoạt động, quãng đường, số bước, nhịp bước, calo ước tính, thời lượng từng loại vận động và đường chạy giảm mẫu nếu đo được. Kiểu, đơn vị và trường có thể vắng được ghi trong [DATA-CONTRACT.md](DATA-CONTRACT.md).
- **Trước 04B, TRACK-02 và NOTI-04.** Nhóm cần chốt cách xử lý khi người dùng từ chối thông báo. Đề xuất xử lý ở luồng bắt đầu buổi chạy và service vị trí. Chặn bắt đầu khi thiếu quyền vị trí chính xác. Nếu chỉ thiếu quyền thông báo, giải thích rồi cho ghi khi đủ các điều kiện khác. Service vẫn phải tạo thông báo. Kiểm tra ghi và lưu buổi chạy trên máy thật trước khi duyệt. [Điểm cần duyệt](../StepWise-V1-Codex/stepwise-kit/DIEM-CAN-DUYET.md)
- **Trước 04A, STEP-03.** STEP-03 là P2, trong khi các yêu cầu P1 cần số bước theo ngày. Đề xuất xử lý mốc đếm ở phần cảm biến của B và dữ liệu theo ngày ở lớp đọc/ghi của A. Lấy mốc từ lần quan sát đầu tiên, ghi rõ khoảng đo được và để trống phần không có quan sát. Kiểm tra đổi ngày, khởi động lại và đồng bộ trước khi duyệt TC-11. [Điểm cần duyệt](../StepWise-V1-Codex/stepwise-kit/DIEM-CAN-DUYET.md)

## Git

Khi khảo sát chương 01, thư mục project chưa là Git repository. Sau khi duyệt, nhóm có thể tạo repo riêng tư cho source này, kiểm tra các tệp được bỏ qua rồi tạo bản gốc trên `main`. Tạo `dev` để tích hợp và dùng `feature/<tên-tính-năng>` từ `dev` cho từng phần việc. Mỗi người làm trên bản sao riêng. Nhóm quyết định thời điểm nối remote và đồng bộ.
