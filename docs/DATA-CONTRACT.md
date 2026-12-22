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

Chiều dài bước tùy chọn lưu tại `users/{uid}/profile/strideMeters`, đơn vị mét, là số dương hữu hạn. Form cho nhập tay hoặc chủ động điền ước tính 0,415 lần chiều cao; để trống giữ nguyên giá trị cũ khi sửa. Trên trang chủ, ước tính từ bước đã quan sát hiển thị riêng và không cộng vào GPS. Chưa cộng bước ngoài buổi vào tổng vì nguồn hiện tại chưa chứng minh phạm vi quan sát trùng nhau. Rules trong repository cho phép chủ UID truy cập toàn nhánh; Rules đang triển khai thực tế chưa được kiểm chứng ở lượt này.

## UID, thời gian và tổng hợp

## Nhận xét AI và chat trong phiên

- Nhận xét luật cũ vẫn ở `reviews/day_<yyyy-MM-dd>` và `reviews/week_<yyyy-MM-dd>`; không chuyển đổi hay xóa bản cũ.
- Nhận xét Gemini ngày được lưu riêng tại `reviews/ai_day_<yyyy-MM-dd>`, gồm `text`, `source: ai`, `createdAt` và `inputHash`. Ngày theo Asia/Ho_Chi_Minh. Chỉ hiển thị bản có nguồn AI đúng.
- Trang chủ hiển thị lại nhận xét AI riêng bên cạnh nhận xét theo luật; bản cũ được giữ và đọc theo nguồn. Chat không đọc, ghi hoặc xóa các nhận xét AI; hội thoại chỉ lưu trong bộ nhớ tiến trình, tách theo UID và bị xóa khi phiên đăng nhập thay đổi.
- Mỗi lần gửi chat cần người dùng đồng ý. Gửi câu hỏi hiện tại, hồ sơ thể trạng có sẵn, mục tiêu ngày/tuần đang áp dụng, bước theo ngày và dữ liệu buổi chạy hoàn thành từ hôm nay đến sáu ngày trước theo giờ Việt Nam. Danh sách chi tiết tối đa 20 buổi gần nhất; tổng quãng đường đã biết dùng các buổi trong cả khoảng. Thiếu không phải 0; số liệu có thể chỉ quan sát một phần. Không gửi lịch sử chat, UID, email, tên hoặc tuyến GPS. Mục tiêu do AI đề xuất không tự ghi dữ liệu; người dùng tự thao tác tại màn Mục tiêu.
- Nhận xét AI hiện chỉ dùng số bước đã quan sát hôm qua, có thể chưa đủ ngày; chưa có căn cứ để so sánh đủ 7 ngày hoặc kiểm chứng ngưỡng mục tiêu. Các đề xuất số không đủ điều kiện được thay bằng thông báo chưa đủ dữ liệu. Nhận xét và chatbot chưa hoàn thành toàn bộ AIR-02, AIR-05, AIR-06 hoặc AIR-07. DASH-02 tiếp tục chỉ dùng phần quãng đường đã biết.
- Chat có thể hiển thị đề xuất AI khi cấu trúc, loại, kỳ, đơn vị và giá trị hợp lệ; dữ liệu quan sát có thể chưa đầy đủ và đề xuất không phải tư vấn y tế cá nhân. Form mục tiêu nhận đề xuất, chuyển km sang mét và đơn vị hiển thị; người dùng phải xem, chỉnh nếu muốn và tự xác nhận lưu. Các giới hạn an toàn theo đặc tả chưa được xác minh đầy đủ.

## Nhắc vận động cục bộ

- NOTI-01: người dùng chủ động bật và chọn giờ Việt Nam trong Cài đặt; WorkManager duy trì một lịch gần đúng mỗi ngày. Cấu hình lịch nằm cục bộ theo phiên và không ghi thêm nhánh Firebase. Worker kiểm tra UID hiện tại và quyền thông báo trước khi hiển thị nội dung chung; khi đăng xuất hoặc đổi UID, app hủy lịch và xóa cấu hình cục bộ.
- Hệ điều hành có thể trì hoãn hoặc làm lệch lịch; chưa coi kiểm thử giả lập là bằng chứng trên thiết bị thật.

## Mục tiêu ngày

- Dưới `users/{uid}/goals`, ID ổn định là `daily_steps`, `daily_distance` và `daily_calories`. Mỗi mục có `goalId`, `metric` (`steps`, `distance`, `calories`), `period` (`daily`) và `history/{yyyy-MM-dd}`.
- Mỗi bản ghi lịch sử có `state` là `active` hoặc `deleted`. Trạng thái `active` có `targetValue` dương theo đơn vị bước, mét hoặc kcal. Tra ngày bằng bản ghi gần nhất có ngày hiệu lực không sau ngày cần tra. Ngày trước mốc đầu tiên chưa có thông tin.
- Tạo lần đầu hoặc tạo lại sau khi xóa có hiệu lực hôm nay. Sửa hoặc xóa mục tiêu đang áp dụng có hiệu lực ngày mai. Lần sửa cuối cùng trong ngày thay bản chờ cùng ngày hiệu lực. Hủy thay đổi chờ xóa bản ghi ngày mai, không xóa lịch sử trước đó.
- Bản cũ không có `history` được giữ nguyên và hiển thị thông báo thiếu lịch sử. Ứng dụng chưa hỗ trợ chuyển đổi tự động bản cũ.
- Firebase `.info/serverTimeOffset` cho thời gian ước lượng, không bảo đảm đồng hồ tuyệt đối. Transaction đang chờ không được bảo đảm khôi phục sau khi tiến trình bị dừng. Rules hiện cho UID chủ ghi toàn nhánh và chưa ngăn client sửa lịch sử cũ.

## Mục tiêu tuần

- Dưới `users/{uid}/goals`, ba ID riêng là `weekly_steps`, `weekly_distance`, `weekly_calories`; gồm `goalId`, `metric`, `period: weekly` và `history/{yyyy-MM-dd}` theo ngày hiệu lực tại Việt Nam. Lưu bước, mét và kcal như mục tiêu ngày. Tuần tính từ thứ Hai đến trước thứ Hai tiếp theo.
- Tạo, sửa và xóa có hiệu lực ngay; mục tiêu gần nhất tiếp tục áp dụng ở tuần sau đến khi người dùng sửa hoặc xóa. Một ngày chỉ lưu trạng thái cuối; dữ liệu các ngày trước không bị sửa. Ngày trước lịch sử đầu tiên là không đủ thông tin.
- Tiến độ chỉ hiển thị phần đã ghi nhận và chưa kết luận đạt nếu thiếu phạm vi quan sát. Không cộng bước ngoài buổi vào quãng đường. Mục tiêu tuần được cập nhật bằng transaction tại chính ID, không ghi đè nhánh ngày/hồ sơ/buổi chạy; dữ liệu không đúng schema được giữ và từ chối sửa.
- Rules trong repository cho UID chủ đọc/ghi toàn nhánh nên cho phép các ID này, nhưng chưa kiểm tra Rules đang deploy thực tế. Client hiện chưa được Rules chặn sửa lịch sử; chưa deploy.

- Đọc và ghi dưới UID lấy từ phiên đăng nhập hiện tại. Chỉ cho chủ sở hữu truy cập nhánh tương ứng. Khi phiên đổi, gỡ lắng nghe, bỏ dữ liệu tạm theo UID cũ và bỏ qua callback đến trễ.
- Đề xuất key ngày `yyyy-MM-dd` và lưu thời điểm tuyệt đối dưới dạng epoch milliseconds. Dùng `Asia/Ho_Chi_Minh` khi tạo key và xác định kỳ. Tuần bắt đầu thứ Hai. Mỗi kỳ gồm mốc đầu và loại mốc cuối. Key nhận xét cần nhận biết loại kỳ, chẳng hạn `day_<ngày>`, `week_<thứ-hai>` và `month_<yyyy-MM>` (đề xuất).
- Sinh `runId` một lần khi bắt đầu, giữ qua vòng đời Activity và dùng cùng đường dẫn đến khi chốt. `draft` là buổi chưa chốt và có thể bỏ. `finished` là buổi đã chốt, đủ điều kiện đưa vào tổng hợp. Lần lưu lặp hoặc thử lại dùng cùng `runId`. Nếu bản ghi đã `finished`, thao tác lưu lại trả về bản ghi đó và giữ nguyên dữ liệu đã chốt.
- Tính lại tiến độ từ `steps` và các buổi `finished`. Để tránh cộng hai lần, cộng quãng đường GPS với quãng đường ước tính từ bước ngoài buổi chạy. Khi có dữ liệu cùng phạm vi đo, bước ngoài buổi bằng bước cả ngày trừ phần bước đã nằm trong các buổi được tính. Nếu thiếu đầu vào, giữ phần ước tính ở trạng thái chưa đủ dữ liệu.
- Trường chưa đo hoặc chưa tính được để vắng. Giá trị 0 chỉ dùng khi phép đo hoặc phép tính xác nhận kết quả bằng 0. Pace để vắng khi quãng đường thiếu hoặc bằng 0.

## Tổng hợp lịch sử theo kỳ

- HIS-04 dùng `Asia/Ho_Chi_Minh`, tuần từ thứ Hai đến trước thứ Hai kế tiếp và tháng theo lịch. Mỗi khoảng gồm đầu và loại cuối.
- Một buổi `finished` được tính một lần theo `runId` vào kỳ chứa ngày bắt đầu, kể cả buổi qua nửa đêm. Dữ liệu hiện tại chưa cho phép chia chính xác số liệu của buổi theo từng ngày.
- Số bước hiển thị là phần đã quan sát, chưa khẳng định đủ ngày. Khi thiếu số ngày trong kỳ, dữ liệu bước vẫn được đánh dấu chưa đầy đủ.
- Lớp tổng hợp chỉ cộng bước ngoài buổi khi nguồn gọi xác nhận cùng phạm vi đo, cung cấp chiều dài bước hợp lệ và đủ số bước ngày, số bước cùng quãng đường của các buổi liên quan. Các trường hiện có chưa chứng minh được điều kiện đó, nên màn Lịch sử hiển thị phần GPS đã biết và đánh dấu chưa đầy đủ.
- Mỗi nguồn bước và buổi chạy được đọc riêng. Nếu một nguồn lỗi, các chỉ số phụ thuộc nguồn đó báo lỗi và chỉ số từ nguồn còn lại được giữ. Thiếu calo không được thay bằng 0.
