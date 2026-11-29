plugins {
    id("com.gradleup.shadow") version "9.0.0-beta12"
    id("xyz.jpenilla.run-paper") version "2.3.1"
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:1.12.2-R0.1-SNAPSHOT")

    implementation("de.tr7zw:item-nbt-api:2.13.2")
    implementation("org.xerial.snappy:snappy-java:1.1.10.5")

    implementation(project(":core-interface"))
    implementation(project(":bukkit_1_12_R1"))
    implementation(project(":bukkit_1_13_R1"))
    implementation(project(":bukkit_1_13_R2"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("org.spigotmc:spigot-api:1.12.2-R0.1-SNAPSHOT")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks {
    processResources {
        val props = mapOf("version" to project.version.toString())
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    test {
        useJUnitPlatform()
    }

    shadowJar {
        archiveFileName.set("VividMotion.jar")
        destinationDirectory.set(rootProject.layout.projectDirectory.dir("target"))
        relocate("de.tr7zw.changeme.nbtapi", "fox.ryukkun_.vividmotion.nbtapi")
        dependencies {
            include(dependency("de.tr7zw:item-nbt-api"))
            include(dependency("org.xerial.snappy:snappy-java"))
            include(project(":core-interface"))
            include(project(":bukkit_1_12_R1"))
            include(project(":bukkit_1_13_R1"))
            include(project(":bukkit_1_13_R2"))
        }
    }

    build {
        dependsOn(shadowJar)
    }

    runServer {
        minecraftVersion("1.21.4")
        javaLauncher.set(project.javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(21))
        })
    }
}
