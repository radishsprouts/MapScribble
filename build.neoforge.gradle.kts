// NeoForge (1.20.6〜26.3) クライアント MOD
import java.util.Properties

plugins {
    `java`
    id("net.neoforged.moddev") version "2.0.148"
}

val localProps = file("gradle.properties")
if (localProps.exists()) {
    val props = Properties()
    localProps.reader(Charsets.UTF_8).use { props.load(it) }
    for (name in props.stringPropertyNames()) {
        project.extensions.extraProperties.set(name.trim('\uFEFF'), props.getProperty(name))
    }
}

sc.constants["fabric"] = false
sc.constants["neoforge"] = true
sc.constants["forge"] = false

// 地図 MOD の形（13.5）ごとの Stonecutter の定数。versions/<構成>/gradle.properties に map_*_compile の行がある形だけ真
for (shape in listOf("map_jm5", "map_xwm", "map_xmm", "map_xmm_legacy", "map_ftb", "map_ftb_legacy")) {
    sc.constants[shape] = project.hasProperty("${shape}_compile")
}

val minecraftVersion: String = sc.current.version
val javaVer = if (sc.eval(minecraftVersion, ">=26.1")) 25 else 21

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
version = "${rootProject.version}+$minecraftVersion-neoforge"

repositories {
    mavenCentral()
    maven("https://maven.blamejared.com") { name = "BlameJared" }
    maven("https://api.modrinth.com/maven") { name = "Modrinth" }
    // FTB Chunks・FTB Library（コンパイルだけに使う。地図 MOD の連携用）
    maven("https://maven.ftb.dev/releases") {
        name = "FTB"
        content { includeGroup("dev.ftb.mods") }
    }
}

neoForge {
    version = project.property("neoforge_version").toString()
    // hashed seed（BiomeManager.biomeZoomSeed）を読むための Access Transformer（compat/WorldIdentityCompat）
    accessTransformers.from(rootProject.file("src/main/accesstransformer/mojmap.cfg"))
    validateAccessTransformers = true
    runs {
        create("client") {
            client()
        }
    }
    mods {
        create("mapscribble") {
            sourceSet(sourceSets.main.get())
        }
    }
}

dependencies {
    // JourneyMap API: compile time only. Never bundled in the jar.
    // jm_api_version は versions/<構成>/gradle.properties に置く。
    // API 2.0 系の配布が無い構成（1.20.6 等）は置かず、この行を飛ばす
    project.findProperty("jm_api_version")?.let {
        compileOnly("info.journeymap:journeymap-api-neoforge:$it") { isTransitive = false }
    }
    // JourneyMap 本体: 開発用クライアントでだけ読み込む（mod の jar なので runtimeOnly で run に載る。MOD の jar には入らない）。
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
// NeoForge は Minecraft の名前が実行時もそのまま（Mojang 名）なので、地図 MOD の jar は普通の compileOnly に載せる
extra["mapShapeLoader"] = "neoforge"
extra["mapShapeSetup"] = { ss: SourceSet ->
    neoForge.addModdingDependenciesTo(ss)
    neoForge.mods.getByName("mapscribble").sourceSet(ss)
}
extra["mapShapeAddMod"] = { ss: SourceSet, dep: Dependency ->
    dependencies.add(ss.compileOnlyConfigurationName, dep)
    Unit
}
extra["mapShapeAddJar"] = { ss: SourceSet, dep: Dependency ->
    dependencies.add(ss.compileOnlyConfigurationName, dep)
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
    exclude("META-INF/mods.toml", "fabric.mod.json")
    from(rootProject.file("src/main/accesstransformer/mojmap.cfg")) {
        into("META-INF"); rename { "accesstransformer.cfg" }
    }
    val props = mapOf(
        "version" to rootProject.version.toString(),
        "minecraft" to minecraftVersion,
        // Minecraft の対応範囲（Maven 形式。versions/<構成>/gradle.properties に置く）。
        // この構成向けの jar が別のマイナー版で読み込まれないよう、上限を持つ範囲を入れる
        "mc_version_range" to project.property("mc_version_range").toString(),
        // NeoForge 自体の範囲は下限だけにする。上限を入れると、将来のローダー更新で読み込めなくなる
        "loader" to project.property("neoforge_version").toString()
    )
    props.forEach { (key, value) -> inputs.property(key, value) }
    filesMatching("META-INF/*.toml") {
        expand(props)
    }
    // 形ごとの Mixin 設定（gradle/map-shapes.gradle.kts が実在するものだけ集める）を `[[mixins]]` として追記する。無ければ何もしない
    @Suppress("UNCHECKED_CAST")
    val mixinConfigs = project.extra["mapMixinConfigs"] as List<String>
    inputs.property("map_mixin_configs", mixinConfigs)
    if (mixinConfigs.isNotEmpty()) {
        doLast {
            val toml = File(destinationDir, "META-INF/neoforge.mods.toml")
            val added = mixinConfigs.joinToString("") { "\n[[mixins]]\nconfig=\"$it\"\n" }
            toml.writeText(toml.readText(Charsets.UTF_8) + added, Charsets.UTF_8)
        }
    }
}
