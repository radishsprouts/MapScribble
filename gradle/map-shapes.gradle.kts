// 地図 MOD の「形」ごとのソースセットと、MapModRanges（版の範囲の定数）の生成。
// 全構成のビルド定義（build.*.gradle.kts）から `apply(from = rootProject.file("gradle/map-shapes.gradle.kts"))` で読む
// （設計は docs/design/v0.5-legacy-versions.md の 13.2.5・13.4.3・13.5）。
//
// 呼ぶ側（各ビルド定義）は、このスクリプトを読む前に、ローダーごとの違いを extra に置く:
//   mapShapeSetup  : (SourceSet) -> Unit        … 形のソースセットを、そのローダーの開発環境へ載せる（Mod の登録など）
//   mapShapeAddMod : (SourceSet, Dependency) -> Unit … 地図 MOD の jar（推移依存なしの依存）を、そのソースセットの compileOnly に載せる
//   mapShapeAddJar : (SourceSet, Dependency) -> Unit … 地図 MOD の jar が同梱していた jar（Xaero Lib・JourneyMap の API）を載せる
//   mapShapeLoader : String                     … "fabric" / "forge" / "neoforge"（同梱の jar の場所を決める）
// 形の行（versions/<構成>/gradle.properties の map_*_compile）が無い形は、ソースセットを作らない。
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

// 地図 MOD の jar の中に同梱されている jar（Fabric は META-INF/jars、Forge・NeoForge は META-INF/jarjar）のうち、
// 名前に指定の文字列を含むものを取り出す。取り出した jar は MapScribble の jar に入れない（compileOnly だけ）
@CacheableTask
abstract class ExtractNestedJars : DefaultTask() {
    @get:Classpath
    abstract val source: ConfigurableFileCollection

    @get:Input
    abstract val nameContains: ListProperty<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun extract() {
        NestedJars.extract(source.files, nameContains.get(), outputDir.get().asFile)
    }
}

// 取り出しの本体。タスクと、Fabric（remap）の構成の先取り（mapShapeEagerNested）の両方が使う
object NestedJars {
    fun extract(sources: Set<java.io.File>, nameContains: List<String>, out: java.io.File) {
        out.deleteRecursively()
        out.mkdirs()
        val wanted = nameContains.map { it.lowercase() }
        var found = 0
        // 同梱の jar（名前を問わず）の数。0 なら、その版の地図 MOD は何も同梱しない版である
        var bundled = 0
        for (jar in sources) {
            ZipFile(jar).use { zip ->
                for (entry in zip.entries()) {
                    val name = entry.name
                    if (entry.isDirectory || !name.endsWith(".jar")) continue
                    if (!name.startsWith("META-INF/jars/") && !name.startsWith("META-INF/jarjar/")) continue
                    bundled++
                    val base = name.substringAfterLast('/')
                    if (wanted.none { base.lowercase().contains(it) }) continue
                    zip.getInputStream(entry).use { input ->
                        java.io.File(out, base).outputStream().use { output -> input.copyTo(output) }
                    }
                    found++
                }
            }
        }
        // 同梱の jar が一つも無い版（Xaero's World Map 1.39.x の 1.20.6 等。Xaero Lib がまだ別の jar に分かれておらず、
        // ScreenBase などの型が地図 MOD の jar 自身に入っている）は、取り出すものが無いのが正しい。空のまま成功にする。
        // 同梱の jar が有るのに目当ての名前が無い時（同梱の名前が変わった等）は、取り違えを見逃さないよう失敗にする
        check(found > 0 || bundled == 0) {
            "${sources.map { it.name }} には同梱の jar が $bundled 個ありますが、${nameContains} を名前に含むものがありません"
        }
    }
}

@Suppress("UNCHECKED_CAST")
fun <T> extraOf(name: String): T = project.extensions.extraProperties.get(name) as T

val shapeLoader: String = extraOf("mapShapeLoader")
val shapeSetup: (SourceSet) -> Unit = extraOf("mapShapeSetup")
val shapeAddMod: (SourceSet, Dependency) -> Unit = extraOf("mapShapeAddMod")
val shapeAddJar: (SourceSet, Dependency) -> Unit = extraOf("mapShapeAddJar")
// true なら、同梱の jar の依存が解決される時に、その場で取り出す（Fabric の remap 構成。下の nested の節を参照）
val shapeEagerNested: Boolean = project.extensions.extraProperties.let { if (it.has("mapShapeEagerNested")) it.get("mapShapeEagerNested") as Boolean else false }

fun prop(name: String): String? = project.findProperty(name)?.toString()?.takeIf { it.isNotBlank() }
fun cap(s: String) = s.replaceFirstChar { it.uppercase() }
// 地図 MOD の jar は、その jar だけを使う（FTB Chunks の pom が引く Architectury・REI・Rhino 等は要らず、取れない版もある）
fun single(notation: Any): Dependency = dependencies.create(notation).also { (it as? ModuleDependency)?.isTransitive = false }

val sourceSets = extensions.getByType<SourceSetContainer>()
val mainSet = sourceSets.getByName("main")

// 形: (ソースセット名, プロパティの接頭辞)。13.5 の並び
val allShapes = listOf(
    "mapJourneymap5" to "map_jm5",
    "mapXaeroWorldmap" to "map_xwm",
    "mapXaeroMinimap" to "map_xmm",
    "mapXaeroMinimapLegacy" to "map_xmm_legacy",
    "mapFtbChunks" to "map_ftb",
    "mapFtbChunksLegacy" to "map_ftb_legacy",
)
val shapes = allShapes.filter { prop("${it.second}_compile") != null }

// --- MapModRanges（13.4.3 の全部の行から生成する Java の定数のクラス）---
val rangeKeys = listOf(
    "map_xwm_compile", "map_xwm_min", "map_xwm_dim_min",
    "map_xmm_compile", "map_xmm_min",
    "map_xmm_legacy_compile", "map_xmm_legacy_min",
    "map_jm5_compile", "map_jm5_min", "map_jm5_max", "map_jm5_modid",
    "map_ftb_compile", "map_ftb_library_compile", "map_ftb_min",
    "map_ftb_legacy_compile", "map_ftb_legacy_library_compile", "map_ftb_legacy_min",
    "jm6_center_min",
)
val rangeValues: Map<String, String?> = rangeKeys.associateWith { prop(it) }
val rangesDir = layout.buildDirectory.dir("generated/mapmodranges/java")
val generateMapModRanges = tasks.register("generateMapModRanges") {
    inputs.property("ranges", rangeValues.entries.joinToString("\n") { "${it.key}=${it.value}" })
    outputs.dir(rangesDir)
    val values = rangeValues
    val outDir = rangesDir
    doLast {
        val sb = StringBuilder()
        sb.append("// ビルドが versions/<構成>/gradle.properties の map_* の行から生成する（手で書き換えない）。\n")
        sb.append("// 値が無い形（その構成に行が無いもの）は null。下限・上端は実行時に jar の中の版の文字列と比べる値\n")
        sb.append("package io.github.radishsprouts.mapscribble.map.api;\n\n")
        sb.append("public final class MapModRanges {\n")
        sb.append("    private MapModRanges() {}\n\n")
        for ((key, value) in values) {
            val literal = if (value == null) "null" else "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
            sb.append("    public static final String ${key.uppercase()} = $literal;\n")
        }
        sb.append("}\n")
        val file = outDir.get().file("io/github/radishsprouts/mapscribble/map/api/MapModRanges.java").asFile
        file.parentFile.mkdirs()
        file.writeText(sb.toString(), Charsets.UTF_8)
    }
}

// --- mapapi（Minecraft とローダーに依存。地図 MOD には依存しない）---
// 形のソースセットも mapapi も、Minecraft・ローダーのクラスは main のコンパイルのクラスパスと同じ configuration から借りる。
// main のクラスパスには mapapi と形の出力を足すが、地図 MOD の jar は足さない（形の jar が同じ名前のクラスで衝突しないように）
val baseClasspath = configurations.getByName("compileClasspath")

val mapapi = sourceSets.create("mapapi") {
    java.srcDir(rangesDir)
    compileClasspath = baseClasspath
    runtimeClasspath = output + baseClasspath
}
tasks.named(mapapi.compileJavaTaskName) { dependsOn(generateMapModRanges) }
tasks.named("sourcesJar") { dependsOn(generateMapModRanges) }
shapeSetup(mapapi)

val shapeSets = shapes.map { (name, prefix) ->
    val ss = sourceSets.create(name) {
    }
    shapeSetup(ss)
    // 形のソースセットのコンパイルのクラスパス: mapapi の出力 + main と同じ Minecraft・ローダー + 形ごとの地図 MOD
    // 形の地図 MOD を先頭に置く。main の compileOnly には JourneyMap 6 本体などが載っていて、同じ名前のクラス
    // （journeymap.client.render.map.GridRenderer 等）が baseClasspath にもあると、javac は先に見つけた方を使うため
    ss.compileClasspath = configurations.getByName(ss.compileClasspathConfigurationName) + mapapi.output + baseClasspath
    ss.runtimeClasspath = ss.output + mapapi.output + baseClasspath

    // 地図 MOD の jar 本体
    shapeAddMod(ss, single(prop("${prefix}_compile")!!))
    // FTB Chunks は Library も要る（Chunks の型が Library の型を継承・引数にする）
    prop("${prefix}_library_compile")?.let { shapeAddMod(ss, single(it)) }

    // 同梱の jar（Xaero Lib・Fabric の JourneyMap 5 の API の jar）
    val nested = when (prefix) {
        "map_xwm", "map_xmm" -> listOf("xaerolib")
        "map_jm5" -> if (shapeLoader == "fabric") listOf("journeymap-api") else emptyList()
        else -> emptyList()
    }
    if (nested.isNotEmpty()) {
        val rawName = "${name}Jars"
        val raw = configurations.create(rawName) {
            isCanBeConsumed = false
            isCanBeResolved = true
            isTransitive = false
        }
        dependencies.add(rawName, prop("${prefix}_compile")!!)
        val extract = tasks.register<ExtractNestedJars>("extract${cap(name)}NestedJars") {
            source.from(raw)
            nameContains.set(nested)
            outputDir.set(layout.buildDirectory.dir("mapshapes/$name-nested"))
        }
        val nestedDir = layout.buildDirectory.dir("mapshapes/$name-nested")
        val nestedFiles = if (shapeEagerNested) {
            // Loom は mod 系の configuration（remap が要る Fabric）の依存を、タスクの実行より前の設定の段階で解決して
            // 開発名へ変換する。依存をタスクの出力へ向けるだけでは、その時点の取り出しは未実行で、変換される jar が0個になる
            // （clean 直後のビルドで xaero.lib.client.config が見つからない原因。取り出し済みの2回目は通る）。
            // そのため、依存が解決される時にここで取り出す。タスクは同じ結果を作り直すだけ
            files(provider {
                val dir = nestedDir.get().asFile
                NestedJars.extract(raw.resolve(), nested, dir)
                dir.listFiles { f -> f.name.endsWith(".jar") }!!.toList()
            })
        } else {
            files(extract.map { it.outputDir.asFileTree.matching { include("*.jar") } }).builtBy(extract)
        }
        shapeAddJar(ss, single(nestedFiles))
        // 依存の builtBy はローダーごとの configuration（Loom の remap 等）を通ると伝わらないことがあるので、
        // 形のコンパイルが取り出しの後に動くことを、タスクの依存として直接結ぶ（clean からでも先に取り出される）
        tasks.named(ss.compileJavaTaskName) { dependsOn(extract) }
    }
    ss
}

// --- main・試験・jar への接続 ---
val allMapSets = listOf(mapapi) + shapeSets
mainSet.compileClasspath += files(allMapSets.map { it.output })
mainSet.runtimeClasspath += files(allMapSets.map { it.output })
for (testName in listOf("test", "gametest")) {
    sourceSets.findByName(testName)?.let { ts ->
        ts.compileClasspath += files(allMapSets.map { it.output })
        ts.runtimeClasspath += files(allMapSets.map { it.output })
    }
}
tasks.named<Jar>("jar") {
    allMapSets.forEach { from(it.output) }
}
tasks.named<Jar>("sourcesJar") {
    allMapSets.forEach { from(it.allSource) }
}

// JourneyMap 6 本体（jm/MapProjection と gametest が型付きで呼ぶ）。JourneyMap 6 の構成（jm6_center_min がある構成）だけ
// main の compileOnly に載せる。jm_version がその構成の JourneyMap 6（開発用クライアントに入れる版）
if (prop("jm6_center_min") != null && prop("jm_version") != null) {
    shapeAddMod(mainSet, single("maven.modrinth:journeymap:${prop("jm_version")}"))
    sourceSets.findByName("gametest")?.let { shapeAddMod(it, single("maven.modrinth:journeymap:${prop("jm_version")}")) }
}

// 設定の値を、各ビルド定義が使えるよう extra に置く
project.extensions.extraProperties.set("mapShapeNames", shapes.map { it.second })
// 形ごとの Mixin 設定（src/<形のソースセット名>/resources/mapscribble.<形のソースセット名>.mixins.json）のうち、実在するものの名前。
// 各ビルド定義が fabric.mod.json の "mixins" などへ並べる。ファイルが無い形（まだ Mixin を持たない形）は並べない
project.extensions.extraProperties.set("mapMixinConfigs", shapes.map { it.first }.filter {
    rootProject.file("src/$it/resources/mapscribble.$it.mixins.json").isFile
}.map { "mapscribble.$it.mixins.json" })
