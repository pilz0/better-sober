pluginManagement {
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

buildscript {
  configurations.configureEach {
    resolutionStrategy.eachDependency {
      when ("${requested.group}:${requested.name}") {
        "com.google.guava:guava" -> {
          val target =
              if (requested.version?.endsWith("-android") == true) "33.8.0-android"
              else "33.8.0-jre"
          useVersion(target)
          because("Patch CVE-2026-102554")
        }
        "org.bouncycastle:bcprov-jdk18on",
        "org.bouncycastle:bcpkix-jdk18on",
        "org.bouncycastle:bcutil-jdk18on",
        "org.bouncycastle:bc-jdk18on-bom" -> {
          useVersion("1.87")
          because("Patch CVE-2026-8763, CVE-2026-13506, and CVE-2026-5588")
        }
        "org.freemarker:freemarker" -> {
          useVersion("2.3.35")
          because("Patch CVE-2026-84939")
        }
        "org.bitbucket.b_c:jose4j" -> {
          useVersion("0.9.7")
          because("Patch CVE-2024-29371")
        }
        "org.jdom:jdom2" -> {
          useVersion("2.0.6.1")
          because("Patch CVE-2021-33813")
        }
        "org.apache.commons:commons-lang3" -> {
          useVersion("3.22.0")
          because("Patch CVE-2025-48924")
        }
        "org.apache.httpcomponents:httpclient",
        "org.apache.httpcomponents:httpmime" -> {
          useVersion("4.5.14")
          because("Patch CVE-2020-13956")
        }
        "org.jetbrains.kotlin:kotlin-gradle-plugin",
        "org.jetbrains.kotlin:kotlin-gradle-plugins-bom" -> {
          useVersion("2.4.21")
          because("Patch CVE-2026-53914")
        }
      }
    }
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "BetterSober"

include(":app")
