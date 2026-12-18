package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

const val PLATFORM_OWNER_EMAIL: String = "jaavv131@gmail.com"
const val LIVE_CAMERA_CAPTURE_SOURCE: String = "live_camera"
const val PLATFORM_SETTINGS_DOC_ID: String = "global"

fun isPlatformOwnerEmail(email: String?, emailVerified: Boolean): Boolean {
    if (!emailVerified || email.isNullOrBlank()) return false
    return email.trim().equals(PLATFORM_OWNER_EMAIL, ignoreCase = true)
}

enum class AdminRole(val key: String, val labelAr: String) {
    NONE("none", "مستخدم"),
    MODERATOR("moderator", "مشرف"),
    OWNER("owner", "مالك المنصة");

    companion object {
        fun fromKey(key: String?): AdminRole = entries.firstOrNull { it.key == key } ?: NONE
    }
}

/**
 * Blue badge verification supports ONLY two methods:
 * 1. Live camera selfie request reviewed by the platform owner (no gallery uploads).
 * 2. Direct grant by the platform owner without a request/photo.
 */
enum class VerificationMethod(val key: String, val labelAr: String) {
    CAMERA_REQUEST("camera_request", "طلب توثيق بالكاميرا المباشرة"),
    OWNER_DIRECT("owner_direct", "منح مباشر من مالك المنصة");

    companion object {
        fun fromKey(key: String?): VerificationMethod? = entries.firstOrNull { it.key == key }
    }
}

enum class VerificationStatus(val key: String, val labelAr: String) {
    PENDING("pending", "قيد المراجعة"),
    APPROVED("approved", "تمت الموافقة"),
    REJECTED("rejected", "مرفوض"),
    RESUBMIT_REQUESTED("resubmit_requested", "مطلوب صورة جديدة");

    companion object {
        fun fromKey(key: String?): VerificationStatus =
            entries.firstOrNull { it.key == key } ?: PENDING
    }
}

enum class VerifiedPerkGroup(val labelAr: String) {
    PROFILE("تخصيص الحساب"),
    POSTS("مزايا المنشورات"),
    FOLLOWERS("المتابعون والتفاعل"),
    ADDITIONAL("مزايا إضافية")
}

/**
 * All 34 exclusive perks available to verified accounts (controlled by the platform owner,
 * never sold for money). Revoking verification locks access without deleting user content.
 */
enum class VerifiedPerkKey(
    val key: String,
    val group: VerifiedPerkGroup,
    val titleAr: String,
    val descriptionAr: String
) {
    // 1. Profile customization (12)
    PROFILE_BLUE_BADGE("profile_blue_badge", VerifiedPerkGroup.PROFILE, "الشارة الزرقاء الرسمية", "تظهر بجانب الاسم في الملف الشخصي والمنشورات والتعليقات والبحث."),
    PROFILE_BACKGROUND("profile_background", VerifiedPerkGroup.PROFILE, "خلفية ملف مخصصة", "تخصيص لون أو تدرج خلفية صفحة الحساب."),
    PROFILE_COVER("profile_cover", VerifiedPerkGroup.PROFILE, "صورة غلاف احترافية", "عرض غلاف مميز أعلى الملف الشخصي."),
    PROFILE_AVATAR_FRAME("profile_avatar_frame", VerifiedPerkGroup.PROFILE, "إطار مميز للصورة الشخصية", "إطارات زمردية وذهبية وزرقاء حول الصورة."),
    PROFILE_NAME_COLOR("profile_name_color", VerifiedPerkGroup.PROFILE, "لون مخصص للاسم", "تمييز لون عرض الاسم داخل الملف والمنشورات."),
    PROFILE_NAME_FONT("profile_name_font", VerifiedPerkGroup.PROFILE, "خط مخصص للاسم", "اختيار نمط خط عربي مميز للاسم."),
    PROFILE_NAME_EFFECT("profile_name_effect", VerifiedPerkGroup.PROFILE, "تأثير بصري للاسم", "توهج خفيف أو تدرج أنيق حول الاسم."),
    PROFILE_SECTION_ORDER("profile_section_order", VerifiedPerkGroup.PROFILE, "ترتيب أقسام الملف", "إعادة ترتيب تبويبات المنشورات والنبذة والوسائط."),
    PROFILE_EXTENDED_BIO("profile_extended_bio", VerifiedPerkGroup.PROFILE, "نبذة تعريفية موسّعة", "مساحة أكبر لكتابة التعريف الشخصي أو المهني."),
    PROFILE_MULTI_LINKS("profile_multi_links", VerifiedPerkGroup.PROFILE, "روابط متعددة في الملف", "إضافة عدة روابط رسمية ومواقع في النبذة."),
    PROFILE_CONTACT_BUTTON("profile_contact_button", VerifiedPerkGroup.PROFILE, "زر تواصل مباشر", "إظهار زر تواصل واضح في أعلى الملف."),
    PROFILE_THEME_PRESET("profile_theme_preset", VerifiedPerkGroup.PROFILE, "مظهر (ثيم) خاص للملف", "قوالب ألوان جاهزة حصرية للحسابات الموثّقة."),

    // 2. Post perks (8)
    POST_PIN_FIVE("post_pin_five", VerifiedPerkGroup.POSTS, "تثبيت حتى 5 منشورات", "تثبيت ما يصل إلى 5 منشورات أعلى الصفحة."),
    POST_ALBUMS("post_albums", VerifiedPerkGroup.POSTS, "ألبومات صور متعددة", "نشر عدة صور مضغوطة في منشور واحد."),
    POST_SCHEDULE("post_schedule", VerifiedPerkGroup.POSTS, "جدولة المنشورات", "تحديد وقت مستقبلي لعرض المنشور."),
    POST_EDIT_HISTORY("post_edit_history", VerifiedPerkGroup.POSTS, "سجل تعديلات المنشور", "حفظ وعرض تاريخ التعديلات بشفافية."),
    POST_FOLLOWERS_ONLY("post_followers_only", VerifiedPerkGroup.POSTS, "منشورات حصرية للمتابعين", "مشاركة محتوى خاص يظهر للمتابعين فقط."),
    POST_CUSTOM_STYLE("post_custom_style", VerifiedPerkGroup.POSTS, "تنسيق مخصص للمنشور", "خلفيات وإطارات مميزة لنصوص المنشورات."),
    POST_LINKS_CONTACT("post_links_contact", VerifiedPerkGroup.POSTS, "روابط وأزرار تواصل بالمنشور", "إرفاق رابط أو تسمية تواصل أسفل المنشور."),
    POST_MEDIA_LAYOUT("post_media_layout", VerifiedPerkGroup.POSTS, "تخطيط وسائط احترافي", "اختيار عرض شبكي أو شريط أفقي أو بارز."),

    // 3. Follower & interaction perks (8)
    STATS_VIEWS("stats_views", VerifiedPerkGroup.FOLLOWERS, "إحصاءات المشاهدات التفصيلية", "متابعة عدد مشاهدات كل منشور."),
    STATS_ENGAGEMENT("stats_engagement", VerifiedPerkGroup.FOLLOWERS, "إحصاءات التفاعل", "تحليل الإعجابات والتعليقات والمشاركات."),
    STATS_FOLLOWERS("stats_followers", VerifiedPerkGroup.FOLLOWERS, "نمو المتابعين", "عرض ملخص إجمالي المتابعين والطلبات."),
    STATS_PROFILE_VISITS("stats_profile_visits", VerifiedPerkGroup.FOLLOWERS, "زيارات الملف (مع الخصوصية)", "عداد إجمالي لزيارات الملف دون كشف هويات الزوار."),
    COMMENT_VERIFIED_BADGE("comment_verified_badge", VerifiedPerkGroup.FOLLOWERS, "شارة التوثيق بالتعليقات", "إظهار الشارة الزرقاء بجانب تعليقاتك وردودك."),
    PRIVATE_COMMUNITY("private_community", VerifiedPerkGroup.FOLLOWERS, "مجتمع متابعين خاص", "تمكين مساحة تفاعل مخصصة لمتابعيك."),
    WELCOME_MESSAGE("welcome_message", VerifiedPerkGroup.FOLLOWERS, "رسالة ترحيب مخصصة", "رسالة تظهر تلقائياً للمتابعين الجدد."),
    FOLLOWER_LISTS_TOOLS("follower_lists_tools", VerifiedPerkGroup.FOLLOWERS, "أدوات إدارة الصفحة والقوائم", "تنظيم قوائم المتابعين والطلبات بسهولة."),

    // 4. Additional perks (6)
    EXTRA_CUSTOM_STATUS("extra_custom_status", VerifiedPerkGroup.ADDITIONAL, "حالات مخصصة", "كتابة حالة دائمة أو مؤقتة بجانب الملف."),
    EXTRA_MEDALS("extra_medals", VerifiedPerkGroup.ADDITIONAL, "شارات وأوسمة حصرية", "عرض أوسمة تقديرية يمنحها مالك المنصة."),
    EXTRA_PRIORITY_SUPPORT("extra_priority_support", VerifiedPerkGroup.ADDITIONAL, "أولوية الدعم الفني", "وسم تذاكر الدعم بأولوية للمراجعة الأسرع."),
    EXTRA_POSTS_PAGE_LOOK("extra_posts_page_look", VerifiedPerkGroup.ADDITIONAL, "مظهر مخصص لصفحة المنشورات", "عرض صفحة المنشورات بتخطيط بطاقات أو شبكة."),
    EXTRA_LINK_INFO_TOOLS("extra_link_info_tools", VerifiedPerkGroup.ADDITIONAL, "أدوات روابط ومعلومات إضافية", "بطاقات معلومات إضافية للموقع والتخصص."),
    EXTRA_PROFILE_CONTROLS("extra_profile_controls", VerifiedPerkGroup.ADDITIONAL, "خيارات تخصيص إضافية", "إعدادات إضافية لإظهار أو إخفاء عناصر الملف.");

    companion object {
        fun defaultEnabledMap(): Map<String, Boolean> = entries.associate { it.key to true }
    }
}

enum class SocialFeatureKey(
    val key: String,
    val titleAr: String,
    val descriptionAr: String
) {
    POSTS("posts", "المنشورات", "إنشاء وعرض المنشورات في الملف الشخصي والشبكة."),
    REELS("reels", "الريلز", "إنشاء ومشاهدة مقاطع الريلز القصيرة."),
    STORIES("stories", "القصص (24 ساعة)", "نشر ومشاهدة القصص المؤقتة."),
    HIGHLIGHTS("highlights", "الهايلايت (الأبرز)", "تثبيت القصص في حلقات دائرية أسفل النبذة."),
    COMMENTS("comments", "التعليقات والردود", "إضافة تعليقات وردود متداخلة على المحتوى."),
    LIKES("likes", "الإعجابات", "التفاعل بالإعجاب على المنشورات والريلز."),
    FOLLOWS("follows", "المتابعة والطلبات", "متابعة الحسابات وقبول طلبات الحسابات الخاصة."),
    MENTIONS_HASHTAGS("mentions_hashtags", "الإشارات والوسوم", "تمييز والبحث عن @الإشارات و#الوسوم."),
    DIRECT_MESSAGES("direct_messages", "المراسلة من الملف", "زر المراسلة المباشرة إلى Sham Chat من الملف."),
    PROFILE_LINKS("profile_links", "الروابط في الملف", "عرض وفتح الروابط المضافة في النبذة.");

    companion object {
        fun defaultEnabledMap(): Map<String, Boolean> = entries.associate { it.key to true }
    }
}

enum class RegularFeatureKey(
    val key: String,
    val titleAr: String,
    val descriptionAr: String
) {
    BIO_EDIT("bio_edit", "تعديل النبذة", "السماح للحسابات العادية بتعديل النبذة الشخصية."),
    AVATAR_UPLOAD("avatar_upload", "تغيير الصورة الشخصية", "رفع صورة شخصية مضغوطة من المعرض."),
    PUBLIC_PROFILE("public_profile", "ملف شخصي عام/خاص", "التبديل بين الحساب العام والخاص."),
    SAVE_POSTS("save_posts", "حفظ المنشورات", "إضافة المنشورات إلى قائمة المحفوظات."),
    SHARE_POSTS("share_posts", "مشاركة المحتوى", "مشاركة الملف الشخصي أو المنشورات."),
    SEARCH_ACCOUNTS("search_accounts", "البحث عن الحسابات", "البحث عن المستخدمين والوسوم."),
    PIN_ONE_POST("pin_one_post", "تثبيت منشور واحد", "السماح بتثبيت منشور واحد (للحسابات المؤهلة).");

    companion object {
        fun defaultEnabledMap(): Map<String, Boolean> = entries.associate { it.key to true }
    }
}

@Keep
@IgnoreExtraProperties
data class PlatformSettingsDto(
    @DocumentId val id: String = PLATFORM_SETTINGS_DOC_ID,
    val perkFlags: Map<String, Boolean> = VerifiedPerkKey.defaultEnabledMap(),
    val socialFlags: Map<String, Boolean> = emptyMap(),
    val regularFlags: Map<String, Boolean> = emptyMap(),
    val maintenanceMode: Boolean = false,
    val verificationRequestsEnabled: Boolean = true,
    val updatedBy: String = "",
    val updatedAt: Timestamp? = null
) {
    fun isPerkEnabled(perk: VerifiedPerkKey): Boolean = perkFlags[perk.key] ?: true
    fun isSocialEnabled(feature: SocialFeatureKey): Boolean = socialFlags[feature.key] ?: true
    fun isRegularEnabled(feature: RegularFeatureKey): Boolean = regularFlags[feature.key] ?: true
}

@Keep
@IgnoreExtraProperties
data class AdminRoleRecordDto(
    @DocumentId val uid: String = "",
    val role: String = "moderator",
    val email: String = "",
    val displayName: String = "",
    val grantedBy: String = "",
    val grantedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VerificationRequestDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val userEmail: String = "",
    val profilePhotoUrl: String = "",
    val accountCreatedAtMs: Long = 0L,
    val accountStatus: String = "active",
    val activitySummary: String = "",
    val selfieBase64: String = "",
    val captureSource: String = LIVE_CAMERA_CAPTURE_SOURCE,
    val aiPassed: Boolean = false,
    val aiScore: Int = 0,
    val aiSummary: String = "",
    val aiChecks: List<String> = emptyList(),
    val status: String = VerificationStatus.PENDING.key,
    val ownerNote: String = "",
    val reviewedBy: String = "",
    val reviewedAt: Timestamp? = null,
    val deleteAfter: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminAuditLogDto(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetUid: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val reason: String = "",
    val result: String = "success",
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedProjectIndexDto(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val projectType: String = "coding",
    val title: String = "",
    val visibility: String = "private",
    val summary: String = "",
    val updatedAt: Timestamp? = null
)

fun canUseVerifiedPerk(
    isUserVerified: Boolean,
    settings: PlatformSettingsDto,
    perk: VerifiedPerkKey
): Boolean = isUserVerified && settings.isPerkEnabled(perk)
