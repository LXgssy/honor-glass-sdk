buildscript {
    repositories { google(); mavenCentral() }
    dependencies {
        classpath("com.android.tools.build:gradle:9.5.3")
    }
}

plugins {
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
