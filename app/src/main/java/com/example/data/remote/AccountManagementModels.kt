package com.example.data.remote

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AccountProviderType(val providerId: String, val labelAr: String) {
    GOOGLE(GoogleAuthProvider.PROVIDER_ID, "حساب Google")
}

data class LinkedProviderInfo(
    val type: AccountProviderType,
    val providerId: String,
    val identifier: String?,
    val isLinked: Boolean
)

data class AccountSnapshot(
    val uid: String = "",
    val displayName: String = "",
    val username: String? = null,
    val email: String? = null,
    val emailVerified: Boolean = false,
    val photoUrl: String? = null,
    val avatarBase64: String? = null,
    val createdAtMillis: Long? = null,
    val lastSignInMillis: Long? = null,
    val minSessionEpoch: Long = 0L,
    val linkedProviders: List<LinkedProviderInfo> = emptyList()
)

class RecentLoginRequiredException(
    message: String = "يتطلب هذا الإجراء الحساس إعادة تأكيد هويتك عبر حساب Google."
) : IllegalStateException(message)

object AccountValidation {
    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._]{3,30}$")

    fun validateDisplayName(raw: String): Result<String> {
        val clean = raw.trim().replace(Regex("\\s+"), " ").take(80)
        return when {
            clean.length < 2 -> Result.failure(IllegalArgumentException("أدخل اسماً شخصياً لا يقل عن حرفين."))
            else -> Result.success(clean)
        }
    }

    fun validateUsername(raw: String): Result<Pair<String, String>> {
        val clean = raw.trim().removePrefix("@")
        return when {
            clean.length !in 3..30 ->
                Result.failure(IllegalArgumentException("يجب أن يكون اسم المستخدم بين 3 و30 حرفاً."))
            !USERNAME_REGEX.matches(clean) ->
                Result.failure(IllegalArgumentException("اسم المستخدم يقبل أحرفاً إنجليزية وأرقاماً والنقطة (.) والشرطة السفلية (_) فقط."))
            clean.startsWith(".") || clean.endsWith(".") || clean.contains("..") ->
                Result.failure(IllegalArgumentException("لا يمكن أن يبدأ اسم المستخدم بنقطة أو ينتهي بها أو يحتوي على نقطتين متتاليتين."))
            else -> Result.success(clean to clean.lowercase(Locale.ROOT))
        }
    }

    fun formatAccountDate(timestampMillis: Long?): String {
        if (timestampMillis == null || timestampMillis <= 0L) return "غير متوفر"
        val fmt = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("ar"))
        return fmt.format(Date(timestampMillis))
    }

    fun mapAuthException(error: Throwable): String {
        return when (error) {
            is RecentLoginRequiredException -> error.message ?: "يرجى إعادة المصادقة عبر Google."
            is FirebaseAuthRecentLoginRequiredException ->
                "يتطلب هذا التغيير إعادة تأكيد هويتك عبر حساب Google."
            is FirebaseAuthUserCollisionException ->
                "حساب Google هذا مرتبط بالفعل بحساب آخر."
            is FirebaseAuthInvalidCredentialsException ->
                "بيانات اعتماد Google غير صالحة أو منتهية الصلاحية."
            is FirebaseTooManyRequestsException ->
                "عدد المحاولات كبير مؤقتاً. انتظر قليلاً ثم أعد المحاولة."
            is FirebaseNetworkException ->
                "تعذر الاتصال بالشبكة. تحقق من الإنترنت وحاول مجدداً."
            is FirebaseAuthException -> when (error.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "تسجيل الدخول عبر Google غير مفعّل في إعدادات المشروع."
                "ERROR_USER_DISABLED" ->
                    "تم تعطيل هذا الحساب."
                else -> error.localizedMessage ?: "تعذر إتمام المصادقة عبر Google (${error.errorCode})."
            }
            else -> error.localizedMessage ?: "حدث خطأ غير متوقع."
        }
    }
}
