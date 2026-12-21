# ml/ · Bước 05A: huấn luyện mô hình nhận dạng hoạt động

Mục tiêu: mô hình TFLite nhỏ phân loại gia tốc kế điện thoại thành ba lớp: `still` (đứng yên), `walk` (đi bộ), `run` (chạy).

## Cách chạy
1. Mở Google Colab, chọn File → Upload notebook, tải `stepwise_05a_train.ipynb`.
2. Runtime → Run all. Nếu ô tải dữ liệu lỗi, tải bộ WISDM v1.1 thủ công, tải file lên Colab rồi chạy lại ô đó.
3. Cuối notebook sẽ tải về 6 tệp. Đặt vào thư mục `ml/` của repo (ngoài `app/src`).

## Tệp đầu ra
| Tệp | Dùng để |
|---|---|
| `stepwise_activity.tflite` | Mô hình. Bước 05B chép vào `app/src/main/assets/` |
| `labels.txt` | Thứ tự nhãn đầu ra: still, walk, run |
| `preprocessing.json` | Tần số, cửa sổ, thứ tự trục, đơn vị, mean và std chuẩn hóa, shape |
| `sample_io.json` | Một cửa sổ mẫu và xác suất kỳ vọng để đối chiếu với Java |
| `metrics.txt` | Báo cáo theo lớp và confusion matrix trên tập test |
| `split_users.json` | Danh sách người của train, val, test và seed |

## Quyết định đã chọn
- Tần số 20 Hz, cửa sổ 80 mẫu (4 giây), trượt 50%.
- Trục x, y, z theo thứ tự của Android, đơn vị m/s² gồm trọng lực.
- Gộp Sitting và Standing thành `still`. Upstairs và Downstairs bị bỏ khỏi huấn luyện.
- Tách người dùng thành train, val, test trước khi cắt cửa sổ. Chuẩn hóa chỉ học từ train.

## Kết quả của nhóm

- Ngày chạy: 20/12/2026. Phiên bản TensorFlow: 2.22.0.
- Tập test: 3850 cửa sổ từ những người không có trong tập train và val.
- Độ chính xác trên tập test: 0,986.

| Lớp | Precision | Recall | F1 | Số cửa sổ |
|---|---|---|---|---|
| still (đứng yên) | 0,998 | 0,998 | 0,998 | 429 |
| walk (đi bộ) | 0,972 | 0,999 | 0,986 | 1771 |
| run (chạy) | 1,000 | 0,970 | 0,985 | 1650 |

- Confusion matrix (hàng là nhãn thật, cột là dự đoán, thứ tự still, walk, run):
  `[[428, 1, 0], [1, 1770, 0], [0, 50, 1600]]`
- Nhận xét: lỗi chủ yếu là 50 cửa sổ chạy bị nhận thành đi bộ. Hai lớp còn lại gần như chính xác.
- Sai lệch lớn nhất giữa Keras và TFLite trên cùng một mẫu: 1.1368683772161603e-13.
- Hạn chế: dữ liệu WISDM thu khi điện thoại để trong túi, các cửa sổ chồng nhau 50%, nên kết quả này chưa thay thế bài thử trên người mới bằng điện thoại thật (ca TC-07 ở bước 05B).

## Lưu ý khi ghép vào app (05B)
- App phải lấy mẫu về 20 Hz, dùng đúng thứ tự trục, đúng đơn vị và đúng mean, std trong `preprocessing.json`.
- Nếu app báo lỗi phiên bản toán tử của TFLite, nâng phiên bản thư viện TFLite trong app cho tương thích với bản TensorFlow đã xuất mô hình.
- Kiểm tra điều kiện sử dụng của bộ WISDM trước khi dùng cho báo cáo hoặc nộp bài.
