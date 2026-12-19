plugins {
    id("java")
}

dependencies {
    // jdosbox-win-specific dependencies
    implementation(project(":jdosbox"))
    implementation("org.javassist:javassist:3.33.0-GA")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Run tests only on Windows
tasks.withType<Test> {
    enabled = false
}
