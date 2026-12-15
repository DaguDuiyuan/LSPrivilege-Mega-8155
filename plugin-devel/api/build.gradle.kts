import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository

plugins {
    `java-library`
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    `maven-publish`
}

abstract class VerifyApiDumpTask : DefaultTask() {
    @get:InputFile
    abstract val expected: RegularFileProperty

    @get:InputFile
    abstract val actual: RegularFileProperty

    @TaskAction
    fun verify() {
        val expectedBytes = expected.get().asFile.readBytes()
        val actualBytes = actual.get().asFile.readBytes()
        check(expectedBytes.contentEquals(actualBytes)) {
            "plugin API v2 ABI dump changed; inspect the public surface and run updatePluginApiV2Dump only for an approved ABI change"
        }
    }
}

abstract class VerifyPluginSdkPublicationCoordinatesTask : DefaultTask() {
    @get:Input
    abstract val coordinateGroup: Property<String>

    @get:Input
    abstract val coordinateVersion: Property<String>

    @TaskAction
    fun verifyCoordinates() {
        check(coordinateGroup.get() != "unspecified" && coordinateVersion.get() != "unspecified") {
            "publishing plugin API requires pluginSdkGroup and pluginSdkVersion Gradle properties or configured project group/version"
        }
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
        javaParameters = true
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
}

dependencies {
    api("org.apache.logging.log4j:log4j-api:2.26.1")
    api(kotlin("stdlib"))
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    api("org.jetbrains.kotlinx:kotlinx-serialization-core:1.12.0")
    api("net.java.dev.jna:jna:5.19.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.apache.logging.log4j:log4j-core:2.26.1")
    testImplementation(kotlin("reflect"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
}

val generatedV2ApiDump = layout.buildDirectory.file("reports/api/plugin-api-v2.txt")
val committedV2ApiDump = layout.projectDirectory.file("api/plugin-api-v2.txt")

val generatePluginApiV2Dump = tasks.register<JavaExec>("generatePluginApiV2Dump") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "org.lsposed.lsprivilege.plugin.api.v2.ApiDumpGenerator"
    args(
        sourceSets.main.get().output.classesDirs.files.joinToString(File.pathSeparator) { it.absolutePath },
        generatedV2ApiDump.get().asFile.absolutePath,
    )
    inputs.files(sourceSets.main.get().output.classesDirs)
    outputs.file(generatedV2ApiDump)
}

val updatePluginApiV2Dump = tasks.register<JavaExec>("updatePluginApiV2Dump") {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "org.lsposed.lsprivilege.plugin.api.v2.ApiDumpGenerator"
    args(
        sourceSets.main.get().output.classesDirs.files.joinToString(File.pathSeparator) { it.absolutePath },
        committedV2ApiDump.asFile.absolutePath,
    )
    inputs.files(sourceSets.main.get().output.classesDirs)
    outputs.upToDateWhen { false }
}

val checkPluginApiV2Dump = tasks.register<VerifyApiDumpTask>("checkPluginApiV2Dump") {
    dependsOn(generatePluginApiV2Dump)
    expected.set(committedV2ApiDump)
    actual.set(generatedV2ApiDump)
}

tasks.check {
    dependsOn(checkPluginApiV2Dump)
}

val pluginSdkGroupId = providers.gradleProperty("pluginSdkGroup")
    .orElse(project.group.toString()).get()
val pluginSdkVersion = providers.gradleProperty("pluginSdkVersion")
    .orElse(project.version.toString()).get()
val verifyPluginSdkPublicationCoordinates = tasks.register<VerifyPluginSdkPublicationCoordinatesTask>(
    "verifyPluginSdkPublicationCoordinates",
) {
    coordinateGroup.set(pluginSdkGroupId)
    coordinateVersion.set(pluginSdkVersion)
}

publishing {
    publications {
        create<MavenPublication>("pluginApi") {
            from(components["java"])
            groupId = pluginSdkGroupId
            artifactId = "lsprivilege-plugin-api"
            version = pluginSdkVersion
            pom { name.set("LSPrivilege Plugin API") }
        }
    }
    providers.gradleProperty("pluginSdkPublishRepository").orNull?.let { repositoryPath ->
        repositories {
            maven {
                name = "pluginSdkRepository"
                url = uri(repositoryPath)
            }
        }
    }
}

tasks.withType<PublishToMavenRepository>().configureEach {
    dependsOn(verifyPluginSdkPublicationCoordinates)
}

tasks.named("publishToMavenLocal").configure {
    dependsOn(verifyPluginSdkPublicationCoordinates)
}
