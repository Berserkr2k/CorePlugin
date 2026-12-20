dependencies {
    implementation(project(":core-api"))
    implementation(project(":core-platform-api"))
    implementation(project(":core-infra"))
    compileOnly(libs.paper)
    compileOnly(libs.configurate.hocon)
    compileOnly(libs.placeholderapi)
    compileOnly(libs.vault.unlocked)
}
