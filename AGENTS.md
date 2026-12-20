# Hướng dẫn làm việc với StepWise V1.0

- Trước khi sửa, đọc đầy đủ [QUY-UOC.md](StepWise-V1-Codex/stepwise-kit/QUY-UOC.md) và đúng file chương người dùng giao trong thư mục [stepwise-kit](StepWise-V1-Codex/stepwise-kit).
- Bám sát đặc tả StepWise V1.0. Tra [dac-ta-goc.txt](StepWise-V1-Codex/stepwise-kit/dac-ta-goc.txt) khi cần đối chiếu, giữ đúng phạm vi và mức ưu tiên đã chốt.
- Giữ nguyên các chức năng đã được nghiệm thu. Bảo toàn thay đổi có sẵn của nhóm và chỉ chỉnh phần kết nối tối thiểu nếu chương hiện tại yêu cầu.
- Giữ nền tảng Java, XML, AppCompatActivity, View Binding và Material. Giữ cấu hình Gradle phù hợp của project. Mọi thay đổi công nghệ cần có chỉ định của người dùng.
- Mọi thành viên và agent làm giao diện phải đọc [UI-GUIDELINES.md](docs/UI-GUIDELINES.md) và [UI-SCREEN-MAP.md](docs/UI-SCREEN-MAP.md) trước khi sửa. Dùng theme StepWise, màu theo vai trò, dimen, kiểu chữ và component chung. Không tự tạo theme hoặc bảng màu khác cho màn hình riêng.
- Đối chiếu màn hình mới với [ảnh tham chiếu](docs/ui-reference/reference) và các màn đã chạy trong [ảnh nghiệm thu UI](docs/ui-reference/implemented). Khi thay resource chung, kiểm tra các màn hình dùng nó trong chế độ sáng/tối, khung nhỏ, chữ lớn và xoay màn hình. Ghi rõ ảnh tham chiếu và kết quả chạy APK trong báo cáo.
- Ưu tiên Java đơn giản, dễ đọc, dễ giải thích. Chỉ thêm lớp, thư viện hoặc cấu trúc khi chương đang làm thực sự cần.
- Dùng Gradle Wrapper và chạy kiểm thử phù hợp trước khi đánh dấu hoàn thành. Ghi rõ phần đã kiểm chứng, phần chưa thử và các điều kiện còn thiếu.
- Báo cáo theo [MAU-NGHIEM-THU.md](StepWise-V1-Codex/stepwise-kit/MAU-NGHIEM-THU.md) rồi dừng ở chương được giao để nhóm nghiệm thu. Chỉ làm chương tiếp theo khi có giao việc mới.
- Chỉ commit, merge hoặc push khi người dùng giao rõ việc đó.
