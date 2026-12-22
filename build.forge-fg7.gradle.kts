// Minecraft Forge (1.20.6 以降) クライアント MOD。ForgeGradle 7 を使う。
// 1.20.1 の Forge だけは userdev の形が違うので build.forge.gradle.kts（legacyforge）が担当する。
import java.util.Properties

plugins {
    `java`
    id("net.minecraftforge.gradle") version "7.0.40"
}

val localProps = file("gradle.properties")
if (localProps.exists()) {
    val props = Properties()
    localProps.reader(Charsets.UTF_8).use { props.load(it) }
    for (name in props.stringPropertyNames()) {
        project.extensions.extraProperties.set(name.trim('﻿'), props.getProperty(name))
    }
}

sc.constants["fabric"] = false
sc.constants["neoforge"] = false
sc.constants["forge"] = true

// 地図 MOD の形（13.5）ごとの Stonecutter の定数。versions/<構成>/gradle.properties に map_*_compile の行がある形だけ真
for (shape in listOf("map_jm5", "map_xwm", "map_xmm", "map_xmm_legacy", "map_ftb", "map_ftb_legacy")) {
    sc.constants[shape] = project.hasProperty("${shape}_compile")
}

val minecraftVersion: String = sc.current.version
// 26.1 以降の Minecraft は非難読化なので、マッピングの指定が要らない
val obfuscated = !sc.eval(minecraftVersion, ">=26.1")
// Mojang が 26.1 以降で Java 25 を配るので、それに合わせる（1.20.6〜1.21.11 は 21）
val javaVer = if (sc.eval(minecraftVersion, ">=26.1")) 25 else 21

val forgeVersion: String = project.property("forge_version").toString()
// mods.toml の loaderVersion / forge の versionRange に差し込むメジャー版（1.21.11-61.2.4 → 61）
val fmlMajor: String = forgeVersion.substringAfterLast('-').substringBefore('.')

// JourneyMap API 2.0 系（journeymap.api.v2）の配布が無い構成（1.20.6 等）は jm_api_version を置かない。
// その構成では v2 API を使う jm/ パッケージと compat/JmCompat.java をコンパイルから外す
// （JourneyMap との連携は map/jm の JourneyMapLegacyAdapter が JourneyMap 本体のクラスを直接呼んで担うので、機能は落ちない）
if (project.findProperty("jm_api_version") == null) {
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
version = "${rootProject.version}+$minecraftVersion-forge"

val mc = minecraft

repositories {
    mc.mavenizer(this)
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
    mavenCentral()
    maven("https://maven.blamejared.com") { name = "BlameJared" }
    maven("https://api.modrinth.com/maven") { name = "Modrinth" }
    // FTB Chunks・FTB Library（コンパイルだけに使う。地図 MOD の連携用）
    maven("https://maven.ftb.dev/releases") {
        name = "FTB"
        content { includeGroup("dev.ftb.mods") }
    }
}

minecraft {
    // hashed seed（BiomeManager.biomeZoomSeed）を読むための Access Transformer（compat/WorldIdentityCompat）
    accessTransformers.from(rootProject.file("src/main/accesstransformer/mojmap.cfg"))
    if (obfuscated) {
        mappings("official", minecraftVersion)
    }
    runs {
        create("client") {
            workingDir.set(layout.projectDirectory.dir("run"))
        }
    }
}

dependencies {
    implementation(minecraft.dependency("net.minecraftforge:forge:$forgeVersion"))

    // JourneyMap API: compile time only. Never bundled in the jar.
    // jm_api_version は versions/<構成>/gradle.properties に置く。
    // API 2.0 系の配布が無い構成（1.20.6 等）は置かず、この行を飛ばす
    project.findProperty("jm_api_version")?.let {
        compileOnly("info.journeymap:journeymap-api-forge:$it") { isTransitive = false }
    }
    // JourneyMap 本体: 開発用クライアントでだけ読み込む（MOD の jar には入らない）。
    // jm_version は versions/<構成>/gradle.properties に置く。JourneyMap の配布が無い構成は置かず、この行を飛ばす
    project.findProperty("jm_version")?.let { runtimeOnly("maven.modrinth:journeymap:$it") }

    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.google.code.gson:gson:2.10.1")
    testImplementation("org.slf4j:slf4j-api:2.0.12")
    testRuntimeOnly("org.slf4j:slf4j-simple:2.0.12")
}

java {
    withSourcesJar()
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaVer))
    }
}

// 地図 MOD の形ごとのソースセットと MapModRanges（gradle/map-shapes.gradle.kts）。
// ForgeGradle 7 では、地図 MOD の jar は（開発用クライアントに載せる JourneyMap と同じく）普通の依存として compileOnly に載せる。
// Minecraft と Forge は main と同じ configuration から借りる（形のソースセットのクラスパスは map-shapes が組む）
extra["mapShapeLoader"] = "forge"
extra["mapShapeSetup"] = { _: SourceSet -> }
extra["mapShapeAddMod"] = { ss: SourceSet, dep: Dependency ->
    dependencies.add(ss.compileOnlyConfigurationName, dep)
    Unit
}
extra["mapShapeAddJar"] = { ss: SourceSet, dep: Dependency ->
    dependencies.add(ss.compileOnlyConfigurationName, dep)
    Unit
}
apply(from = rootProject.file("gradle/map-shapes.gradle.kts"))

// 形ごとの Mixin（src/<形>/resources/mapscribble.<形>.mixins.json が実在する形だけ。無ければ何もしない）。
// 1.20.6 以降は公式名のまま動くので refmap は要らない（注釈処理器も不要）。Forge の fmlcore には mods.toml の [[mixins]] を扱う処理が無く、
// Mixin 本体（org.spongepowered.asm.launch.platform.MixinPlatformAgentDefault#prepare）が jar の manifest の MixinConfigs を読むので、
// jar の manifest に並べる。Mixin の注釈・IMixinConfigPlugin は Forge の依存からコンパイルのクラスパスに入る
@Suppress("UNCHECKED_CAST")
val mixinConfigs = project.extra["mapMixinConfigs"] as List<String>
if (mixinConfigs.isNotEmpty()) {
    tasks.jar {
        manifest.attributes(mapOf("MixinConfigs" to mixinConfigs.joinToString(",")))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaVer)
}

tasks.withType<Test> {
    // この構成の試験には Minecraft のクラスが入らないので、Minecraft のクラスを読み込む試験（@Tag("needs-minecraft")）は Fabric の構成でだけ回す
    useJUnitPlatform { excludeTags("needs-minecraft") }
}

// Minecraft のクラスをコンパイルの時点で参照する試験（クラス名が NeedsMinecraftTest で終わる）は、この構成ではコンパイルの対象から外す
// （試験のクラスパスに Minecraft が入らない。実行の時に外すだけでは compileTestJava が落ちる）。今後同じ種類の試験は同じ名前にする
sourceSets.test {
    java.exclude("**/*NeedsMinecraftTest.java")
}

tasks.processResources {
    filteringCharset = "UTF-8"
    exclude("META-INF/neoforge.mods.toml", "fabric.mod.json")
    from(rootProject.file("src/main/accesstransformer/mojmap.cfg")) {
        into("META-INF"); rename { "accesstransformer.cfg" }
    }
    val props = mapOf(
        "version" to rootProject.version.toString(),
        "minecraft" to minecraftVersion,
        "loader" to forgeVersion,
        // 新しい Forge の mods.toml は loaderVersion / forge の versionRange にメジャー版を使う
        "fml" to fmlMajor,
        "mc_range" to project.property("mc_version_range").toString()
    )
    props.forEach { (key, value) -> inputs.property(key, value) }
    filesMatching("META-INF/mods.toml") {
        expand(props)
    }
}
