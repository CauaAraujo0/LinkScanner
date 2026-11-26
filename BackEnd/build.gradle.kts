plugins {
    kotlin("jvm") version "2.1.20"
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
}

application {
    mainClass.set("com.linkscanner.CliKt")
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}


tasks.register<JavaExec>("runWeb") {
    group = "application"
    description = "Executa a demonstração web local do LinkScanner."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.linkscanner.web.WebDemoKt")
}
