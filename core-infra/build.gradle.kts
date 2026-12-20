dependencies {
    implementation(project(":core-api"))
    compileOnly(libs.paper)
    compileOnly(libs.placeholderapi)
    compileOnly(libs.cloud.paper)
    implementation(libs.configurate.hocon)
    implementation(libs.hikaricp)
    implementation(libs.postgresql.jdbc)
    compileOnly(libs.sqlite.jdbc)

    testImplementation(libs.paper)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.subclass)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
