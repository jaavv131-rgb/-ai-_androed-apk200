package com.example.ai

import com.google.firebase.ai.type.ThinkingLevel

enum class ShamModelTier(
    val key: String,
    val displayName: String,
    val arabicDescription: String,
    val capabilitiesSummary: String,
    val primaryModelId: String,
    val primaryThinkingLevel: ThinkingLevel,
    val fallbackModelId: String,
    val fallbackThinkingLevel: ThinkingLevel,
    val maxTokens: Int
) {
    SHAM(
        key = "SHAM",
        displayName = "Sham",
        arabicDescription = "سريع وذكي للمحادثات اليومية واللهجة السورية",
        capabilitiesSummary = "استجابة فورية • مناسب للدردشة والصور والمهام السريعة (حد 2048 رمزاً)",
        primaryModelId = "gemini-3.5-flash-lite",
        primaryThinkingLevel = ThinkingLevel.MINIMAL,
        fallbackModelId = "gemini-4-hydrogen",
        fallbackThinkingLevel = ThinkingLevel.LOW,
        maxTokens = 2048
    ),
    SHAM_PRO(
        key = "SHAM_PRO",
        displayName = "Sham Pro",
        arabicDescription = "تحليل متقدم، برمجة، تلخيص مستندات ورؤية ذكية",
        capabilitiesSummary = "دقة متوازنة • برمجة وملفات PDF/Office وتحليل بصري (حد 4096 رمزاً)",
        primaryModelId = "gemini-4-hydrogen",
        primaryThinkingLevel = ThinkingLevel.LOW,
        fallbackModelId = "gemini-3.5-flash-lite",
        fallbackThinkingLevel = ThinkingLevel.MINIMAL,
        maxTokens = 4096
    ),
    SHAM_PRO_PLUS(
        key = "SHAM_PRO_PLUS",
        displayName = "Sham Pro Plus",
        arabicDescription = "مهام معقدة، بحث عميق، وتنفيذ خطط متعددة الخطوات",
        capabilitiesSummary = "أقصى قدرة تحليلية • بحث ويب وتخطيط عميق وأكواد طويلة (حد 8192 رمزاً)",
        primaryModelId = "gemini-4-hydrogen",
        primaryThinkingLevel = ThinkingLevel.MEDIUM,
        fallbackModelId = "gemini-3.5-flash-lite",
        fallbackThinkingLevel = ThinkingLevel.MINIMAL,
        maxTokens = 8192
    );

    companion object {
        fun fromKey(key: String?): ShamModelTier =
            entries.firstOrNull { it.key == key } ?: SHAM
    }
}

interface AiProviderAdapter {
    val providerName: String
    val isCloudProvider: Boolean
}
