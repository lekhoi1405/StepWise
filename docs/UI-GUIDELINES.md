# Hệ thống giao diện StepWise V1.0

StepWise dùng Material 3 DayNight, Roboto hệ thống, một màu xanh rừng cho hành động chính và nền trung tính để làm nổi bật trạng thái và số liệu vận động. Android Views XML và View Binding là nền tảng dùng chung.

## Resource dùng chung

| Tệp | Nội dung |
| --- | --- |
| [colors.xml](../app/src/main/res/values/colors.xml) và [colors.xml ban đêm](../app/src/main/res/values-night/colors.xml) | Màu theo vai trò. Tên giống nhau ở hai chế độ, theme tự chọn theo hệ thống. |
| [dimens.xml](../app/src/main/res/values/dimens.xml) | Lề, khoảng cách, cỡ chữ, chiều cao dòng, chiều cao nút, vùng chạm và góc bo. |
| [themes.xml](../app/src/main/res/values/themes.xml) | Nối các vai trò StepWise với thuộc tính Material. |
| [styles.xml](../app/src/main/res/values/styles.xml) | Kiểu chữ, nút, thẻ, ô nhập, toolbar, chỉ báo tiến độ và hộp thoại. |
| [strings.xml](../app/src/main/res/values/strings.xml) | Nội dung hiển thị, thông báo lỗi và nhãn truy cập. |

Trong layout, ưu tiên `?attr/colorOnSurface`, `?attr/colorPrimary` và các thuộc tính Material theo vai trò. Dùng `@color/stepwise_…` trong theme, selector và drawable. Đặt giá trị màu trong `colors.xml` hoặc bản `values-night`, dùng `@dimen` cho kích thước thực tế. Hằng bố cục của Android như `match_parent`, `wrap_content` và `0dp` dùng để ràng buộc chiều rộng vẫn đọc trực tiếp.

### Cách đặt tên

- Màu dùng `stepwise_<vai_trò>`, chẳng hạn `stepwise_primary`, `stepwise_error_container`. Màu nhà cung cấp dùng `stepwise_google_…` và `stepwise_facebook_…`.
- Khoảng cách cơ bản dùng `space_4`, `space_8`, `space_12`, `space_16`, `space_24`, `space_32`. Kích thước có vai trò dùng tên như `touch_target` hoặc `corner_card`. Cỡ chữ và chiều cao dòng dùng `text_<vai_trò>` và `text_<vai_trò>_line`.
- Kiểu chữ dùng `TextAppearance.StepWise.<VaiTrò>`. Widget dùng `Widget.StepWise.<Component>.<BiếnThể>`. Kiểu góc bo dùng `ShapeAppearance.StepWise.<VaiTrò>`.
- Layout màn hình dùng `activity_<màn_hình>`. Khối dùng chung dùng `view_stepwise_<vai_trò>`. Icon dùng `ic_stepwise_<ý_nghĩa>`. Ảnh trong app dùng `stepwise_<nội_dung>`. ID phục vụ View Binding mô tả thao tác hoặc vai trò, chẳng hạn `retry_profile`.

## Màu, chữ và bố cục

| Vai trò | Sáng | Tối |
| --- | --- | --- |
| Nút chính, tiến độ | `#176449` / chữ `#FFFFFF` | `#83DDAF` / chữ `#082F21` |
| Nền màn hình, mặt thẻ | `#F6F8F4` / `#FFFFFF` | `#111914` / `#1A251E` |
| Chữ chính, chữ phụ | `#15231C` / `#44564B` | `#E9F2EB` / `#B5C8BB` |
| Điểm nhấn khi đạt mục tiêu | `#CBEA82` / chữ `#203209` | Cùng cặp màu |
| Lỗi, cảnh báo | `#A12632` / `#9B4F14` | `#FFB4B7` / `#FFC57D` |

Cỡ chữ và chiều cao dòng lần lượt là Display 32/40 sp, Title 24/32 sp, Section 18/26 sp, Body 16/24 sp, Label 14/20 sp và Metric 36/44 sp. Đặt đơn vị cạnh số liệu. Dùng vùng chạm từ 48 dp, lề ngang 16 dp, lề dọc 24 dp, chiều rộng tối đa 480 dp cho nội dung Login và Main. [Dimen ngang](../app/src/main/res/values-land/dimens.xml) giảm lề dọc xuống 16 dp và giảm chiều cao ảnh để ưu tiên hành động. Góc bo 12 dp cho nút và ô nhập, 16 dp cho thẻ, 24 dp cho thẻ nổi bật và hộp thoại.

Biểu tượng một màu 24 dp là mặc định. Thao tác và trạng thái quan trọng có chữ đi kèm. Giữ insets của Activity, cho nội dung cuộn khi màn hình nhỏ, xoay ngang hoặc tăng cỡ chữ. Bản hiện tại đi theo chế độ sáng/tối của hệ thống. Công tắc tùy chọn trong app thuộc `SET-01`.

## Chọn component

| Nhu cầu | Dùng |
| --- | --- |
| Hành động chính hoặc phụ | `Widget.StepWise.Button.Primary` cho thao tác chính. `Widget.StepWise.Button.Secondary` cho thao tác phụ như đăng xuất. |
| Đăng nhập | `Widget.StepWise.Button.Provider.Google` và `.Facebook`. Hai nút cùng chiều rộng và có nhãn tiếng Việt. Google dùng dấu G chính thức. Facebook dùng biểu tượng do SDK cung cấp và màu nhận diện riêng. [Nhận diện nút Google](https://developers.google.com/identity/branding-guidelines) · [SDK Facebook](https://github.com/meta/facebook-android-sdk) |
| Chữ, header và ô nhập | Các `TextAppearance.StepWise` theo vai trò, `view_stepwise_wordmark` cho đầu trang đơn giản, `Widget.StepWise.Toolbar` cho header có nút quay lại và thao tác. Dùng `Widget.StepWise.TextInput` với Material `TextInputLayout` và `TextInputEditText`, đặt nhãn, đơn vị và lỗi tại ô. |
| Thẻ và tiến độ | `Widget.StepWise.Card` cho nội dung, biến thể `.Hero` và `.Status` cho khối nổi bật và trạng thái. Dùng `Widget.StepWise.Progress` làm spinner khi chờ. Vòng tiến độ của Dashboard nhận giá trị đo được khi nghiệp vụ sẵn sàng. |
| Loading, Empty và Error | Dùng chung cấu trúc [view_stepwise_status.xml](../app/src/main/res/layout/view_stepwise_status.xml). Main kết nối tiêu đề, nội dung, icon và nút qua View Binding. Cho phép thử lại khi lỗi có thể khôi phục. Một số đo 0 và một giá trị chưa biết cần được hiển thị khác nhau. Khi đổi phiên, ẩn trạng thái gắn với người dùng trước. |
| Xác nhận | `MaterialAlertDialogBuilder` dùng `ThemeOverlay.StepWise.Dialog` qua theme. Có tiêu đề rõ, nhãn thao tác cụ thể và nút hủy khi có thể quay lại. |

Hai màn hình hiện dùng lại [wordmark](../app/src/main/res/layout/view_stepwise_wordmark.xml) và [khối ảnh](../app/src/main/res/layout/view_stepwise_runner_hero.xml). Ảnh chạy bộ [stepwise_runner_hero.png](../app/src/main/res/drawable-nodpi/stepwise_runner_hero.png) được tạo bằng ImageGen tích hợp với nội dung sau.

> Use case: photorealistic-natural. Asset: landscape photograph in the top hero card of StepWise, a Vietnamese recreational running app. Create a polished editorial sports photograph of a single adult runner in an evergreen lightweight running jacket and charcoal running shorts jogging away from the camera on a gently curving paved path through lush, quiet trees, with subtle morning mist and warm early light. Wide horizontal 2:1 crop, runner centered slightly right, sized so head and knees are well within middle 60% height, strong natural composition readable at mobile size. Deep forest green and muted sage with cream highlights, restrained and believable, real fabric and path texture. No words, symbols, brand marks, interface, graphic overlays, or watermark.

## Quy trình khi thêm hoặc thay đổi màn hình

Trang chính sử dụng một thanh điều hướng dưới cùng gồm Trang chủ, Mục tiêu, Thời tiết, Bắt đầu chạy, Lịch sử, Hồ sơ và Cài đặt; mỗi màn hình chính làm nổi mục đang chọn. Hồ sơ lần đầu không hiển thị thanh điều hướng để bảo toàn luồng thiết lập. Nút chat nổi chỉ xuất hiện trên Trang chủ sau khi phiên và hồ sơ đã sẵn sàng. Khi rời biểu mẫu sửa hồ sơ bằng thanh điều hướng, người dùng xác nhận nếu muốn bỏ các thay đổi chưa lưu. Các màn hình phụ giữ nút quay lại và các thao tác hiện có.

Các lối vào phụ có thể dùng `Widget.StepWise.Chip.Action`, tự xuống dòng trên màn hẹp. Nội dung chat dùng nền phân biệt người dùng và AI; không dựa riêng vào màu để nhận biết nguồn. Màn theo dõi và lịch sử dùng lại `RouteView` vẽ tuyến bằng Canvas, không có bản đồ nền. Biểu đồ bước và `BarChartView` giữ logic hiển thị hiện có.

1. Mở [UI-SCREEN-MAP.md](UI-SCREEN-MAP.md), tìm chương và ảnh tham chiếu tương ứng. Chỉ hiện điều hướng và hành động khi chức năng phụ thuộc đã có.
2. Tìm widget, kiểu chữ và khối trạng thái có sẵn. Tạo biến thể trong `styles.xml` khi một quy tắc có thể được dùng lại. Tạo `<include>` khi nhiều màn hình chia sẻ cùng bố cục. Giữ logic xác thực, tải và lưu ở nơi đã quản lý.
3. Khi đổi resource chung, đối chiếu mọi màn hình đang dùng resource đó và cập nhật giá trị theo vai trò cho cả sáng và tối. Thay đổi đáng kể về theme, bảng màu hoặc hành vi điều hướng cần nhóm xác nhận.
4. Đối chiếu ảnh ở chế độ sáng và tối, màn hẹp, xoay ngang và chữ lớn. Kiểm tra vị trí hành động chính, nhãn có thể đọc hết, vùng bấm, nền thanh hệ thống và các trạng thái dữ liệu. Chụp lại màn hình đã chạy khi giao diện khác ảnh tham chiếu và ghi rõ quyết định.
5. Khi ghi nghiệm thu, ghi bản dựng, thiết bị, trạng thái và thao tác đã thử. Ảnh tham chiếu luôn mang nhãn “chưa triển khai”. Kết quả từ Firebase Emulator Suite chỉ phản ánh các ca đã chạy trên môi trường kiểm thử.

## Điều chỉnh UI theo mobile-design

Ưu tiên số bước và thông tin đo được ở đầu trang chủ; giữ toàn bộ cảnh báo và lối vào chức năng. Nhóm số liệu chạy và chi tiết buổi trong các thẻ chung, duy trì thanh điều hướng một hàng và chat nổi. Tiêu đề phần có ngữ nghĩa hỗ trợ trình đọc màn hình; trạng thái bất đồng bộ được thông báo nhẹ nhàng. Chỉ đánh dấu tiêu đề thật, không đánh dấu các giá trị số là tiêu đề. Form và nút tiếp tục dùng resource Material của StepWise. Xác minh điều hướng, chữ lớn, màn hẹp, hai chế độ và các trạng thái trước khi nghiệm thu.

## Cập nhật điều hướng và mục tiêu

Điều hướng chính gồm Trang chủ, Mục tiêu, Thời tiết, Bắt đầu chạy ở giữa, Lịch sử, Hồ sơ và Cài đặt trong một hàng; các màn phụ giữ Back. Nút chat nổi nằm trên nội dung có vùng cuộn dự phòng. Mục tiêu có tab Ngày/Tuần; cập nhật có hiệu lực sau xác nhận Firebase. Lịch chờ cũ vẫn hiện và có thể hủy riêng. Chat và nhận xét AI xin đồng ý một lần trong tiến trình cho UID hiện tại; mô tả rõ phạm vi dữ liệu.

## Điều hướng và màn chạy cập nhật

Bảy lối vào dùng icon và nhãn trên một hàng: Trang chủ, Mục tiêu, Thời tiết, Chạy, Lịch sử, Hồ sơ, Cài đặt. Thanh không cuộn ngang; trên màn 320dp, sáu đích hai bên có vùng chạm hẹp hơn 48dp do phải hiển thị đồng thời cả bảy mục. Trang chủ không lặp nút chạy. Màn chạy hiển thị mục tiêu bước, quãng đường và calo cùng trạng thái từng nguồn; chỉ cộng GPS buổi đang chạy khi xác định được cùng UID và không trùng buổi đã lưu. Chi tiết lịch sử cho phép chủ động tải nền bản đồ; luôn giữ bản vẽ dự phòng và ghi công nhà cung cấp.
