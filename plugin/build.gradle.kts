plugins {
    alias(libs.plugins.shadow)
}

base {
    archivesName.set("CorePlugin")
}

dependencies {
    implementation(project(":core-api"))
    implementation(project(":core-platform"))
    implementation(project(":core-infra"))
    implementation(project(":core-frameworks"))
    implementation(project(":core-features"))

    implementation(libs.cloud.paper)
    compileOnly(libs.placeholderapi)
    compileOnly(libs.vault.unlocked)

    testImplementation(libs.paper)
    testImplementation(libs.configurate.hocon)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.archunit.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.log4j.core)
}

tasks {
    jar {
        enabled = false
    }

    shadowJar {
        archiveClassifier.set("")

        val prefix = "com.github.berserkr2k.coreplugin.libs"
        relocate("com.zaxxer.hikari", "$prefix.hikari")
        relocate("org.postgresql", "$prefix.postgresql")
        relocate("org.spongepowered.configurate", "$prefix.configurate")
        relocate("com.typesafe.config", "$prefix.typesafe")
    }

    test {
        useJUnitPlatform()
    }

    build {
        dependsOn(shadowJar)
    }
}
