plugins {
    kotlin("jvm")
}

dependencies {
    implementation(project(":core-api"))
    compileOnly(libs.paper)
}
