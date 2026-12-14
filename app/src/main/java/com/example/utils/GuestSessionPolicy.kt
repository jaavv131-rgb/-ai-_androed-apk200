package com.example.utils

sealed interface GuestRateCheckResult {
    data class Allowed(val remainingInSession: Int) : GuestRateCheckResult
    data class RateLimited(
        val message: String,
        val waitSeconds: Int,
        val sessionCapReached: Boolean
    ) : GuestRateCheckResult
}

object GuestSessionPolicy {
    const val MAX_MESSAGES_PER_WINDOW = 6
    const val WINDOW_DURATION_MILLIS = 60_000L
    const val MAX_MESSAGES_PER_SESSION = 30

    fun parseTimestampsCsv(csv: String): List<Long> {
        if (csv.isBlank()) return emptyList()
        return csv.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .sorted()
    }

    fun serializeTimestampsCsv(timestamps: List<Long>): String {
        return timestamps.sorted().joinToString(",")
    }

    fun recordTimestampAndPrune(nowMillis: Long, current: List<Long>): List<Long> {
        val cutoff = nowMillis - WINDOW_DURATION_MILLIS
        return (current.filter { it > cutoff } + nowMillis).sorted()
    }

    fun evaluate(
        nowMillis: Long,
        recentTimestamps: List<Long>,
        totalSessionCount: Int
    ): GuestRateCheckResult {
        if (totalSessionCount >= MAX_MESSAGES_PER_SESSION) {
            return GuestRateCheckResult.RateLimited(
                message = "وصلت إلى الحد الأقصى للرسائل في جلسة الزائر ($MAX_MESSAGES_PER_SESSION رسالة). سجّل الدخول بحساب Google للمتابعة بلا حدود.",
                waitSeconds = 0,
                sessionCapReached = true
            )
        }
        val cutoff = nowMillis - WINDOW_DURATION_MILLIS
        val activeWindow = recentTimestamps.filter { it > cutoff }.sorted()
        if (activeWindow.size >= MAX_MESSAGES_PER_WINDOW) {
            val oldest = activeWindow.first()
            val waitSeconds = (((oldest + WINDOW_DURATION_MILLIS) - nowMillis + 999L) / 1000L)
                .toInt()
                .coerceAtLeast(1)
            return GuestRateCheckResult.RateLimited(
                message = "تم إرسال رسائل سريعة في وضع الزائر. يرجى الانتظار $waitSeconds ثانية أو تسجيل الدخول بحساب Google للاستخدام غير المحدود.",
                waitSeconds = waitSeconds,
                sessionCapReached = false
            )
        }
        val remaining = (MAX_MESSAGES_PER_SESSION - totalSessionCount).coerceAtLeast(0)
        return GuestRateCheckResult.Allowed(remainingInSession = remaining)
    }
}
