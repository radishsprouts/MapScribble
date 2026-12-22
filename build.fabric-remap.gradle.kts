// Fabric (1.20.1〜1.21.11 難読化・Mojang公式マッピング) クライアント MOD
import groovy.json.JsonGenerator
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    `java`
    id("net.fabricmc.fabric-loom-remap") version "1.18.2"
}

val localProps = file("gradle.properties")
if (localProps.exists()) {
    val props = Properties()
    localProps.reader(Charsets.UTF_8).use { props.load(it) }
    for (name in props.stringPropertyNames()) {
        project.extensions.extraProperties.set(name.trim('\uFEFF'), props.getProperty(name))
    }
}

sc.constants["fabric"] = true
sc.constants["neoforge"] = false
sc.constants["forge"] = false

// 地図 MOD の形（13.5）ごとの Stonecutter の定数。versions/<構成>/gradle.properties に map_*_compile の行がある形だけ真
for (shape in listOf("map_jm5", "map_xwm", "map_xmm", "map_xmm_legacy", "map_ftb", "map_ftb_legacy")) {
    sc.constants[shape] = project.hasProperty("${shape}_compile")
}

val minecraftVersion: String = sc.current.version
// Mojang は Minecraft 1.20.5 以降で Java 21 を配るので、それに合わせる（1.20.1 は 17）
val javaVer = if (sc.eval(minecraftVersion, ">=1.20.5")) 21 else 17

// JourneyMap API 2.0 系（journeymap.api.v2）の配布が無い構成（1.20.6 等）は jm_api_version を置かない。
// その構成では v2 API を使う jm/ パッケージと compat/JmCompat.java をコンパイルから外す
// （JourneyMap との連携は map/jm の JourneyMapLegacyAdapter が JourneyMap 本体のクラスを直接呼んで担うので、機能は落ちない）
val hasJmApi = project.findProperty("jm_api_version") != null
if (!hasJmApi) {
    sourceSets.main {
        java {
            exclude(
                "io/github/radishsprouts/mapscribble/jm/**",
                "io/github/radishsprouts/mapscribble/compat/JmCompat.java"
            )
        }
    }
}

base.archivesName.set("mapscribble")
version = "${rootProject.version}+$minecraftVersion-fabric"

repositories {
    mavenCentral()
    maven("https://maven.blamejared.com") { name = "BlameJared" }
    maven("https://api.modrinth.com/maven") { name = "Modrinth" }
    // FTB Chunks・FTB Library（コンパイルだけに使う。地図 MOD の連携用）
    maven("https://maven.ftb.dev/releases") {
        name = "FTB"
        content { includeGroup("dev.ftb.mods") }
    }
    // JourneyMap の旧 API（1.18.2・1.19.2 の開発用クライアントでだけ使う。下の jm_legacy_api_runtime）
    maven("https://jm.gserv.me/repository/maven-public/") {
        name = "JourneyMap"
        content { includeModule("info.journeymap", "journeymap-api") }
    }
}

// hashed seed（BiomeManager.biomeZoomSeed）を読むための Access Widener（compat/WorldIdentityCompat）。
// 共有の resources には置かず、この構成の名前（named）のファイルだけを jar の直下へ固定の名前で入れる
loom {
    accessWidenerPath = rootProject.file("src/main/accesswidener/named.accesswidener")
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())

    modImplementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${project.property("fabric_api_version")}")

    // JourneyMap API: compile time only. Never bundled in the jar.
    // jm_api_version は versions/<構成>/gradle.properties に置く。
    // API 2.0 系の配布が無い構成（1.20.6 等）は置かず、この行を飛ばす
    project.findProperty("jm_api_version")?.let {
        modCompileOnly("info.journeymap:journeymap-api-fabric:$it") { isTransitive = false }
    }
    // JourneyMap 本体: 開発用クライアントでだけ読み込む（jar には入らない）。
    // jm_version は versions/<構成>/gradle.properties に置く。JourneyMap の配布が無い構成は置かず、この行を飛ばす
    project.findProperty("jm_version")?.let { "modLocalRuntime"("maven.modrinth:journeymap:$it") }

    // JourneyMap 5.x の Fabric 版（1.18.2・1.19.2）は、API（journeymap.client.api）を jar の中（META-INF/jars/）に
    // 同梱している。利用者の環境では Fabric Loader が同梱の jar を読むが、loom の開発用の実行は読まないので、
    // JourneyMap 本体が API のクラスを見つけられずに落ちる。そこで同梱と同じ版の API を JourneyMap の maven から取り、
    // 開発用クライアントでだけ読み込む（jar には入らない）。jm_legacy_api_runtime は versions/<構成>/gradle.properties に
    // 日付入りの固定の版で置く（SNAPSHOT の最新に流されないように）
    project.findProperty("jm_legacy_api_runtime")?.let {
        "modLocalRuntime"("info.journeymap:journeymap-api:$it") { isTransitive = false }
    }

    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    withSourcesJar()
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaVer))
    }
}

// 地図 MOD の形ごとのソースセットと MapModRanges（gradle/map-shapes.gradle.kts）。
// Fabric（難読化）の地図 MOD の jar は intermediary 名なので、mod 系の configuration（Loom が開発名へ変換する）に載せる
loom {
    mods {
        register("mapscribble") { sourceSet(sourceSets.main.get()) }
    }
}
fun remapCompileOnly(ss: SourceSet) = if (ss.name == "main") "modCompileOnly" else "mod" + ss.name.replaceFirstChar { it.uppercase() } + "CompileOnly"
extra["mapShapeLoader"] = "fabric"
// Loom が mod 系の依存をタスクの実行より前に変換するので、同梱の jar は依存の解決時に取り出す（gradle/map-shapes.gradle.kts）
extra["mapShapeEagerNested"] = true
extra["mapShapeSetup"] = { ss: SourceSet ->
    loom.createRemapConfigurations(ss)
    loom.mods.getByName("mapscribble").sourceSet(ss)
}
extra["mapShapeAddMod"] = { ss: SourceSet, dep: Dependency ->
    dependencies.add(remapCompileOnly(ss), dep)
    Unit
}
extra["mapShapeAddJar"] = { ss: SourceSet, dep: Dependency ->
    // 同梱の jar（Xaero Lib・JourneyMap の API）は Fabric 用の jar なので intermediary 名で、Screen（class_437）や
    // ResourceKey（class_5321）を継承・引数にする。remap しない compileOnly へ載せると、Minecraft（Mojang 名）と型が合わず
    // 「class_437にアクセスできません」で落ちる（2026-11-18 の clean ビルドで確認）。取り出したファイルの依存も、
    // 地図 MOD の本体と同じく Loom の remap の構成（mod*CompileOnly）へ載せ、開発名へ変換させる。
    // 取り出しが先に動くことは、gradle/map-shapes.gradle.kts が形の compile の dependsOn で結ぶ
    dependencies.add(remapCompileOnly(ss), dep)
    Unit
}
apply(from = rootProject.file("gradle/map-shapes.gradle.kts"))

tasks.withType<JavaCompile>().configureEach {
    options.release.set(javaVer)
}

tasks.withType<JavaExec>().matching { it.name == "runClient" }.configureEach {
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(javaVer))
    })
}

tasks.withType<Test> {
    useJUnitPlatform()
}

tasks.processResources {
    filteringCharset = "UTF-8"
    from(rootProject.file("src/main/accesswidener/named.accesswidener")) {
        rename { "mapscribble.accesswidener" }
    }
    exclude("META-INF/mods.toml", "META-INF/neoforge.mods.toml")
    val props = mapOf(
        "version" to rootProject.version.toString(),
        // fabric.mod.json の depends.minecraft へ入れる範囲。Fabric の `~x.y.z` は
        // 「>=x.y.z かつ次のマイナー未満」なので、この構成のパッチ更新では読み込めるが、
        // 別のマイナー版では読み込まれない（版そのものを入れると、1.20.2 のようなパッチ版で弾かれる）
        "minecraft" to "~$minecraftVersion",
        "loader" to providers.gradleProperty("loader_version").get(),
        "java" to javaVer.toString()
    )
    props.forEach { (key, value) -> inputs.property(key, value) }
    inputs.property("has_jm_api", hasJmApi)
    filesMatching("fabric.mod.json") {
        expand(props)
    }
    // fabric.mod.json は厳密な JSON なので条件付きの記述を置けない。JourneyMap API 2.0 系を使わない構成では
    // journeymap エントリポイントのクラス（jm/MapScribblePlugin）がコンパイルされず、残すと JourneyMap 側から
    // 呼ばれて落ちる。そこで展開後の fabric.mod.json から journeymap エントリポイントを取り除く。
    // jm_api_version が有る構成では何もしない（出力は今までと一字も変わらない）
    // 形ごとの Mixin 設定（gradle/map-shapes.gradle.kts が実在するものだけ集める）も同じ所で "mixins" に並べる。無ければ何もしない
    @Suppress("UNCHECKED_CAST")
    val mixinConfigs = project.extra["mapMixinConfigs"] as List<String>
    inputs.property("map_mixin_configs", mixinConfigs)
    // doLast の中でスクリプトの値を触ると configuration cache に載らないので、ローカルの値に取り出して使う
    val dropJourneymap = !hasJmApi
    if (dropJourneymap || mixinConfigs.isNotEmpty()) {
        doLast {
            val modJson = File(destinationDir, "fabric.mod.json")
            @Suppress("UNCHECKED_CAST")
            val root = JsonSlurper().parseText(modJson.readText(Charsets.UTF_8)) as MutableMap<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val entrypoints = root["entrypoints"] as? MutableMap<String, Any?>
            if (dropJourneymap) entrypoints?.remove("journeymap")
            if (mixinConfigs.isNotEmpty()) root["mixins"] = mixinConfigs
            val generator = JsonGenerator.Options().disableUnicodeEscaping().build()
            modJson.writeText(JsonOutput.prettyPrint(generator.toJson(root)) + "\n", Charsets.UTF_8)
        }
    }
}
