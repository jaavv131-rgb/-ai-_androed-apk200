package com.example.coding

object StudioProjectTemplates {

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
