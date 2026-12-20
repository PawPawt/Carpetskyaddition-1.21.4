
class Versions(properties: ExtraPropertiesExtension) {
  val mod = properties["mod_version"] as String
  val java = JavaVersion.toVersion(properties["java_version"] as String)
  val minecraft = properties["minecraft_version"] as String
  val minecraftCompatibility = properties["compatible_minecraft_versions"] as String
  val project = "$minecraft-$mod"
  val fabricLoader = properties["loader_version"] as String
  val fabricApi = properties["fabric_version"] as String
  val carpet = properties["carpet_core_version"] as String
  val clothConfig = properties["cloth_config_version"] as String
  val modmenu = properties["modmenu_version"] as String
}

plugins {
  id("fabric-loom") version "1.9.2"

}

val versions = Versions(project.extra)
val modId = project.extra["mod_id"] as String
version = versions.project

repositories {
  mavenCentral()
}
dependencies {
  minecraft("com.mojang", "minecraft", versions.minecraft)
  mappings(loom.officialMojangMappings())
  modImplementation("net.fabricmc", "fabric-loader", versions.fabricLoader)
  modImplementation(files("libs/fabric-carpet-${versions.carpet}.jar"))

  // Add fabric-api
  modImplementation("net.fabricmc.fabric-api", "fabric-api", versions.fabricApi)

  modImplementation(files("libs/cloth-config-${versions.clothConfig}-fabric.jar"))
  modImplementation(files("libs/modmenu-${versions.modmenu}.jar"))
}
base {
  archivesName.set(modId)
}

tasks {
  processResources {
    val templateContext = mapOf(
      "name" to project.extra["mod_name"],
      "version" to version,
      "mc_compatibility" to versions.minecraftCompatibility,
    )

    inputs.properties(templateContext)
    filesMatching("fabric.mod.json") {
      expand(templateContext)
    }
  }

  withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(versions.java.ordinal + 1)
  }

  java {
    withSourcesJar()
    sourceCompatibility = versions.java
    targetCompatibility = versions.java
  }

  jar {
    // Embed license in output jar
    from("LICENSE") {
      rename { "${it}_${base.archivesName.get()}" }
    }
  }

  withType<AbstractArchiveTask> {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
  }
}

loom {
  accessWidenerPath.set(file("src/main/resources/$modId.accesswidener"))
}

