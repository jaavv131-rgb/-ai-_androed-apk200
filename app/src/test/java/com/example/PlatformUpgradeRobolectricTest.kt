package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.ai.LocalModelManager
import com.example.ai.LocalOfflineEngine
import com.example.coding.CodeDiagnosticsAndDiff
import com.example.coding.DiagnosticSeverity
import com.example.coding.DiffLineType
import com.example.coding.StudioFile
import com.example.data.remote.SourceCredibilityTier
import com.example.data.remote.WebSearchService
import com.example.di.ShamContainer
import com.example.video.AiMontageMediaInput
import com.example.video.AppliedEffectLayer
import com.example.video.AudioTrackClip
import com.example.video.EffectCategory
import com.example.video.EffectTweakParams
import com.example.video.EffectsCatalogEngine
import com.example.video.EffectsLibraryRepository
import com.example.video.MontageStylePreset
import com.example.video.SfxWaveStyle
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayItem
import com.example.video.VideoAspectRatio
import com.example.video.VideoClipSourceType
import com.example.video.VideoProject
import com.example.video.VideoProjectTemplates
import com.example.video.VideoStudioRepository
import com.example.video.VideoTrackClip
import com.example.video.VideoTransitionType
import com.example.viewmodel.VideoEditorViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformUpgradeRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:000000000000:android:0000000000000000")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project")
                    .build()
            )
        }
    }

    @Test
    fun localModelManagerInspectsHardwareAndManagesPackLifecycle() = runBlocking {
        val manager = LocalModelManager(context)
        val hw = manager.inspectHardware()
        assertTrue(hw.cpuCores >= 1)
        assertTrue(hw.recommendedProfileName.isNotBlank())

        val initial = manager.refreshCatalogSync()
        assertEquals(4, initial.size)
        assertTrue(initial.first { it.isBuiltIn }.isInstalled)

        val packId = "sham-arabic-pro-pack"
        val installed = manager.installOrUpdatePack(packId).getOrThrow()
        assertTrue(installed.isInstalled)
        assertEquals(64, installed.sha256.length)

        manager.selectActivePack(packId)
        assertEquals(packId, manager.activePackId.value)

        val payload = manager.loadPackPayloadLazy(packId)
        assertNotNull(payload)
        assertEquals(packId, payload!!.optString("id"))

        manager.deletePack(packId).getOrThrow()
        assertFalse(manager.refreshCatalogSync().first { it.id == packId }.isInstalled)
        assertEquals("sham-core-embedded", manager.activePackId.value)
    }

    @Test
    fun localOfflineEngineHandlesMathUnitsSummaryAndBracketCheck() = runBlocking {
        val container = ShamContainer(context)
        val engine: LocalOfflineEngine = container.localOfflineEngine

        val mathReply = engine.respondOffline("احسب (25 + 15) * 3")
        assertTrue("Expected 120 in $mathReply", "120" in mathReply)

        val unitReply = engine.respondOffline("2.5 km to m")
        assertTrue("Expected 2500 in $unitReply", "2500" in unitReply)

        val longText = buildString {
            append("الذكاء الاصطناعي المحلي يساعد المستخدمين على إنجاز المهام اليومية بسرعة وخصوصية عالية. ")
            append("يمكن تلخيص النصوص الطويلة وتحويل الوحدات وإجراء الحسابات دون الحاجة إلى اتصال بالإنترنت. ")
            append("كما يوفر استوديو البرمجة فحصاً فورياً للأكواد ومعاينة حية لصفحات الويب على الهاتف. ")
            append("بالإضافة إلى ذلك يدعم استوديو الفيديو مونتاج المقاطع وإضافة النصوص العربية المتحركة بسهولة. ")
            append("هذه الجملة الإضافية توضح أهمية الحفاظ على بيانات المستخدم بأمان داخل الجهاز.")
        }
        val summaryReply = engine.respondOffline("لخص: $longText")
        assertTrue(summaryReply.isNotBlank())
        assertTrue(summaryReply.length < longText.length + 120)

        val codeReply = engine.respondOffline("صحح كود function demo() { if (true) { console.log(1); }")
        assertTrue("Expected unbalanced bracket report in $codeReply", "فتح 2" in codeReply && "إغلاق 1" in codeReply)
    }

    @Test
    fun webSearchServiceRanksByCredibilityDeduplicatesAndExtractsDates() {
        val svc = WebSearchService(context)
        val raw = listOf(
            svc.enrichResult("Post", "https://x.com/user/status/1", "Breaking update on 2026-05-10"),
            svc.enrichResult("Blog", "https://example.org/article", "Some blog post"),
            svc.enrichResult("Reuters", "https://www.reuters.com/world/item", "Published May 12, 2026"),
            svc.enrichResult("Wiki", "https://en.wikipedia.org/wiki/Kotlin", "Kotlin language", explicitDate = "2026-06-01"),
            svc.enrichResult("Wiki Dup", "https://en.wikipedia.org/wiki/Kotlin/", "Duplicate with trailing slash"),
            svc.enrichResult("Android Docs", "https://developer.android.com/compose", "Jetpack Compose guide"),
            svc.enrichResult("Official Gov", "https://www.nasa.gov/mission", "Mission report")
        )
        assertEquals("2026-05-10", raw[0].publishedDate)
        assertEquals("May 12, 2026", raw[2].publishedDate)
        assertEquals("2026-06-01", raw[3].publishedDate)
        assertEquals("reuters.com", raw[2].domain)

        val ranked = svc.rankAndDeduplicate(raw, limit = 10)
        assertEquals(6, ranked.size) // duplicate Wikipedia URL removed
        assertEquals(SourceCredibilityTier.OFFICIAL_GOV_EDU, ranked[0].credibilityTier)
        assertEquals(SourceCredibilityTier.TECH_DOCS, ranked[1].credibilityTier)
        assertEquals(SourceCredibilityTier.ENCYCLOPEDIA, ranked[2].credibilityTier)
        assertEquals(SourceCredibilityTier.NEWS_MEDIA, ranked[3].credibilityTier)
        assertEquals(SourceCredibilityTier.GENERAL, ranked[4].credibilityTier)
        assertEquals(SourceCredibilityTier.PUBLIC_SOCIAL, ranked[5].credibilityTier)
    }

    @Test
    fun codeDiagnosticsAndDiffDetectsErrorsSearchesAndComputesDiff() {
        val files = listOf(
            StudioFile("index.html", "<html><body><div><p>Hello</div></body></html>"),
            StudioFile("app.js", "function run() {\n  const x = 1;\n  eval('x');\n"),
            StudioFile("data.json", """{"name": "Sham", "broken": }""")
        )
        val diags = CodeDiagnosticsAndDiff.analyzeProject(files)
        val errors = diags.filter { it.severity == DiagnosticSeverity.ERROR }
        assertTrue(errors.any { it.filePath == "index.html" })
        assertTrue(errors.any { it.filePath == "app.js" })
        assertTrue(errors.any { it.filePath == "data.json" })
        assertTrue(diags.any { it.filePath == "app.js" && it.severity == DiagnosticSeverity.WARNING })

        val matches = CodeDiagnosticsAndDiff.searchInProject(files, "Sham")
        assertEquals(1, matches.size)
        assertEquals("data.json", matches.first().filePath)

        val diff = CodeDiagnosticsAndDiff.computeUnifiedDiff("line1\noldLine\nline3", "line1\nnewLine\nline3")
        assertTrue(diff.any { it.type == DiffLineType.REMOVED && it.text == "oldLine" })
        assertTrue(diff.any { it.type == DiffLineType.ADDED && it.text == "newLine" })
        assertTrue(diff.any { it.type == DiffLineType.SAME && it.text == "line1" })
    }

    @Test
    fun effectsCatalogHasStrictlyUniqueDeduplicatedPresetsAndDspWorks() = runBlocking {
        val all = EffectsCatalogEngine.allPresets()
        assertTrue("Expected curated deduplicated catalog in 250..499, got ${all.size}", all.size in 250..499)
        assertEquals(20, EffectCategory.entries.size)
        EffectCategory.entries.forEach { cat ->
            assertTrue("Missing category $cat", all.any { it.category == cat })
        }
        assertEquals("IDs must be unique", all.size, all.map { it.id }.toSet().size)
        assertEquals("Arabic titles must be unique", all.size, all.map { it.titleAr.trim().lowercase() }.toSet().size)
        assertEquals("English titles must be unique", all.size, all.map { it.englishTitle.trim().lowercase() }.toSet().size)
        assertEquals("Renderer keys must be unique", all.size, all.map { it.rendererKey }.toSet().size)
        assertEquals("Executable signatures must be unique", all.size, all.map { EffectsCatalogEngine.signatureOf(it) }.toSet().size)

        val repo = EffectsLibraryRepository(context)
        val laserDry = repo.synthesizeSfxPcm(SfxWaveStyle.LASER, durationMs = 700L, pitchFactor = 1.0, echoEnabled = false)
        val laserEcho = repo.synthesizeSfxPcm(SfxWaveStyle.LASER, durationMs = 700L, pitchFactor = 1.35, echoEnabled = true)
        assertTrue(laserDry.isNotEmpty() && laserDry.any { it != 0.toShort() })
        assertTrue(laserEcho.isNotEmpty() && laserEcho.any { it != 0.toShort() })
        assertFalse("Pitch/echo DSP should change PCM waveform", laserDry.contentEquals(laserEcho))

        val explosion = repo.synthesizeSfxPcm(SfxWaveStyle.EXPLOSION, durationMs = 800L)
        assertTrue(explosion.any { it != 0.toShort() })

        val recent = repo.recordRecentEffect("pt_golden_sparks")
        assertEquals("pt_golden_sparks", recent.first())
        assertEquals("pt_golden_sparks", repo.loadRecentIds().first())

        val sampleLayer = AppliedEffectLayer(
            presetId = "pt_golden_sparks",
            titleAr = "شرارات ذهبية متصاعدة",
            category = EffectCategory.PARTICLES,
            rendererKey = "particles_sparks",
            startMs = 0L,
            endMs = 3000L
        )
        val savedTemplates = repo.saveChainTemplate("قالب اختبار", listOf(sampleLayer))
        assertTrue(savedTemplates.any { it.titleAr == "قالب اختبار" })
        val tplId = savedTemplates.first { it.titleAr == "قالب اختبار" }.id
        val afterDelete = repo.deleteChainTemplate(tplId)
        assertFalse(afterDelete.any { it.id == tplId })
    }

    @Test
    fun aiMontageCommandsTemplatesUndoRedoAndRepositoryRoundTripWork() = runBlocking {
        val container = ShamContainer(context)
        val planner = container.aiMontagePlanner
        val repo: VideoStudioRepository = container.videoStudioRepository

        // 1. Offline buildMontageProject fallback must not crash (fr_emerald_glow fix)
        val tempImg = File(context.cacheDir, "montage_test_frame.jpg")
        Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).let { bmp ->
            tempImg.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
        }
        val built = planner.buildMontageProject(
            inputs = listOf(AiMontageMediaInput(Uri.fromFile(tempImg), isVideo = false)),
            prompt = "رحلة دمشق",
            style = MontageStylePreset.CINEMATIC,
            aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
            currentTitle = "اختبار"
        ).getOrThrow()
        assertFalse(built.usedCloudAi)
        assertEquals(1, built.project.clips.size)
        assertTrue(built.project.appliedEffects.any { it.presetId == "fr_emerald_glow" })

        // 2. Conversational commands mutate project deterministically offline
        var proj = built.project
        proj = planner.applyConversationalCommand(proj, "مقاس ريلز 9:16").project
        assertEquals(VideoAspectRatio.PORTRAIT_9_16, proj.aspectRatio)

        proj = planner.applyConversationalCommand(proj, "أضف نص: أهلاً بالعالم").project
        assertTrue(proj.textOverlays.any { it.text == "أضف نص: أهلاً بالعالم" || it.text == "أهلاً بالعالم" })

        proj = planner.applyConversationalCommand(proj, "فلتر سينمائي").project
        assertEquals("lut_teal_orange", proj.clips.first().colorGrading.lutPresetKey)

        proj = planner.applyConversationalCommand(proj, "أضف شرار ذهبي").project
        assertTrue(proj.appliedEffects.any { it.presetId == "pt_golden_sparks" })

        proj = planner.applyConversationalCommand(proj, "سرعة 1.5x").project
        assertEquals(1.5f, proj.clips.first().speed, 0.01f)

        proj = planner.applyConversationalCommand(proj, "انتقال تقريب").project
        assertEquals(VideoTransitionType.ZOOM_IN, proj.clips.first().transitionIn)

        // 3. Ready-made templates
        assertEquals(6, VideoProjectTemplates.all.size)
        VideoProjectTemplates.all.forEach { tpl ->
            val p = tpl.build("عنوان مخصص")
            assertEquals("عنوان مخصص", p.title)
            assertEquals(tpl.aspectRatio, p.aspectRatio)
            assertTrue(p.clips.isNotEmpty())
            assertTrue(p.textOverlays.isNotEmpty())
        }

        // 4. Repository round-trip for new optional fields
        val rich = VideoProject(
            title = "حفظ الحقول الجديدة",
            clips = listOf(VideoTrackClip(title = "م1", sourceType = VideoClipSourceType.COLOR_CARD)),
            textOverlays = listOf(
                TextOverlayItem(
                    text = "خط الثلث",
                    startMs = 0L,
                    endMs = 2000L,
                    animation = TextAnimationStyle.GOLD_METALLIC,
                    fontKey = "THULUTH",
                    isBold = false
                )
            ),
            appliedEffects = listOf(
                AppliedEffectLayer(
                    presetId = "pt_golden_sparks",
                    titleAr = "شرار",
                    category = EffectCategory.PARTICLES,
                    rendererKey = "particles_sparks",
                    startMs = 0L,
                    endMs = 2000L,
                    tweaks = EffectTweakParams(),
                    isVisible = false,
                    opacity = 0.42f
                )
            ),
            audioClips = listOf(
                AudioTrackClip(
                    title = "صدى",
                    sfxWaveStyle = SfxWaveStyle.ECHO_PING,
                    pitchFactor = 1.25f,
                    echoEnabled = true,
                    audioFilter = "voice_fx"
                )
            )
        )
        val saved = repo.saveProject(rich)
        val reloaded = repo.getProject(saved.id)!!
        assertEquals("THULUTH", reloaded.textOverlays.first().fontKey)
        assertFalse(reloaded.textOverlays.first().isBold)
        assertFalse(reloaded.appliedEffects.first().isVisible)
        assertEquals(0.42f, reloaded.appliedEffects.first().opacity, 0.01f)
        assertEquals(1.25f, reloaded.audioClips.first().pitchFactor, 0.01f)
        assertTrue(reloaded.audioClips.first().echoEnabled)
        assertEquals("voice_fx", reloaded.audioClips.first().audioFilter)

        // 5. Undo / Redo on VideoEditorViewModel
        val vm = VideoEditorViewModel(container)
        val initialRatio = vm.activeProject.value.aspectRatio
        assertFalse(vm.canUndo.value)
        assertFalse(vm.canRedo.value)

        vm.setAspectRatio(VideoAspectRatio.PORTRAIT_9_16)
        assertNotEquals(initialRatio, vm.activeProject.value.aspectRatio)
        assertTrue(vm.canUndo.value)
        assertFalse(vm.canRedo.value)

        vm.undo()
        assertEquals(initialRatio, vm.activeProject.value.aspectRatio)
        assertFalse(vm.canUndo.value)
        assertTrue(vm.canRedo.value)

        vm.redo()
        assertEquals(VideoAspectRatio.PORTRAIT_9_16, vm.activeProject.value.aspectRatio)
        assertTrue(vm.canUndo.value)
        assertFalse(vm.canRedo.value)
    }
}
