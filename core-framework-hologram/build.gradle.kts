plugins {
    alias(libs.plugins.paperweight)
}

dependencies {
    implementation(project(":core-api"))
    paperweight.paperDevBundle("26.2.build.+")
}
