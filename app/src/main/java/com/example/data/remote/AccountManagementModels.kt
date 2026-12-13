package com.example.data.remote

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AccountProviderType(val providerId: String, val labelAr: String) {
    GOOGLE(GoogleAuthProvider.PROVIDER_ID, "حساب Google"),
    EMAIL_PASSWORD(EmailAuthProvider.PROVIDER_ID, "البريد الإلكتروني وكلمة المرور"),
    PHONE(PhoneAuthProvider.PROVIDER_ID, "رقم الهاتف (SMS)")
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
    val phoneNumber: String? = null,
    val phoneVerified: Boolean = false,
    val photoUrl: String? = null,
    val avatarBase64: String? = null,
    val createdAtMillis: Long? = null,
    val lastSignInMillis: Long? = null,
    val minSessionEpoch: Long = 0L,
    val linkedProviders: List<LinkedProviderInfo> = emptyList(),
    val pendingNewEmail: String? = null
) {
    val activeLinkedCount: Int
        get() = linkedProviders.count { it.isLinked }
}

class RecentLoginRequiredException(
    message: String = "يتطلب هذا الإجراء الحساس إعادة تأكيد هويتك الآن (كلمة المرور الحالية أو حساب Google)."
) : IllegalStateException(message)

class AccountCollisionException(
    val providerType: AccountProviderType,
    val conflictingIdentifier: String?,
    message: String
) : IllegalStateException(message)

object AccountValidation {
    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._]{3,30}$")
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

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

    fun validateEmail(raw: String): Result<String> {
        val clean = raw.trim().lowercase(Locale.ROOT)
        return when {
            clean.isBlank() || clean.length > 120 || !EMAIL_REGEX.matches(clean) ->
                Result.failure(IllegalArgumentException("أدخل عنوان بريد إلكتروني صحيحاً."))
            else -> Result.success(clean)
        }
    }

    fun validatePasswordChange(
        newPassword: String,
        confirmPassword: String,
        currentPassword: String? = null
    ): Result<String> {
        return when {
            newPassword.length < 8 ->
                Result.failure(IllegalArgumentException("يجب أن تتكون كلمة المرور الجديدة من 8 أحرف على الأقل."))
            newPassword.length > 128 ->
                Result.failure(IllegalArgumentException("كلمة المرور طويلة جداً."))
            newPassword != confirmPassword ->
                Result.failure(IllegalArgumentException("كلمتا المرور غير متطابقتين."))
            !currentPassword.isNullOrEmpty() && newPassword == currentPassword ->
                Result.failure(IllegalArgumentException("كلمة المرور الجديدة يجب أن تختلف عن الحالية."))
            else -> Result.success(newPassword)
        }
    }

    fun canUnlinkProvider(
        linkedProviders: List<LinkedProviderInfo>,
        targetProviderId: String
    ): Result<Unit> {
        val target = linkedProviders.firstOrNull { it.providerId == targetProviderId && it.isLinked }
            ?: return Result.failure(IllegalStateException("هذه الوسيلة غير مرتبطة بالحساب حالياً."))
        val activeCount = linkedProviders.count { it.isLinked }
        if (activeCount <= 1) {
            return Result.failure(
                IllegalStateException(
                    "لا يمكن فصل ${target.type.labelAr} لأنها وسيلة تسجيل الدخول الوحيدة المتبقية للحساب."
                )
            )
        }
        return Result.success(Unit)
    }

    fun formatAccountDate(timestampMillis: Long?): String {
        if (timestampMillis == null || timestampMillis <= 0L) return "غير متوفر"
        val fmt = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("ar"))
        return fmt.format(Date(timestampMillis))
    }

    fun mapAuthException(error: Throwable): String {
        return when (error) {
            is RecentLoginRequiredException -> error.message ?: "يرجى إعادة المصادقة قبل متابعة هذا التغيير."
            is AccountCollisionException -> error.message ?: "وسيلة الدخول هذه مرتبطة بحساب آخر بالفعل."
            is FirebaseAuthRecentLoginRequiredException ->
                "يتطلب هذا التغيير إعادة التحقق من هويتك الآن (تأكيد كلمة المرور أو حساب Google)."
            is FirebaseAuthUserCollisionException ->
                "هذه الوسيلة (البريد أو الرقم أو حساب Google) مرتبطة بالفعل بحساب آخر."
            is FirebaseAuthInvalidCredentialsException ->
                when (error.errorCode) {
                    "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                        "البريد الإلكتروني أو كلمة المرور أو رمز التحقق غير صحيح."
                    "ERROR_INVALID_VERIFICATION_CODE" ->
                        "رمز التحقق SMS غير صحيح. تأكد من الأرقام وأعد المحاولة."
                    "ERROR_SESSION_EXPIRED" ->
                        "انتهت صلاحية رمز التحقق. اطلب رمزاً جديداً."
                    "ERROR_INVALID_EMAIL" ->
                        "صيغة البريد الإلكتروني غير صحيحة."
                    else -> error.localizedMessage ?: "بيانات التحقق غير صالحة."
                }
            is FirebaseAuthWeakPasswordException ->
                "كلمة المرور ضعيفة جداً. اختر كلمة مرور أقوى (8 أحرف وأرقام على الأقل)."
            is FirebaseTooManyRequestsException ->
                "عدد المحاولات كبير مؤقتاً. انتظر قليلاً ثم أعد المحاولة."
            is FirebaseNetworkException ->
                "تعذر الاتصال بالشبكة. تحقق من الإنترنت وحاول مجدداً."
            is FirebaseAuthException -> when (error.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "هذه الطريقة غير مفعّلة بعد في إعدادات Firebase Authentication للمشروع."
                "ERROR_PROVIDER_ALREADY_LINKED" ->
                    "وسيلة تسجيل الدخول هذه مرتبطة بالفعل بالحساب."
                "ERROR_CREDENTIAL_ALREADY_IN_USE", "ERROR_EMAIL_ALREADY_IN_USE" ->
                    "بيانات الاعتماد هذه مرتبطة بحساب آخر بالفعل."
                "ERROR_USER_NOT_FOUND" ->
                    "لا يوجد حساب مسجّل بهذه البيانات."
                "ERROR_USER_DISABLED" ->
                    "تم تعطيل هذا الحساب."
                "ERROR_NO_SUCH_PROVIDER" ->
                    "هذه الوسيلة غير مرتبطة بالحساب."
                else -> error.localizedMessage ?: "تعذر إتمام عملية المصادقة (${error.errorCode})."
            }
            else -> error.localizedMessage ?: "حدث خطأ غير متوقع."
        }
    }
}
