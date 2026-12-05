plugins {
    java
}

group = "com.pycraft"
version = "0.1.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(21)
}

val rpSourceDir = layout.projectDirectory.dir("resourcepack")
val rpBuildZip = layout.buildDirectory.file("resourcepack/PyCraft-RP-${version}.zip")
val modrinthRpDir = file("C:/Users/lando/AppData/Roaming/ModrinthApp/profiles/real-mcDEV 1.0.0/resourcepacks")

val buildResourcePack by tasks.registering(Zip::class) {
    group = "pycraft"
    description = "Packages the 1.21.11 vanilla resourcepack (pack_format 75) into a ZIP."
    from(rpSourceDir)
    archiveFileName.set("PyCraft-RP-${version}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("resourcepack"))
}

val deployResourcePack by tasks.registering(Copy::class) {
    group = "pycraft"
    description = "Copies the built resourcepack ZIP into the local Modrinth test profile."
    dependsOn(buildResourcePack)
    from(rpBuildZip)
    into(modrinthRpDir)
    onlyIf { modrinthRpDir.exists() }
}

tasks.named("build") {
    dependsOn(buildResourcePack)
}
