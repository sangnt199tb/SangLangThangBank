package com.example.hydro.data.onboarding

import com.example.hydro.data.api.DocumentInfo

/**
 * Các văn bản khách phải đọc và đồng ý khi mở tài khoản, theo phiên bản đang hiệu lực ở server (D0).
 * Đặc tả: docs/design/hop-dong-mo-tai-khoan.md (repo ebank-system)
 */
data class OnboardingDocuments(
    /** Điều khoản và điều kiện sử dụng dịch vụ. */
    val terms: DocumentInfo,
    /** Thông báo và đồng ý xử lý dữ liệu cá nhân. */
    val privacy: DocumentInfo,
    /** Bản mẫu hợp đồng mở tài khoản (luồng VNeID: chưa có dữ liệu công dân). */
    val contractSample: DocumentInfo,
) {
    companion object {
        const val TERMS = "TERMS"
        const val PRIVACY = "PRIVACY"
        const val CONTRACT_SAMPLE = "CONTRACT_SAMPLE"

        /** null nếu thiếu văn bản nào hoặc văn bản không có phiên bản. */
        fun from(documents: List<DocumentInfo>): OnboardingDocuments? {
            fun find(type: String) = documents.firstOrNull { it.type == type && !it.version.isNullOrBlank() }
            return OnboardingDocuments(
                terms = find(TERMS) ?: return null,
                privacy = find(PRIVACY) ?: return null,
                contractSample = find(CONTRACT_SAMPLE) ?: return null,
            )
        }
    }
}

/** Hợp đồng có thông tin khách (7a): nội dung PDF, mã băm gửi lại ở API 8, phiên bản. */
class ContractPdf(val bytes: ByteArray, val sha256: String, val version: String)
