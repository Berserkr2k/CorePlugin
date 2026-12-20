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
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("org.mockito:mockito-core:5.11.0")
    testImplementation("org.mockito:mockito-subclass:5.11.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
