import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.paperweight) apply false
}

val rootLibs = libs

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "maven-publish")

    group = "com.github.berserkr2k.coreplugin" // Usando tu alias de Github
    version = "2.0"

    afterEvaluate {
        configure<PublishingExtension> {
            publications {
                create<MavenPublication>("maven") {
                    from(components["java"])
                }
            }
        }
    }

    repositories {
        mavenLocal()
        mavenCentral()
        maven("https://oss.sonatype.org/content/repositories/snapshots")
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
        maven("https://jitpack.io")
        maven("https://repo.codemc.io/repository/creatorfromhell/")
    }

    val kotlinTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
    val javaTarget = "21"

    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
        compilerOptions {
            jvmTarget.set(kotlinTarget)
        }
    }

    tasks.withType<JavaCompile> {
        sourceCompatibility = javaTarget
        targetCompatibility = javaTarget
    }

    configurations.matching { it.isCanBeResolved }.configureEach {
        attributes {
            attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
        }
    }

    dependencies {
        add("compileOnly", rootLibs.paper)
        add("compileOnly", rootLibs.configurate.hocon)
        add("implementation", rootLibs.kotlin.stdlib)
        add("implementation", rootLibs.coroutines.core)
    }
}