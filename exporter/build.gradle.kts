// Runs every extension of this repository on a normal computer and writes what they
// offer as JSON, so that any app can show it. This is not an extension itself.
plugins {
    application
}
apply(plugin = "org.jetbrains.kotlin.jvm")

application {
    mainClass.set("ExporterKt")
}

dependencies {
    "implementation"("com.github.recloudstream.cloudstream:library:-SNAPSHOT")
    "implementation"("com.github.Blatzar:NiceHttp:0.4.11")
    "implementation"("org.jsoup:jsoup:1.18.3")
    "implementation"("com.fasterxml.jackson.module:jackson-module-kotlin:2.13.1")
    "implementation"("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.1")
}
