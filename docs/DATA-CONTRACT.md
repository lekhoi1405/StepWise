# Hợp đồng dữ liệu StepWise V1.0

Phạm vi theo mục “Một nơi lưu cho mỗi loại dữ liệu” trong [đặc tả gốc](../StepWise-V1-Codex/stepwise-kit/dac-ta-goc.txt). Năm tên nhánh lấy từ đặc tả. Chi tiết hồ sơ lần đầu đã chốt ở chương 03. Các trường và mã hóa của những phần còn lại là đề xuất để nhóm chốt trước khi viết model.

## Năm nhánh dưới `users/{uid}`

| Nhánh | Trường, kiểu và đơn vị đề xuất | Có thể vắng |
| --- | --- | --- |
| `profile` | `displayName` và `gender` là chuỗi, `ageYears` là số nguyên năm, `heightCm` và `weightKg` là số theo cm và kg, `activityLevel` và `displayUnit` là chuỗi lựa chọn, `aiSummaryAllowed` là boolean | Thông tin hồ sơ chưa được cung cấp để trống. Cờ đồng ý vắng nghĩa là chưa đồng ý. |
| `goals` | `goalId` là mã chuỗi, `metric` là chuỗi chọn bước, quãng đường hoặc calo, `targetValue` là số nguyên cho bước hoặc số cho mét và kcal, `period` là mã chu kỳ dạng chuỗi | Có thể chưa có mục tiêu. Mỗi mục tiêu đã lưu cần đủ mã, chỉ số, đích và kỳ. Nhập hoặc hiện theo km khi cần, lưu quãng đường theo mét. |
| `steps/{ngày}` | `stepCount` là số nguyên bước đo trong ngày, `sensorBaseline` là số nguyên bước tích lũy của cảm biến tại mốc | Có thể chưa có bản ghi ngày, số bước hoặc mốc nếu thiếu quan sát tin cậy. Giữ phạm vi đo khi chỉ quan sát được một phần ngày. |
| `runs/{runId}` | `startedAt` là số nguyên epoch milliseconds, `activeSeconds` là số nguyên giây hoạt động, `distanceMeters` là số mét, `stepCount` là số nguyên bước, `averageCadence` là số bước/phút, `estimatedCalories` là số kcal, `runningSeconds`, `walkingSeconds` và `standingSeconds` là số nguyên giây, `status` là chuỗi `draft` hoặc `finished`, `route` là danh sách giảm mẫu khoảng tối đa 500 điểm gồm vĩ độ và kinh độ dạng số theo độ thập phân | Mốc bắt đầu và trạng thái đi cùng bản ghi buổi chạy. Bản nháp có thể thiếu số liệu đang thu thập. Bản đã chốt có thể thiếu các chỉ số không đo hoặc không tính được, kể cả đường chạy. |
| `reviews/{kỳ}` | `text` là chuỗi nhận xét, `source` là chuỗi chọn AI hoặc luật, `createdAt` là số nguyên epoch milliseconds, `inputHash` là chuỗi mã nhận diện bộ số liệu đầu vào dùng để tránh tạo lại nhận xét | Có thể chưa có nhận xét cho kỳ. Bản ghi đã tạo cần nội dung, nguồn, thời điểm và mã số liệu đầu vào. |

## Hồ sơ lần đầu đã chốt ở chương 03

| Trường | Bắt buộc | Dữ liệu được lưu |
| --- | --- | --- |
| `displayName` | Có | Chuỗi 1–60 ký tự Unicode sau khi bỏ khoảng trắng ở hai đầu. |
| `activityLevel` | Có | `low` (Ít), `moderate` (Vừa) hoặc `high` (Nhiều). Người dùng tự chọn. |
| `ageYears` | Có thể bỏ qua | Số nguyên từ 1 đến 120. |
| `gender` | Có thể bỏ qua | `male` (Nam), `female` (Nữ) hoặc `other` (Khác). “Không cung cấp” để trường vắng. |
| `heightCm` | Có thể bỏ qua | Số từ 30 đến 270 cm. |
| `weightKg` | Có thể bỏ qua | Số từ 2 đến 500 kg. |

Các khoảng trên là giới hạn nhập của ứng dụng. Form chấp nhận dấu thập phân của locale hiện tại cho chiều cao và cân nặng, không dùng dấu phân nhóm, và lưu giá trị dưới dạng số. Trường bỏ qua được để vắng, bao gồm `displayUnit` và `aiSummaryAllowed` ở bước này.

Thiếu cân nặng thì chưa thể ước tính calo theo công thức V1. Thiếu chiều cao thì chưa thể ước tính chiều dài bước từ chiều cao. Tuổi và giới tính không tham gia các công thức V1 đã nêu. Mức vận động được lưu làm đầu vào cho mục tiêu ban đầu ở bước tương ứng. Hành động Lưu ở chương 03 chỉ tạo `users/{uid}/profile` nếu nhánh đó chưa có dữ liệu. Hồ sơ đã tồn tại và các nhánh anh em được giữ nguyên.

## UID, thời gian và tổng hợp

- Đọc và ghi dưới UID lấy từ phiên đăng nhập hiện tại. Chỉ cho chủ sở hữu truy cập nhánh tương ứng. Khi phiên đổi, gỡ lắng nghe, bỏ dữ liệu tạm theo UID cũ và bỏ qua callback đến trễ.
- Đề xuất key ngày `yyyy-MM-dd` và lưu thời điểm tuyệt đối dưới dạng epoch milliseconds. Dùng `Asia/Ho_Chi_Minh` khi tạo key và xác định kỳ. Tuần bắt đầu thứ Hai. Mỗi kỳ gồm mốc đầu và loại mốc cuối. Key nhận xét cần nhận biết loại kỳ, chẳng hạn `day_<ngày>`, `week_<thứ-hai>` và `month_<yyyy-MM>` (đề xuất).
- Sinh `runId` một lần khi bắt đầu, giữ qua vòng đời Activity và dùng cùng đường dẫn đến khi chốt. `draft` là buổi chưa chốt và có thể bỏ. `finished` là buổi đã chốt, đủ điều kiện đưa vào tổng hợp. Lần lưu lặp hoặc thử lại dùng cùng `runId`. Nếu bản ghi đã `finished`, thao tác lưu lại trả về bản ghi đó và giữ nguyên dữ liệu đã chốt.
- Tính lại tiến độ từ `steps` và các buổi `finished`. Để tránh cộng hai lần, cộng quãng đường GPS với quãng đường ước tính từ bước ngoài buổi chạy. Khi có dữ liệu cùng phạm vi đo, bước ngoài buổi bằng bước cả ngày trừ phần bước đã nằm trong các buổi được tính. Nếu thiếu đầu vào, giữ phần ước tính ở trạng thái chưa đủ dữ liệu.
- Trường chưa đo hoặc chưa tính được để vắng. Giá trị 0 chỉ dùng khi phép đo hoặc phép tính xác nhận kết quả bằng 0. Pace để vắng khi quãng đường thiếu hoặc bằng 0.
