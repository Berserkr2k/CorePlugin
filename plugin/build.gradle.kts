plugins {
    alias(libs.plugins.shadow)
}

base {
    archivesName.set("CorePlugin")
}

dependencies {
    implementation(project(":core-api"))
    implementation(project(":core-platform-api"))
    implementation(project(":core-platform-paper"))
    implementation(project(":core-infra"))
    implementation(project(":core-framework-economy"))
    implementation(project(":core-feature-warps"))
    implementation(project(":core-framework-hologram"))
    implementation(project(":core-feature-leaderboard"))
    implementation(project(":core-feature-kits"))
    implementation(project(":core-feature-trails"))
    implementation(project(":core-feature-shop"))
    implementation(project(":core-feature-utility"))
    implementation(project(":core-feature-chat"))
    implementation(project(":core-feature-scoreboard"))
    implementation(project(":core-framework-regions"))
    implementation(project(":core-feature-spawn"))
    implementation(project(":core-feature-combat"))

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
