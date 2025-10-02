plugins {
    kotlin("jvm") version "2.2.0"
    `kotlin-dsl`
    `maven-publish`
    signing
    id("com.gradle.plugin-publish") version "2.0.0"
}

group = "com.system32dev"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.20.0")
}

kotlin {
    jvmToolchain(21)
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            groupId = "com.system32dev"
            artifactId = "auto-version-plugin"
            version = "1.0.0"
        }
    }
    repositories {
        mavenLocal()
    }
}

gradlePlugin {
    website = "https://github.com/system32developer/AutoVersionPlugin"
    vcsUrl = "https://github.com/system32developer/AutoVersionPlugin.git"
    plugins {
        create("AutoVersionPlugin") {
            id = "com.system32dev.autoversion"
            displayName = "Plugin to set your project version from GitHub release"
            description = "Gradle plugin that automatically sets your project version based on the latest GitHub release of your repository."
            tags = listOf("version", "github", "release", "automation")
            implementationClass = "com.system32dev.autoversion.AutoVersionPlugin"
        }
    }
}

