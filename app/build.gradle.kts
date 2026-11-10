import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.agentlab.bex"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.agentlab.bex"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("androidx.core:core-ktx:1.17.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

// 固定尺寸必须来自 res 的有限规格，防止页面重新引入随意的 dp/sp 常量。
val verifyUiStyleResources = tasks.register("verifyUiStyleResources") {
    val sources = fileTree("src/main/java/com/agentlab/bex/layer02_ui") { include("**/*.kt") }
    inputs.files(sources)
    doLast {
        val literalDimension = Regex("""\b\d+(?:\.\d+)?\s*\.(?:dp|sp)\b|\bDp\(\s*\d""")
        val violations = sources.files.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val localCorner = file.name != "BexShapes.kt" &&
                    Regex("""\b(?:RoundedCornerShape|AbsoluteRoundedCornerShape|CutCornerShape)\s*\(""").containsMatchIn(line)
                val localMotion = file.name != "BexMotion.kt" &&
                    Regex("""\b(?:tween|spring|CubicBezierEasing)\s*\(""").containsMatchIn(line)
                val localWeight = file.name != "BexTheme.kt" &&
                    (Regex("""\bFontWeight\b""").containsMatchIn(line) ||
                        Regex("""\bfontWeight\s*=(?!\s*BexTheme\.defaultWeight\b)""").containsMatchIn(line))
                val nonDefaultWeight = file.name == "BexTheme.kt" &&
                    Regex("""\bFontWeight\s*(?:\.(?!Normal\b)\w+|\()""").containsMatchIn(line)
                if (literalDimension.containsMatchIn(line) || localCorner || localMotion || localWeight || nonDefaultWeight) "${file.name}:${index + 1}" else null
            }
        }
        check(violations.isEmpty()) {
            "Use BexStyle/BexTheme, BexShapes and BexMotion and the default text weight instead of local dimensions/corners/motion/weights: ${violations.joinToString()}"
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyUiStyleResources) }

/** language 是唯一文案源目录，输出仅进入 build，不在 res 中保留第二份源文件。 */
abstract class GenerateBexLanguages : DefaultTask() {
    @get:InputDirectory abstract val languageDirectory: DirectoryProperty
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val source = languageDirectory.get().asFile
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        fun entries(name: String): Map<String, Pair<String, Int>> {
            val document = factory.newDocumentBuilder().parse(source.resolve(name))
            check(document.documentElement.tagName == "resources") { "$name must have a resources root" }
            val nodes = document.documentElement.childNodes
            val result = linkedMapOf<String, Pair<String, Int>>()
            for (index in 0 until nodes.length) {
                val node = nodes.item(index) as? org.w3c.dom.Element ?: continue
                val key = node.getAttribute("name")
                check(key.isNotBlank() && key !in result) { "Duplicate or missing key in $name: $key" }
                check(node.tagName in setOf("string", "string-array", "plurals")) { "Unsupported language entry in $name: $key" }
                result[key] = node.tagName to node.getElementsByTagName("item").length
            }
            return result
        }
        check(entries("cn.xml") == entries("en.xml")) { "cn.xml and en.xml must have matching keys, types and array lengths" }
        mapOf("cn.xml" to "values", "en.xml" to "values-en").forEach { (file, qualifier) ->
            val destination = outputDirectory.file("$qualifier/strings.xml").get().asFile
            destination.parentFile.mkdirs()
            source.resolve(file).copyTo(destination, overwrite = true)
        }
    }
}
val generateBexLanguages = tasks.register<GenerateBexLanguages>("generateBexLanguages") {
    languageDirectory.set(layout.projectDirectory.dir("src/main/language"))
    outputDirectory.set(layout.buildDirectory.dir("generated/bexLanguages/res"))
}
androidComponents.onVariants { variant ->
    variant.sources.res?.addGeneratedSourceDirectory(generateBexLanguages, GenerateBexLanguages::outputDirectory)
}
