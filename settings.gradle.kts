pluginManagement {
    buildscript {
        repositories { google() }
        dependencies {
            // AGP 8.13.0 bundles R8 8.13.6, which cannot read Kotlin 2.4 metadata.
            classpath("com.android.tools:r8:9.1.31")
        }
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Quriva"
include(":app")
