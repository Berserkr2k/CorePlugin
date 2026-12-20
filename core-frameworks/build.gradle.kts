plugins {
    alias(libs.plugins.paperweight)
}

configurations.configureEach {
    resolutionStrategy.capabilitiesResolution.withCapability("org.spongepowered:configurate-core") {
        select("org.spongepowered:configurate-core:${libs.versions.configurate.get()}")
    }
}

dependencies {
    implementation(project(":core-api"))
    paperweight.paperDevBundle(libs.versions.paper.get())
    compileOnly(libs.cloud.paper)
    compileOnly(libs.vault.unlocked)
    compileOnly(libs.placeholderapi)
}
