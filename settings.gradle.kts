rootProject.name = "Cloud"

// Every folder that contains a build.gradle.kts is included as an extension.
rootDir.listFiles()
    ?.filter { it.isDirectory && File(it, "build.gradle.kts").exists() }
    ?.forEach { include(it.name) }
