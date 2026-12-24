# Sơ đồ màn hình StepWise V1.0

## Cập nhật phạm vi chat AI

Theo yêu cầu mới, trang chủ có lối vào Trò chuyện với AI và hiển thị lại nhận xét AI riêng. Chat trong bộ nhớ tiến trình, không lưu Firebase; cần đồng ý một lần cho mỗi tài khoản trong tiến trình và chỉ gửi câu hỏi hiện tại cùng số liệu tổng hợp. Chat có thể hiển thị đề xuất mục tiêu có cấu trúc hợp lệ; người dùng mở Mục tiêu để xem, chỉnh và xác nhận, không tự lưu. Dữ liệu vận động có thể chưa đầy đủ và đề xuất không phải tư vấn y tế cá nhân. Nhận xét theo luật vẫn giữ nguyên, nhận xét AI cũ được giữ và đọc lại. Phạm vi chatbot là thay đổi theo yêu cầu mới, không suy ra từ thiết kế V1 ban đầu.

Trang chủ bổ sung biểu đồ ngang bảy ngày gồm hôm nay; dấu thiếu khác 0 và số bước có thể chưa đủ ngày. Cài đặt có tùy chọn chủ động bật nhắc vận động và chọn giờ Việt Nam; WorkManager không bảo đảm đúng phút.

Hồ sơ cho phép tự nhập chiều dài bước theo mét hoặc điền ước tính từ chiều cao; ô trống khi sửa giữ giá trị đã lưu. Trang chủ hiển thị ước tính riêng từ bước đã quan sát, không cộng vào GPS. Màn Mục tiêu hỗ trợ điền trước đề xuất AI có cấu trúc và đơn vị hợp lệ và yêu cầu người dùng tự lưu; ứng dụng chưa xác minh được tính phù hợp y tế của giá trị đề xuất.

APK hiện có Login, Main và biểu mẫu hồ sơ lần đầu. Các khung dưới mục tham chiếu hướng dẫn cách trình bày tính năng ở các chương sau. Mã, mức ưu tiên, luồng xác thực và hợp đồng dữ liệu được lấy từ đặc tả V1.

## Điều hướng đã chốt

Cập nhật theo yêu cầu thiết kế lại: một thanh điều hướng gồm Trang chủ, Mục tiêu, Thời tiết, Chạy, Lịch sử, Hồ sơ và Cài đặt sau khi đã có hồ sơ; thanh không cuộn ngang; trên màn hẹp các vùng chạm có thể nhỏ hơn 48dp. Màn hồ sơ lần đầu tiếp tục là luồng thiết lập riêng. Nút chat nổi chỉ nằm trên Trang chủ; chat giữ điều hướng quay lại riêng; chạy, thời tiết và cài đặt có thanh điều hướng và nút Back. Bản vẽ cũ ở bên dưới phản ánh phương án ba mục trước đó.

```mermaid
flowchart TD
    Login["Login · 02A / 02B"] --> Check["Main · kiểm tra hồ sơ"]
    Check -->|"Chưa có hồ sơ"| Profile["Hồ sơ thể trạng lần đầu"]
    Check --> Ready["Đã có hồ sơ · khung vận động hiện tại"]
    Check -->|"Lỗi đọc"| Retry["Thử lại"]
    Retry --> Check
    Profile -->|"Lưu thành công"| Ready
    Profile -->|"Hủy trước khi lưu"| Exit["Thoát thiết lập · giữ phiên"]
    Exit -->|"Mở lại ứng dụng"| Check
    Ready -. khi 06B sẵn sàng .-> Today["Hôm nay"]
    Today <-->|Ba mục chính| Goals["Mục tiêu"]
    Today <-->|Ba mục chính| History["Lịch sử"]
    Goals <-->|Ba mục chính| History
    Today --> Run["Bắt đầu chạy"]
    Run --> Recap["Tóm tắt và lưu buổi chạy"]
    Recap --> Today
    Today --> Reviews["Nhận xét và gợi ý"]
    Today --> Header["Header"]
    Goals --> Header
    History --> Header
    Header -. khi PRO-06 sẵn sàng .-> EditProfile["Sửa hồ sơ"]
    Header --> Settings["Cài đặt, quyền riêng tư, giới thiệu"]
```

Activity hoặc màn hình phụ tiếp tục dùng điều hướng phù hợp với Java/XML và `Intent`. Ba mục chính và các mục trong header xuất hiện khi đích đã được triển khai. Màn ghi buổi chạy và tóm tắt thuộc một luồng riêng. Các trạng thái hiện tại của Main tiếp tục có nút Đăng xuất.

## Màn hình được triển khai trong APK

| Màn hình | Phạm vi | Minh chứng trên Pixel_5 |
| --- | --- | --- |
| Login | Google, Facebook, tiến độ, hủy, lỗi và xử lý phiên đã có từ 02A/02B. Luồng Facebook mở được Chrome và trả kết quả hủy. Đăng nhập Facebook vẫn chờ xử lý lỗi cấu hình Meta ghi nhận từ 02B. | [Sáng](ui-reference/implemented/login-light.png) · [Tối](ui-reference/implemented/login-dark.png) · [320 dp và chữ 150%](ui-reference/implemented/login-small-large-text.png) · [Xoay ngang](ui-reference/implemented/login-landscape.png) · [Hủy Google](ui-reference/implemented/login-google-cancel-light.png) · [Hủy Facebook](ui-reference/implemented/login-facebook-cancel-light.png) |
| Main | Kiểm tra hồ sơ, mở biểu mẫu cho tài khoản mới, hoặc hiện khung vận động cho tài khoản đã có hồ sơ. Có trạng thái lỗi đọc, Thử lại và Đăng xuất. | [Trống dữ liệu vận động](ui-reference/implemented/main-empty-activity-light.png) |
| Hồ sơ lần đầu | Biểu mẫu PRO-01–03 với hai thẻ theo ảnh tham chiếu. Ở màn hẹp hoặc chữ lớn, các ô ghép hàng chuyển thành một cột. Nút Lưu cuộn cùng biểu mẫu để còn truy cập được khi mở bàn phím. | [Sáng](ui-reference/implemented/chapter-03/profile-light.png) · [Tối](ui-reference/implemented/chapter-03/profile-dark.png) · [320 dp và chữ 150%](ui-reference/implemented/chapter-03/profile-compact.png) · [Nút Lưu trên màn hẹp](ui-reference/implemented/chapter-03/profile-compact-actions.png) · [Lỗi nhập](ui-reference/implemented/chapter-03/profile-loi-nhap.png) · [Mất mạng](ui-reference/implemented/chapter-03/profile-mat-mang.png) |
| Mục tiêu ngày | Có lối vào từ Main. Cho đặt, sửa, lên lịch xóa, hủy thay đổi chờ đối với bước, km và calo. Gợi ý ban đầu theo hồ sơ. Gợi ý theo 7 ngày chưa có đủ dữ liệu để thực hiện. | [Pixel_5 với tài khoản và dữ liệu thử trong Firebase Emulator Suite](ui-reference/implemented/goal-emulator.png) |
| Lịch sử buổi chạy | Danh sách buổi `finished`, chi tiết và tổng hợp ngày/tuần/tháng. Buổi được tính vào ngày bắt đầu theo giờ Việt Nam, kể cả khi qua nửa đêm. Số bước là phần đã quan sát. Quãng đường chỉ là phần GPS đã biết nếu chưa xác nhận được đầu vào và phạm vi đo. | [Tổng hợp với dữ liệu thử](ui-reference/implemented/his04-history-summary.png) · [Ảnh lịch sử trước HIS-04](ui-reference/implemented/history-list.png). |

Ảnh Login và Main ở [mốc UI Foundation](ui-reference/implemented) giữ kết quả lịch sử của chương 02. Ảnh hồ sơ dùng tài khoản thử của Firebase Emulator Suite, bao gồm [lỗi quyền đọc](ui-reference/implemented/chapter-03/profile-loi-doc-quyen.png) và [lỗi quyền lưu](ui-reference/implemented/chapter-03/profile-loi-luu-quyen.png). Khi đối chiếu ảnh, cuộn tới hành động trên màn hẹp hoặc xoay ngang và kiểm tra toàn bộ nhãn, vùng bấm và thanh điều hướng hệ thống.

## Ảnh thiết kế tham chiếu, chưa triển khai

| Màn hình | Bố cục và ranh giới nghiệp vụ |
| --- | --- |
| [Hôm nay / Dashboard](ui-reference/reference/dashboard.png) | Lời chào, vòng tiến độ giới hạn 100%, các chỉ số và hành động bắt đầu chạy. Thẻ số liệu tải độc lập. Nhận xét và đề xuất được nối ở 07. Biểu đồ bảy ngày và chuỗi ngày giữ mức P2. |
| [Hồ sơ thể trạng](ui-reference/reference/ho-so.png) | Thiết kế gốc của biểu mẫu. Thiết lập lần đầu đã có ở chương 03. Sửa hồ sơ, BMI và chiều dài bước giữ mức ưu tiên gốc. |
| [Theo dõi vận động](ui-reference/reference/theo-doi.png) | Quãng đường, thời gian, pace, nhịp bước và trạng thái nhận dạng. Luồng kết thúc đi tới tóm tắt và lưu. Tạm dừng, tuyến đường và xử lý GPS thuộc các mã P2 tương ứng. |
| [Lịch sử](ui-reference/reference/lich-su.png) | Danh sách và chi tiết chỉ số đã triển khai. Tổng hợp theo ngày, tuần, tháng, tuyến đường, lọc khoảng ngày, sửa/xóa, biểu đồ và xuất/chia sẻ chờ bước và ưu tiên tương ứng. |
| [Mục tiêu / Lịch tập](ui-reference/reference/lich-tap.png) | Tập trung trên mục tiêu bước, km và calo. Khung tuần dùng thứ Hai làm mốc. Minh họa mục tiêu tuần và nhắc vận động ở phạm vi P2, ngày nghỉ ở P3. Không có nghiệp vụ giáo án hoặc tự xếp lịch trong V1. |
| [AI Coach](ui-reference/reference/ai-coach.png) | Vùng nhận xét và gợi ý của AIR. Hiện nguồn AI hoặc luật, kỳ và thời điểm khi có dữ liệu. Dùng luật khi chưa đồng ý gửi số liệu hoặc khi AI lỗi. Chỉ xác nhận rõ ràng mới áp dụng mục tiêu, không có chatbot. |

Đối chiếu hình ảnh trước khi thêm màn mới và sau khi thay resource dùng chung. So sánh thứ tự thông tin, kiểu nút, vùng chạm, khoảng cách, chữ, insets và trạng thái dữ liệu. Ảnh tham chiếu dùng dấu gạch cho số liệu chưa có. Ảnh chụp APK không được dùng để nghiệm thu nghiệp vụ chưa triển khai.

[Đặc tả V1.0](../StepWise-V1-Codex/stepwise-kit/dac-ta-goc.txt) · [Hợp đồng dữ liệu](DATA-CONTRACT.md) · [UI Guidelines](UI-GUIDELINES.md) · [Đối chiếu cấu hình Facebook 02B](FACEBOOK-02B.md)

## Cập nhật màn chạy và bản đồ

Màn chạy bổ sung tiến độ mục tiêu ngày theo ba chỉ số với số liệu đã biết và chú thích phạm vi. Chi tiết lịch sử giữ tuyến Canvas; nút Xem nền bản đồ tải nền Maptoolkit qua MapLibre, có cảnh báo khu vực hiển thị và dự phòng khi lỗi. Không gửi tuyến sang Gemini.


## Bản ghép sau 485e278

Layout buổi chạy giữ nguyên từ commit 485e278. Các màn khác ưu tiên nội dung stash ffc1e26. `TrackGoalsController` được giữ trong source nhưng chưa nối vào màn chạy vì layout được chọn không có chỗ hiển thị tiến độ mục tiêu; cần nhóm quyết định vị trí trước khi bật chức năng này.

Mã đọc lịch sử cân nặng của 485e278 được giữ trong `ProfileActivity`, nhưng hồ sơ theo stash không có lối mở tương ứng. Tùy chọn giao diện sáng/tối trong layout cài đặt 485e278 cũng không có lối mở trong layout stash; cần nhóm quyết định vị trí nếu muốn dùng.
