// 旧 Minecraft Forge (1.20.1) クライアント MOD
import java.util.Properties

plugins {
    `java`
    id("net.neoforged.moddev.legacyforge") version "2.0.148"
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
sc.constants["neoforge"] = false
sc.constants["forge"] = true

// 地図 MOD の形（13.5）ごとの Stonecutter の定数。versions/<構成>/gradle.properties に map_*_compile の行がある形だけ真
for (shape in listOf("map_jm5", "map_xwm", "map_xmm", "map_xmm_legacy", "map_ftb", "map_ftb_legacy")) {
    sc.constants[shape] = project.hasProperty("${shape}_compile")
}

val minecraftVersion: String = sc.current.version

// JourneyMap API 2.0 系（journeymap.api.v2）の配布が無い構成は jm_api_version を置かない。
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

// mods.toml の loaderVersion / forge の versionRange に差し込むメジャー版（1.20.1-47.4.28 → 47）
val fmlMajor: String = project.property("forge_version").toString().substringAfterLast('-').substringBefore('.')

base.archivesName.set("mapscribble")
version = "${rootProject.version}+$minecraftVersion-forge"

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

legacyForge {
    version = project.property("forge_version").toString()
    // hashed seed（BiomeManager.biomeZoomSeed）を読むための Access Transformer（compat/WorldIdentityCompat）。開発時の指定
    accessTransformers.from(rootProject.file("src/main/accesstransformer/srg.cfg"))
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
    // API 2.0 系の配布が無い構成は置かず、この行を飛ばす
    project.findProperty("jm_api_version")?.let {
        compileOnly("info.journeymap:journeymap-api-forge:$it") { isTransitive = false }
    }
    // JourneyMap 本体: 開発用クライアントでだけ読み込む（MOD の jar には入らない）。
    // 旧 Forge の mod の jar は難読化名なので、開発名へ自動で変換される mod 系の configuration に入れる。
    // jm_version は versions/<構成>/gradle.properties に置く。JourneyMap の配布が無い構成は置かず、この行を飛ばす
    project.findProperty("jm_version")?.let { "modRuntimeOnly"("maven.modrinth:journeymap:$it") }

    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.google.code.gson:gson:2.10.1")
    testImplementation("org.slf4j:slf4j-api:2.0.12")
    testRuntimeOnly("org.slf4j:slf4j-simple:2.0.12")
}

java {
    withSourcesJar()
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

// 地図 MOD の形ごとのソースセットと MapModRanges（gradle/map-shapes.gradle.kts）。
// 旧 Forge の地図 MOD の jar は SRG 名なので、obfuscation の remapping configuration（開発名へ変換して compileOnly に載せる）に入れる
val remappedCompileOnly = mutableMapOf<String, Configuration>()
fun remapConfigFor(ss: SourceSet): Configuration = remappedCompileOnly.getOrPut(ss.name) {
    // main の "modCompileOnly" は既に作られている。同じ名前（"mod" + 大文字始まりの compileOnly 構成名）があればそれを使う
    configurations.findByName("mod" + ss.compileOnlyConfigurationName.replaceFirstChar { it.uppercase() })
        ?: obfuscation.createRemappingConfiguration(configurations.getByName(ss.compileOnlyConfigurationName))
}
extra["mapShapeLoader"] = "forge"
extra["mapShapeSetup"] = { ss: SourceSet ->
    legacyForge.addModdingDependenciesTo(ss)
    legacyForge.mods.getByName("mapscribble").sourceSet(ss)
}
extra["mapShapeAddMod"] = { ss: SourceSet, dep: Dependency ->
    dependencies.add(remapConfigFor(ss).name, dep)
    Unit
}
// 取り出した jar（ファイル依存）は remapping configuration へ入れられないので、変換せずそのまま compileOnly に載せる
extra["mapShapeAddJar"] = { ss: SourceSet, dep: Dependency ->
    dependencies.add(ss.compileOnlyConfigurationName, dep)
    Unit
}
apply(from = rootProject.file("gradle/map-shapes.gradle.kts"))

// 形ごとの Mixin（src/<形>/resources/mapscribble.<形>.mixins.json が実在する形だけ。無ければ何もしない）。
// 旧 Forge は、注釈処理器で refmap を作り、jar の manifest の MixinConfigs で設定を読ませ、開発の実行には mixin { config } で登録する
// （ModDevGradle の LEGACY.md）。Mixin の注釈・IMixinConfigPlugin は Forge の依存からコンパイルのクラスパスに入る（追加の依存は要らない）
@Suppress("UNCHECKED_CAST")
val mixinConfigs = project.extra["mapMixinConfigs"] as List<String>
if (mixinConfigs.isNotEmpty()) {
    repositories {
        maven("https://repo.spongepowered.org/repository/maven-public/") {
            name = "Sponge"
            content { includeGroup("org.spongepowered") }
        }
    }
    val mixinSets = mixinConfigs.map { sourceSets.getByName(it.removePrefix("mapscribble.").removeSuffix(".mixins.json")) }
    for (ss in mixinSets) {
        dependencies.add(ss.annotationProcessorConfigurationName, "org.spongepowered:mixin:0.8.5:processor")
    }
    mixin {
        for ((ss, config) in mixinSets.zip(mixinConfigs)) {
            add(ss, "mapscribble.${ss.name}.refmap.json")
            config(config)
        }
    }
    tasks.jar {
        manifest.attributes(mapOf("MixinConfigs" to mixinConfigs.joinToString(",")))
        // refmap は注釈処理器が build/mixin に出す。形のソースセットには jar のタスクが無く自動では入らないので、main の jar へ足す
        dependsOn(mixinSets.map { it.compileJavaTaskName })
        from(layout.buildDirectory.dir("mixin")) { include("*.refmap.json") }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

tasks.withType<JavaExec>().matching { it.name == "runClient" }.configureEach {
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(17))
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
    exclude("META-INF/neoforge.mods.toml", "fabric.mod.json")
    from(rootProject.file("src/main/accesstransformer/srg.cfg")) {
        into("META-INF"); rename { "accesstransformer.cfg" }
    }
    val props = mapOf(
        "version" to rootProject.version.toString(),
        "minecraft" to minecraftVersion,
        // Minecraft の対応範囲（Maven 形式。versions/<構成>/gradle.properties に置く）。
        // この構成向けの jar が別のマイナー版で読み込まれないよう、上限を持つ範囲を入れる。
        // mods.toml の minecraft の versionRange に差し込む（build.forge-fg7.gradle.kts と同じ名前）
        "mc_range" to project.property("mc_version_range").toString(),
        // mods.toml の loaderVersion と forge の versionRange に差し込む FML のメジャー版。
        // 下限だけにして、将来のローダー更新で読み込めなくならないようにする
        "fml" to fmlMajor,
        // Forge 自体の範囲は下限だけにする。上限を入れると、将来のローダー更新で読み込めなくなる
        "loader" to project.property("forge_version").toString()
    )
    props.forEach { (key, value) -> inputs.property(key, value) }
    filesMatching("META-INF/*.toml") {
        expand(props)
    }
}
