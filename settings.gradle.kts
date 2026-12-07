pluginManagement {
  repositories {
    // google()
    // mavenCentral()
    // gradlePluginPortal()
    maven { url = uri("https://maven.aliyun.com/repository/google") } // Aliyun Google mirror
    maven { url = uri("https://maven.aliyun.com/repository/public") } // Aliyun Maven Central mirror
    maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
  }
}

dependencyResolutionManagement {
  // repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  // repositories {
  //     google()
  //     mavenCentral()
  // }

  repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
  repositories {
    maven { url = uri("https://maven.aliyun.com/repository/google") } // Aliyun Google mirror
    maven { url = uri("https://maven.aliyun.com/repository/public") } // Aliyun Maven Central mirror
  }
}

rootProject.name = "EDITtxtplus"

include(":app")

//include(
//  ":core:app",
  // ":editor:api",
  // ":editor:impl",
  // ":editor:lexers",
  // ":editor:treesitter",
//)

