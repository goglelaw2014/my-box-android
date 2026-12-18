plugins {
    id("com.android.application") version "8.9.1" apply false
    id("org.jetbrains.kotlin.android") version "2.1.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.20" apply false
    id("org.jetbrains.kotlin.jvm") version "2.1.20" apply false
    id("org.jetbrains.compose") version "1.7.3" apply false
}

// The Compose plugin downloads the WiX installer toolkit even when only the portable app folder is built
// (createDistributable). It is not needed for that, so the two tasks are switched off.
allprojects {
    tasks.matching { it.name == "downloadWix" || it.name == "unzipWix" }.configureEach { enabled = false }
}

// Optional: ./gradlew assembleRelease -PbuildRoot=D:/MyV2Box-build keeps build output on another drive.
(findProperty("buildRoot") as String?)?.let { root ->
    allprojects { layout.buildDirectory.set(file("$root/${project.name}")) }
}

// createDistributable still insists that this folder exists, although only installers use it.
layout.buildDirectory.dir("wix311").get().asFile.mkdirs()
