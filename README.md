# KTuongFX (Android)

Ứng dụng xem phim (Kotlin + Jetpack Compose + Media3) dùng chung Worker/D1 với bản web.

Tính năng v1.0: trang chủ (hero lướt hết, tải dần), tìm kiếm (phim + diễn viên), lịch chiếu, tài khoản (đăng nhập,
yêu thích, lịch sử), trang phim có tab Các tập / Diễn viên / Thư viện, dịch overview từng tập bằng AI rồi lưu,
badge Song ngữ, trình phát có phụ đề tuỳ chỉnh kiểu Netflix (cỡ chữ, màu, nền, viền, vị trí, lệch thời gian),
tốc độ phát, tự đề xuất "Tập tiếp theo".

Build: GitHub Actions chạy `gradle assembleRelease` (R8 bật, ký bằng khoá debug để cài trực tiếp).
