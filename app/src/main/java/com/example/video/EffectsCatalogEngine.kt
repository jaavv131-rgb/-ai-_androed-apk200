package com.example.video

/**
 * Curated, strictly deduplicated native Sham AI effects catalog organized across 20 numbered
 * CapCut-style categories.
 *
 * Replaces the legacy Cartesian palette × dynamics expansion (6,467 presets with >6,100 clones)
 * with strictly unique, genuinely executable effects — every single entry has a unique [EffectPreset.id],
 * unique [EffectPreset.rendererKey], unique Arabic title, unique English title, and real paired or
 * primary audio synthesis.
 */
object EffectsCatalogEngine {

    /** Total count prior to deduplication cleanup (for honest UI/audit reference). */
    const val PREVIOUS_BLOATED_COUNT: Int = 6467

    /** Flagship CapCut-style effects highlighted first on the Trending tab. */
    val trendingPresetIds: List<String> = listOf(
        "fx_halo_blur",
        "fx_diamond_zoom",
        "mt_shake_cam",
        "mt_play_pendulum",
        "rt_retro_dv",
        "rt_vhs_tracking",
        "vfx_chromatic_glitch",
        "gl_rgb_split",
        "pt_sparkle_stars",
        "pt_golden_sparks",
        "bf_wings",
        "bf_electric_outline",
        "nc_black_flash",
        "nc_white_flash",
        "td_zoom_pro",
        "ds_split_4",
        "cm_fisheye",
        "op_horiz",
        "op_zoom_blur",
        "fx_dir_in",
        "tr_whip_right",
        "tr_glitch_cut",
        "flt_1998_film",
        "flt_tokyo_night"
    )

    /** 4-way directional sibling transition families for one-tap direction switching in the inline bar. */
    val fourWayTransitionFamilies: List<Map<Int, String>> = listOf(
        mapOf(0 to "fx_dir_right", 180 to "fx_dir_left", 270 to "fx_dir_up", 90 to "fx_dir_down"),
        mapOf(0 to "tr_wipe_right", 180 to "tr_wipe_left", 270 to "tr_wipe_up", 90 to "tr_wipe_down"),
        mapOf(0 to "tr_whip_right", 180 to "tr_whip_left", 270 to "tr_whip_up", 90 to "tr_whip_down")
    )

    fun fourWaySiblingFor(presetId: String, angleDeg: Int): EffectPreset? {
        val norm = ((angleDeg % 360) + 360) % 360
        val family = fourWayTransitionFamilies.firstOrNull { presetId in it.values } ?: return null
        val targetId = family[norm] ?: return null
        return findById(targetId)
    }

    private fun normalizeTitle(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    private val cachedCatalog: List<EffectPreset> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val raw = EffectsCatalogEntries.buildAll()
        val seenIds = HashSet<String>(raw.size * 2)
        val seenRendererKeys = HashSet<String>(raw.size * 2)
        val seenTitlesAr = HashSet<String>(raw.size * 2)
        val seenTitlesEn = HashSet<String>(raw.size * 2)

        val numbered = raw.mapIndexed { idx, preset ->
            check(seenIds.add(preset.id)) { "Duplicate preset id: ${preset.id}" }
            check(seenRendererKeys.add(preset.rendererKey)) {
                "Duplicate rendererKey '${preset.rendererKey}' on preset ${preset.id}"
            }
            check(seenTitlesAr.add(normalizeTitle(preset.titleAr))) {
                "Duplicate Arabic title '${preset.titleAr}' on preset ${preset.id}"
            }
            val en = preset.englishTitle.ifBlank { preset.id }
            check(seenTitlesEn.add(normalizeTitle(en))) {
                "Duplicate English title '$en' on preset ${preset.id}"
            }
            preset.copy(catalogIndex = idx + 1)
        }

        // Enforce symmetric oppositePresetId links
        val byId = numbered.associateBy { it.id }
        for (p in numbered) {
            if (p.oppositePresetId.isNotBlank()) {
                val opp = byId[p.oppositePresetId]
                check(opp != null && opp.oppositePresetId == p.id) {
                    "Asymmetric or missing oppositePresetId on ${p.id} -> ${p.oppositePresetId}"
                }
            }
        }
        numbered
    }

    private val idLookup: Map<String, EffectPreset> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        cachedCatalog.associateBy { it.id }
    }

    val totalCount: Int get() = cachedCatalog.size

    fun allPresets(): List<EffectPreset> = cachedCatalog

    fun findById(id: String): EffectPreset? = idLookup[id]

    /**
     * Strict structural signature (no tint/duration/speed padding tricks).
     */
    fun signatureOf(p: EffectPreset): String = "${p.rendererKey}|${p.sfxWaveStyle?.key ?: ""}"
}
