package com.example.coding

data class StudioStarterTemplate(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val projectType: StudioProjectType
)

object StudioProjectTemplates {

    val starterTemplates: List<StudioStarterTemplate> = listOf(
        StudioStarterTemplate("game_2d", "لعبة ثنائية الأبعاد", "Canvas تفاعلية لالتقاط النجوم", StudioProjectType.WEB_APP),
        StudioStarterTemplate("dashboard", "لوحة تحكم وإحصاءات", "مؤشرات ورسوم بيانية تفاعلية", StudioProjectType.WEB_APP),
        StudioStarterTemplate("calculator", "آلة حاسبة حديثة", "واجهة عربية تدعم العمليات الأساسية", StudioProjectType.WEB_APP),
        StudioStarterTemplate("portfolio", "ملف أعمال شخصي", "صفحة تعريفية متجاوبة جاهزة للنشر", StudioProjectType.WEBSITE),
        StudioStarterTemplate("flutter_app", "تطبيق Flutter حديث", "هيكل Material 3 عربي كامل بلغة Dart", StudioProjectType.ANDROID_APP),
        StudioStarterTemplate("java_utility", "مشروع Java منظّم", "أداة وخدمة برمجية بلغة Java القياسية", StudioProjectType.UTILITY)
    )

    fun createStarterFiles(
        type: StudioProjectType,
        projectName: String,
        apkConfig: StudioApkBuildConfig
    ): List<StudioFile> = when (type) {
        StudioProjectType.ANDROID_APP -> createAndroidAppFiles(projectName, apkConfig)
        StudioProjectType.WEBSITE -> createWebsiteFiles(projectName)
        StudioProjectType.WEB_APP -> createWebAppFiles(projectName)
        StudioProjectType.UTILITY -> createUtilityFiles(projectName)
    }

    fun createTemplateFiles(templateId: String, projectName: String): List<StudioFile> = when (templateId) {
        "game_2d" -> createGame2dFiles(projectName)
        "dashboard" -> createDashboardFiles(projectName)
        "calculator" -> createCalculatorFiles(projectName)
        "portfolio" -> createPortfolioFiles(projectName)
        "flutter_app" -> createFlutterAppFiles(projectName)
        "java_utility" -> createJavaUtilityFiles(projectName)
        else -> createWebAppFiles(projectName)
    }

    private fun createFlutterAppFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            "pubspec.yaml",
            """
            name: sham_flutter_starter
            description: $projectName
            publish_to: 'none'
            version: 1.0.0+1
            environment:
              sdk: '>=3.3.0 <4.0.0'
            dependencies:
              flutter:
                sdk: flutter
            flutter:
              uses-material-design: true
            """.trimIndent()
        ),
        StudioFile(
            "lib/main.dart",
            """
            import 'package:flutter/material.dart';

            void main() => runApp(const ShamStarterApp());

            class ShamStarterApp extends StatelessWidget {
              const ShamStarterApp({super.key});

              @override
              Widget build(BuildContext context) {
                return MaterialApp(
                  title: '$projectName',
                  debugShowCheckedModeBanner: false,
                  theme: ThemeData(colorSchemeSeed: const Color(0xFF10B981), useMaterial3: true),
                  home: const Directionality(
                    textDirection: TextDirection.rtl,
                    child: HomePage(),
                  ),
                );
              }
            }

            class HomePage extends StatefulWidget {
              const HomePage({super.key});
              @override
              State<HomePage> createState() => _HomePageState();
            }

            class _HomePageState extends State<HomePage> {
              int _count = 0;

              @override
              Widget build(BuildContext context) {
                return Scaffold(
                  appBar: AppBar(title: const Text('$projectName')),
                  body: Center(
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        const Text('مرحباً بك في قالب Flutter من Sham AI'),
                        const SizedBox(height: 12),
                        Text('العداد: ${'$'}_count', style: Theme.of(context).textTheme.headlineMedium),
                      ],
                    ),
                  ),
                  floatingActionButton: FloatingActionButton(
                    onPressed: () => setState(() => _count++),
                    child: const Icon(Icons.add),
                  ),
                );
              }
            }
            """.trimIndent()
        ),
        StudioFile(
            "index.html",
            """
            <!DOCTYPE html><html lang="ar" dir="rtl"><head><meta charset="UTF-8"/><title>$projectName</title></head>
            <body style="font-family:system-ui;background:#090d14;color:#eef5fa;padding:24px;text-align:center;">
            <h2>$projectName (Flutter)</h2><p>تحقّق من ملفات <code>pubspec.yaml</code> و<code>lib/main.dart</code> وصدّر المشروع كـ ZIP لبنائه عبر Flutter SDK أو GitHub Actions.</p>
            </body></html>
            """.trimIndent()
        )
    )

    private fun createJavaUtilityFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            "src/main/java/Main.java",
            """
            import java.util.List;

            public class Main {
                public static void main(String[] args) {
                    List<String> tasks = List.of("تحليل الفكرة", "كتابة الكود", "اختبار المشروع");
                    System.out.println("مشروع: $projectName");
                    for (int i = 0; i < tasks.size(); i++) {
                        System.out.println((i + 1) + ". " + tasks.get(i));
                    }
                }
            }
            """.trimIndent()
        ),
        StudioFile(
            "README.md",
            "# $projectName\n\nقالب Java قياسي قابل للتصدير والبناء باستخدام JDK 17+ (`javac src/main/java/Main.java && java -cp src/main/java Main`).\n"
        )
    )

    private fun createGame2dFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            "index.html",
            """
            <!DOCTYPE html>
            <html lang="ar" dir="rtl">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$projectName</title>
              <link rel="stylesheet" href="styles.css" />
            </head>
            <body>
              <div class="hud">
                <span>النقاط: <strong id="score">0</strong></span>
                <button id="restartBtn" type="button">إعادة</button>
              </div>
              <canvas id="gameCanvas" width="360" height="460"></canvas>
              <p class="hint">اسحب أو حرّك الإصبع يميناً ويساراً لالتقاط النجوم الزمردية</p>
              <script src="app.js"></script>
            </body>
            </html>
            """.trimIndent()
        ),
        StudioFile(
            "styles.css",
            """
            body { margin: 0; background: #070b12; color: #eef5fa; font-family: system-ui, sans-serif; display: flex; flex-direction: column; align-items: center; padding: 12px; gap: 10px; }
            .hud { width: 100%; max-width: 360px; display: flex; justify-content: space-between; align-items: center; }
            button { background: #00d09c; color: #05130f; border: none; border-radius: 10px; padding: 6px 14px; font-weight: 700; }
            canvas { background: radial-gradient(circle at top, #122030, #070b12); border: 1px solid #00d09c55; border-radius: 16px; touch-action: none; max-width: 100%; }
            .hint { color: #8da0b4; font-size: 12px; text-align: center; margin: 0; }
            """.trimIndent()
        ),
        StudioFile(
            "app.js",
            """
            const canvas = document.getElementById("gameCanvas");
            const ctx = canvas.getContext("2d");
            const scoreEl = document.getElementById("score");
            let score = 0, paddleX = 140, paddleW = 80;
            let stars = [{ x: 180, y: 0, speed: 2.6 }];
            function reset() { score = 0; scoreEl.textContent = "0"; stars = [{ x: Math.random() * 320 + 20, y: 0, speed: 2.6 }]; }
            function moveTo(clientX) { const r = canvas.getBoundingClientRect(); paddleX = Math.max(0, Math.min(canvas.width - paddleW, (clientX - r.left) * (canvas.width / r.width) - paddleW / 2)); }
            canvas.addEventListener("pointermove", e => moveTo(e.clientX));
            canvas.addEventListener("pointerdown", e => moveTo(e.clientX));
            document.getElementById("restartBtn").addEventListener("click", reset);
            function loop() {
              ctx.clearRect(0, 0, canvas.width, canvas.height);
              ctx.fillStyle = "#00d09c";
              ctx.fillRect(paddleX, canvas.height - 26, paddleW, 12);
              stars.forEach(s => {
                s.y += s.speed;
                ctx.beginPath(); ctx.arc(s.x, s.y, 10, 0, Math.PI * 2); ctx.fillStyle = "#fbbf24"; ctx.fill();
                if (s.y >= canvas.height - 34 && s.x >= paddleX && s.x <= paddleX + paddleW) {
                  score += 10; scoreEl.textContent = String(score);
                  s.y = -10; s.x = Math.random() * 320 + 20; s.speed = Math.min(7, s.speed + 0.15);
                  if (score % 50 === 0 && stars.length < 4) stars.push({ x: Math.random() * 320 + 20, y: -40, speed: 2.4 });
                } else if (s.y > canvas.height + 10) {
                  s.y = -10; s.x = Math.random() * 320 + 20;
                }
              });
              requestAnimationFrame(loop);
            }
            loop();
            """.trimIndent()
        )
    )

    private fun createDashboardFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            "index.html",
            """
            <!DOCTYPE html>
            <html lang="ar" dir="rtl">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$projectName</title>
              <link rel="stylesheet" href="styles.css" />
            </head>
            <body>
              <h1>$projectName</h1>
              <section class="kpis">
                <div class="card"><span>الزيارات</span><strong id="k1">1,240</strong></div>
                <div class="card"><span>الطلبات</span><strong id="k2">86</strong></div>
                <div class="card"><span>النمو</span><strong class="up">+18%</strong></div>
              </section>
              <section class="card chart-box">
                <h2>الأداء الأسبوعي</h2>
                <div id="bars" class="bars"></div>
              </section>
              <script src="app.js"></script>
            </body>
            </html>
            """.trimIndent()
        ),
        StudioFile(
            "styles.css",
            """
            body { margin: 0; background: #0a0f18; color: #eef4fa; font-family: system-ui, sans-serif; padding: 16px; }
            h1 { font-size: 20px; margin-bottom: 14px; }
            .kpis { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; margin-bottom: 14px; }
            .card { background: #131c29; border: 1px solid #223044; border-radius: 14px; padding: 14px; display: flex; flex-direction: column; gap: 4px; }
            .card span { color: #8da0b5; font-size: 12px; }
            .card strong { font-size: 20px; }
            .up { color: #00d09c; }
            .bars { display: flex; align-items: flex-end; gap: 10px; height: 150px; padding-top: 12px; }
            .bar-wrap { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 6px; height: 100%; justify-content: flex-end; }
            .bar { width: 100%; background: linear-gradient(180deg, #00d09c, #2563eb); border-radius: 8px 8px 2px 2px; }
            .bar-wrap small { color: #8da0b5; font-size: 11px; }
            """.trimIndent()
        ),
        StudioFile(
            "app.js",
            """
            const data = [
              { d: "سبت", v: 55 }, { d: "أحد", v: 78 }, { d: "إثنين", v: 64 },
              { d: "ثلاثاء", v: 92 }, { d: "أربعاء", v: 70 }, { d: "خميس", v: 88 }
            ];
            const bars = document.getElementById("bars");
            data.forEach(item => {
              const wrap = document.createElement("div"); wrap.className = "bar-wrap";
              const b = document.createElement("div"); b.className = "bar"; b.style.height = item.v + "%";
              const lbl = document.createElement("small"); lbl.textContent = item.d;
              wrap.append(b, lbl); bars.appendChild(wrap);
            });
            """.trimIndent()
        )
    )

    private fun createCalculatorFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            "index.html",
            """
            <!DOCTYPE html>
            <html lang="ar" dir="rtl">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$projectName</title>
              <link rel="stylesheet" href="styles.css" />
            </head>
            <body>
              <div class="calc">
                <div id="display" class="display" dir="ltr">0</div>
                <div id="keys" class="keys"></div>
              </div>
              <script src="app.js"></script>
            </body>
            </html>
            """.trimIndent()
        ),
        StudioFile(
            "styles.css",
            """
            body { margin: 0; background: #090d14; font-family: system-ui, sans-serif; display: flex; justify-content: center; padding: 20px; }
            .calc { width: 100%; max-width: 310px; background: #121a26; border: 1px solid #243247; border-radius: 20px; padding: 14px; }
            .display { background: #070b11; color: #f0f6fc; font-size: 32px; text-align: right; padding: 16px; border-radius: 12px; margin-bottom: 12px; overflow: hidden; }
            .keys { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; }
            button { height: 54px; border: none; border-radius: 12px; font-size: 18px; font-weight: 700; background: #1c2738; color: #eef4fa; cursor: pointer; }
            button.op { background: #1f3b5c; color: #7dd3fc; }
            button.eq { background: #00d09c; color: #05130f; }
            button.clr { background: #4c1d24; color: #fda4af; }
            """.trimIndent()
        ),
        StudioFile(
            "app.js",
            """
            const layout = ["C","⌫","/","*","7","8","9","-","4","5","6","+","1","2","3","=","0","."];
            const display = document.getElementById("display");
            const keys = document.getElementById("keys");
            let expr = "";
            function safeEval(input) {
              const tokens = input.match(/\d+(?:\.\d+)?|[+\-*/]/g);
              if (!tokens || tokens.join("") !== input.replace(/\s+/g, "")) return "خطأ";
              let nums = [parseFloat(tokens[0])], ops = [];
              for (let i = 1; i < tokens.length; i += 2) {
                const op = tokens[i], n = parseFloat(tokens[i + 1]);
                if (!Number.isFinite(n)) return "خطأ";
                if (op === "*") nums[nums.length - 1] *= n;
                else if (op === "/") { if (n === 0) return "خطأ"; nums[nums.length - 1] /= n; }
                else { ops.push(op); nums.push(n); }
              }
              let res = nums[0];
              for (let i = 0; i < ops.length; i++) res = ops[i] === "+" ? res + nums[i + 1] : res - nums[i + 1];
              return Number.isFinite(res) ? String(Number(res.toFixed(8))) : "خطأ";
            }
            layout.forEach(k => {
              const btn = document.createElement("button"); btn.textContent = k;
              if (k === "C" || k === "⌫") btn.className = "clr";
              else if (k === "=") btn.className = "eq";
              else if ("+-*/".includes(k)) btn.className = "op";
              if (k === "0") btn.style.gridColumn = "span 3";
              btn.addEventListener("click", () => {
                if (k === "C") expr = "";
                else if (k === "⌫") expr = expr.slice(0, -1);
                else if (k === "=") expr = safeEval(expr);
                else expr += k;
                display.textContent = expr || "0";
              });
              keys.appendChild(btn);
            });
            """.trimIndent()
        )
    )

    private fun createPortfolioFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            "index.html",
            """
            <!DOCTYPE html>
            <html lang="ar" dir="rtl">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$projectName</title>
              <link rel="stylesheet" href="styles.css" />
            </head>
            <body>
              <header class="hero">
                <h1>$projectName</h1>
                <p>مطور ومصمم منتجات رقمية حديثة</p>
              </header>
              <main class="grid">
                <article class="card"><h3>المشروع الأول</h3><p>تطبيق تفاعلي بواجهة عربية مرنة وسريعة.</p></article>
                <article class="card"><h3>المشروع الثاني</h3><p>موقع تعريفي متكامل متوافق مع جميع الشاشات.</p></article>
                <article class="card"><h3>المشروع الثالث</h3><p>نظام إدارة مهام وتقارير مبسّط.</p></article>
              </main>
            </body>
            </html>
            """.trimIndent()
        ),
        StudioFile(
            "styles.css",
            """
            body { margin: 0; background: #0a0e16; color: #f0f5fa; font-family: system-ui, sans-serif; padding: 18px; }
            .hero { text-align: center; padding: 28px 16px; border-radius: 18px; background: linear-gradient(135deg, #0d2a24, #10203a); margin-bottom: 16px; }
            .hero p { color: #9db0c4; }
            .grid { display: grid; gap: 12px; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); }
            .card { background: #131c29; border: 1px solid #223045; border-radius: 14px; padding: 16px; }
            .card p { color: #96a8bc; font-size: 14px; line-height: 1.6; }
            """.trimIndent()
        )
    )

    private fun createAndroidAppFiles(projectName: String, cfg: StudioApkBuildConfig): List<StudioFile> {
        val safePkg = cfg.applicationId.ifBlank { "com.sham.generated.app" }
        val appTitle = cfg.appName.ifBlank { projectName }
        val pkgDir = safePkg.replace('.', '/')

        val settingsGradle = """
            pluginManagement {
                repositories {
                    google()
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "${appTitle.replace("\"", "")}"
            include(":app")
        """.trimIndent()

        val rootBuildGradle = """
            plugins {
                id("com.android.application") version "8.7.3" apply false
                id("org.jetbrains.kotlin.android") version "2.1.0" apply false
                id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
            }
        """.trimIndent()

        val appBuildGradle = """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
                id("org.jetbrains.kotlin.plugin.compose")
            }

            android {
                namespace = "$safePkg"
                compileSdk = ${cfg.targetSdk}

                defaultConfig {
                    applicationId = "$safePkg"
                    minSdk = ${cfg.minSdk}
                    targetSdk = ${cfg.targetSdk}
                    versionCode = ${cfg.versionCode}
                    versionName = "${cfg.versionName}"
                }

                buildTypes {
                    release {
                        isMinifyEnabled = false
                    }
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                kotlinOptions {
                    jvmTarget = "17"
                }
                buildFeatures {
                    compose = true
                }
            }

            dependencies {
                implementation(platform("androidx.compose:compose-bom:2024.12.01"))
                implementation("androidx.activity:activity-compose:1.10.0")
                implementation("androidx.compose.material3:material3")
                implementation("androidx.compose.ui:ui")
                implementation("androidx.compose.ui:ui-tooling-preview")
            }
        """.trimIndent()

        val manifest = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application
                    android:allowBackup="true"
                    android:label="@string/app_name"
                    android:supportsRtl="true"
                    android:theme="@android:style/Theme.Material.NoActionBar">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent()

        val stringsXml = """
            <resources>
                <string name="app_name">${appTitle.replace("<", "&lt;").replace("&", "&amp;")}</string>
            </resources>
        """.trimIndent()

        val mainActivity = """
            package $safePkg

            import android.os.Bundle
            import androidx.activity.ComponentActivity
            import androidx.activity.compose.setContent
            import androidx.compose.foundation.layout.*
            import androidx.compose.material3.*
            import androidx.compose.runtime.*
            import androidx.compose.ui.Alignment
            import androidx.compose.ui.Modifier
            import androidx.compose.ui.unit.dp

            class MainActivity : ComponentActivity() {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    setContent {
                        MaterialTheme(colorScheme = darkColorScheme()) {
                            Surface(modifier = Modifier.fillMaxSize()) {
                                MainScreen()
                            }
                        }
                    }
                }
            }

            @Composable
            fun MainScreen() {
                var counter by remember { mutableIntStateOf(0) }
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("$appTitle", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(12.dp))
                    Text("العدّاد التفاعلي: ${'$'}counter", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { counter++ }) {
                        Text("زيادة")
                    }
                }
            }
        """.trimIndent()

        val workflowYml = """
            name: Build Android APK

            on:
              workflow_dispatch:
                inputs:
                  buildType:
                    description: 'debug or release'
                    required: false
                    default: 'debug'

            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: actions/setup-java@v4
                    with:
                      distribution: 'temurin'
                      java-version: '17'
                  - name: Setup Gradle
                    uses: gradle/actions/setup-gradle@v4
                  - name: Build APK
                    run: |
                      if [ "${'$'}{{ github.event.inputs.buildType }}" = "release" ]; then
                        gradle assembleRelease
                      else
                        gradle assembleDebug
                      fi
                  - name: Upload APK Artifact
                    uses: actions/upload-artifact@v4
                    with:
                      name: sham-studio-apk
                      path: app/build/outputs/apk/**/*.apk
        """.trimIndent()

        val readme = """
            # $appTitle

            تم إنشاء هذا المشروع داخل استوديو البرمجة في Sham AI.
            - المعرّف: `$safePkg`
            - الإصدار: `${cfg.versionName}` (${cfg.versionCode})
            - مسار الشاشة الرئيسية: `app/src/main/java/$pkgDir/MainActivity.kt`
            - ملف بناء السحابة: `.github/workflows/build-apk.yml`
        """.trimIndent()

        return listOf(
            StudioFile("app/src/main/java/$pkgDir/MainActivity.kt", mainActivity),
            StudioFile("app/src/main/AndroidManifest.xml", manifest),
            StudioFile("app/build.gradle.kts", appBuildGradle),
            StudioFile("app/src/main/res/values/strings.xml", stringsXml),
            StudioFile("build.gradle.kts", rootBuildGradle),
            StudioFile("settings.gradle.kts", settingsGradle),
            StudioFile(".github/workflows/build-apk.yml", workflowYml),
            StudioFile("README.md", readme)
        )
    }

    private fun createWebsiteFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            path = "index.html",
            content = """
                <!DOCTYPE html>
                <html lang="ar" dir="rtl">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>$projectName</title>
                  <link rel="stylesheet" href="styles.css" />
                </head>
                <body>
                  <header class="hero">
                    <span class="badge">Sham Coding Studio</span>
                    <h1>$projectName</h1>
                    <p>موقع ويب عربي حديث جاهز للتعديل الفوري والمعاينة المباشرة.</p>
                    <button id="ctaBtn" type="button">ابدأ الاستكشاف</button>
                  </header>
                  <main class="cards">
                    <section class="card">
                      <h2>سرعة واستجابة</h2>
                      <p>تصميم مرن يناسب شاشات الهاتف والحاسوب بسلاسة.</p>
                    </section>
                    <section class="card">
                      <h2>تعديل تفاعلي</h2>
                      <p>اطلب من المساعد تغيير الألوان أو إضافة أقسام جديدة فوراً.</p>
                    </section>
                  </main>
                  <script src="app.js"></script>
                </body>
                </html>
            """.trimIndent()
        ),
        StudioFile(
            path = "styles.css",
            content = """
                :root {
                  --bg: #0b0e14;
                  --card: #121a24;
                  --accent: #00d09c;
                  --text: #eef4f8;
                  --muted: #93a3b5;
                }
                * { box-sizing: border-box; }
                body {
                  margin: 0;
                  font-family: system-ui, -apple-system, sans-serif;
                  background: var(--bg);
                  color: var(--text);
                  padding: 20px;
                }
                .hero {
                  background: linear-gradient(135deg, #10202b, #0d161f);
                  border: 1px solid rgba(0, 208, 156, 0.25);
                  border-radius: 18px;
                  padding: 24px;
                  text-align: center;
                  margin-bottom: 18px;
                }
                .badge {
                  display: inline-block;
                  padding: 4px 10px;
                  border-radius: 99px;
                  background: rgba(0, 208, 156, 0.14);
                  color: var(--accent);
                  font-size: 12px;
                }
                button {
                  margin-top: 12px;
                  background: var(--accent);
                  color: #061310;
                  border: none;
                  padding: 10px 20px;
                  border-radius: 12px;
                  font-weight: 700;
                  cursor: pointer;
                }
                .cards {
                  display: grid;
                  gap: 12px;
                  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
                }
                .card {
                  background: var(--card);
                  border: 1px solid rgba(255, 255, 255, 0.08);
                  border-radius: 14px;
                  padding: 16px;
                }
                p { color: var(--muted); line-height: 1.6; }
            """.trimIndent()
        ),
        StudioFile(
            path = "app.js",
            content = """
                document.getElementById("ctaBtn")?.addEventListener("click", () => {
                  const now = new Date().toLocaleTimeString("ar-SY");
                  console.log("تم النقر على زر البدء الساعة " + now);
                  alert("أهلاً بك في $projectName!");
                });
            """.trimIndent()
        )
    )

    private fun createWebAppFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            path = "index.html",
            content = """
                <!DOCTYPE html>
                <html lang="ar" dir="rtl">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>$projectName</title>
                  <link rel="stylesheet" href="styles.css" />
                </head>
                <body>
                  <div class="app-shell">
                    <h1>$projectName</h1>
                    <div class="composer">
                      <input id="taskInput" type="text" placeholder="أضف مهمة جديدة..." />
                      <button id="addBtn" type="button">إضافة</button>
                    </div>
                    <ul id="taskList"></ul>
                  </div>
                  <script src="app.js"></script>
                </body>
                </html>
            """.trimIndent()
        ),
        StudioFile(
            path = "styles.css",
            content = """
                body {
                  margin: 0;
                  font-family: system-ui, sans-serif;
                  background: #0c1118;
                  color: #edf3f8;
                  padding: 18px;
                }
                .app-shell { max-width: 560px; margin: 0 auto; }
                .composer { display: flex; gap: 8px; margin-bottom: 14px; }
                input {
                  flex: 1;
                  padding: 10px 12px;
                  border-radius: 10px;
                  border: 1px solid #263345;
                  background: #141c27;
                  color: #fff;
                }
                button {
                  padding: 10px 16px;
                  border-radius: 10px;
                  border: none;
                  background: #00d09c;
                  color: #061411;
                  font-weight: 700;
                }
                ul { list-style: none; padding: 0; display: grid; gap: 8px; }
                li {
                  background: #141c27;
                  border: 1px solid #223041;
                  padding: 10px 12px;
                  border-radius: 10px;
                  display: flex;
                  justify-content: space-between;
                }
            """.trimIndent()
        ),
        StudioFile(
            path = "app.js",
            content = """
                const list = document.getElementById("taskList");
                const input = document.getElementById("taskInput");
                document.getElementById("addBtn")?.addEventListener("click", () => {
                  const val = (input?.value || "").trim();
                  if (!val || !list) return;
                  const li = document.createElement("li");
                  li.textContent = val;
                  list.appendChild(li);
                  input.value = "";
                  console.log("أُضيفت مهمة:", val);
                });
            """.trimIndent()
        )
    )

    private fun createUtilityFiles(projectName: String): List<StudioFile> = listOf(
        StudioFile(
            path = "main.py",
            content = """
                # $projectName
                def solve(items: list[int]) -> dict:
                    return {
                        "count": len(items),
                        "sum": sum(items),
                    }

                if __name__ == "__main__":
                    print(solve([10, 20, 30]))
            """.trimIndent()
        ),
        StudioFile(
            path = "README.md",
            content = "# $projectName\n\nأداة برمجية من إنشاء استوديو Sham AI."
        )
    )

    /**
     * Bundles multi-file HTML + relative CSS/JS files in the project workspace into one playable
     * HTML string with safe console/error capture bridge for real WebView live preview.
     */
    fun buildWebPreviewHtml(files: List<StudioFile>): String? {
        val htmlFile = files.firstOrNull { it.path.equals("index.html", ignoreCase = true) }
            ?: files.firstOrNull { it.path.endsWith(".html", ignoreCase = true) || it.path.endsWith(".htm", ignoreCase = true) }
            ?: return null

        val fileMap = files.associateBy { it.path.trimStart('/').lowercase() }
        var doc = htmlFile.content

        val linkRegex = Regex("<link\\b[^>]*href=[\"']([^\"']+\\.css)[\"'][^>]*>", RegexOption.IGNORE_CASE)
        doc = linkRegex.replace(doc) { match ->
            val ref = match.groupValues[1].trimStart('/', '.').lowercase()
            val css = fileMap[ref]?.content ?: fileMap[ref.substringAfterLast('/')]?.content
            if (css != null) "<style>\n$css\n</style>" else match.value
        }

        val scriptRegex = Regex("<script\\b[^>]*src=[\"']([^\"']+\\.js)[\"'][^>]*>\\s*</script>", RegexOption.IGNORE_CASE)
        doc = scriptRegex.replace(doc) { match ->
            val ref = match.groupValues[1].trimStart('/', '.').lowercase()
            val js = fileMap[ref]?.content ?: fileMap[ref.substringAfterLast('/')]?.content
            if (js != null) "<script>\n$js\n</script>" else match.value
        }

        val consoleHook = """
            <script>
              (function() {
                if (window.__shamHooked) return;
                window.__shamHooked = true;
                var origLog = console.log, origErr = console.error;
                function send(level, args) {
                  try {
                    if (window.ShamPreviewBridge && window.ShamPreviewBridge.onConsole) {
                      var msg = Array.prototype.slice.call(args).map(String).join(" ");
                      window.ShamPreviewBridge.onConsole(level, msg);
                    }
                  } catch (_) {}
                }
                console.log = function() { send("LOG", arguments); origLog.apply(console, arguments); };
                console.error = function() { send("ERR", arguments); origErr.apply(console, arguments); };
                window.addEventListener("error", function(ev) {
                  send("ERR", [ev.message + " (line " + ev.lineno + ")"]);
                });
              })();
            </script>
        """.trimIndent()

        val headMatch = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(doc)
        return if (headMatch != null) {
            doc.replaceRange(headMatch.range, "${headMatch.value}\n$consoleHook")
        } else {
            "$consoleHook\n$doc"
        }
    }
}
