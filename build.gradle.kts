plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

group = "io.github.manhunt"
version = "1.0.0"

repositories {
    maven("https://repo.papermc.io/repository/maven-public/") { name = "papermc" }
    maven("https://repo.extendedclip.com/releases/") { name = "placeholderapi" }
    mavenCentral()
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.74-stable")
    compileOnly("net.luckperms:api:5.4")
    compileOnly("me.clip:placeholderapi:2.12.3")
    // Optional SpinToWin integration (soft dependency at runtime).
    compileOnly(files("libs/SpinToWin.jar"))
    implementation("org.bstats:bstats-bukkit:3.2.1")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

// The test suite lives in src/dev and is only packaged with -Pdev.
val devBuild = providers.gradleProperty("dev").isPresent
val mainSourceSet = sourceSets.main.get()
val pluginVersion = version.toString()

sourceSets {
    create("dev") {
        compileClasspath += mainSourceSet.output
        runtimeClasspath += mainSourceSet.output
    }
}

configurations {
    named("devImplementation") { extendsFrom(configurations["implementation"]) }
    named("devCompileOnly") { extendsFrom(configurations["compileOnly"]) }
    named("devRuntimeOnly") { extendsFrom(configurations["runtimeOnly"]) }
}

tasks {
    processResources {
        filesMatching("plugin.yml") { expand("version" to pluginVersion) }
    }
    runServer {
        minecraftVersion("26.3")
    }
    withType<JavaCompile> {
        options.encoding = "UTF-8"
    }
    jar {
        archiveClassifier.set("plain")
    }
    shadowJar {
        archiveFileName.set("manhunt-v1.jar")
        archiveClassifier.set("")
        relocate("org.bstats", "io.github.manhunt.libs.bstats")
        if (devBuild) {
            dependsOn("devClasses")
            from(sourceSets["dev"].output)
        }
    }
    build {
        dependsOn(shadowJar)
    }
}
