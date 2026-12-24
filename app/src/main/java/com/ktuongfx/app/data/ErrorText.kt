package com.ktuongfx.app.data

import java.io.IOException

/** Đổi lỗi kỹ thuật (mã HTTP, lỗi mạng...) thành câu dễ hiểu cho người xem. */
object ErrorText {
    const val OFFLINE = "Không có kết nối mạng. Kiểm tra Wi-Fi hoặc dữ liệu di động."
    const val BUSY = "Máy chủ đang bận, thử lại sau ít phút."
    const val GENERIC = "Có lỗi xảy ra, thử lại sau."

    fun of(e: Throwable?): String = when (e) {
        // HttpException là con của IOException nên phải xét trước.
        is HttpException -> when {
            e.code == 401 -> "Phiên đăng nhập đã hết hạn. Đăng nhập lại để tiếp tục."
            e.code == 403 -> "Bạn chưa có quyền thực hiện thao tác này."
            e.code == 404 -> "Không tìm thấy nội dung này."
            e.code == 429 -> "Bạn thao tác hơi nhanh, đợi một chút rồi thử lại."
            e.code >= 500 -> BUSY
            else -> GENERIC
        }
        is IOException -> OFFLINE
        else -> GENERIC
    }
}
