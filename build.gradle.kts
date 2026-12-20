import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.paperweight) apply false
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
