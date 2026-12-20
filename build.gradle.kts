import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.paperweight) apply false
    alias(libs.plugins.detekt)
}

repositories {
    mavenCentral()
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    source.setFrom(
        files(
            "core-api/src/main/kotlin",
            "core-platform/src/main/kotlin",
            "core-infra/src/main/kotlin",
            "core-frameworks/src/main/kotlin",
            "core-features/src/main/kotlin",
            "plugin/src/main/kotlin"
        )
    )
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    baseline.set(file("$rootDir/config/detekt/baseline.xml"))
}

val rootLibs = libs

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")

    group = "com.github.berserkr2k.coreplugin"
    version = "2.0"

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
        maven("https://jitpack.io")
        maven("https://repo.codemc.io/repository/creatorfromhell/")
    }

    extensions.configure<KotlinJvmProjectExtension> {
        jvmToolchain(25)
    }

    dependencies {
        add("compileOnly", rootLibs.paper)
        add("compileOnly", rootLibs.configurate.hocon)
        add("implementation", rootLibs.kotlin.stdlib)
        add("implementation", rootLibs.coroutines.core)
    }
}
