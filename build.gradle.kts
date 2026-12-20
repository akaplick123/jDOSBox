plugins {
    id("java")
}

// Apply a toolchain to allow any JDK version 25 or newer
java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25)) // Default to Java 25
    }
}

tasks.withType<JavaCompile>().configureEach {
    // Allow any JDK version 25 or newer by specifying compatibility
    options.release.set(25) // Set the minimum compatibility level
}

allprojects {
    group = "com.acclash.jdosbox"
    version = "0.74.31"

    repositories {
        mavenCentral()
        maven {
            url = uri("https://clojars.org/repo/")
        }
    }
}

subprojects {
    apply(plugin = "java")

    dependencies {
        implementation("org.javassist:javassist:3.33.0-GA")
        testImplementation(platform("org.junit:junit-bom:6.1.3"))
        testImplementation("org.junit.jupiter:junit-jupiter")
        testImplementation("org.assertj:assertj-core:3.27.6")
        testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    }

    tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
        useJUnitPlatform()
        maxParallelForks = 1
        systemProperty("junit.jupiter.execution.parallel.enabled", "false")
    }
}
