// Append only to the isolated verified feature-account/build.jvm.gradle.kts.
// Copy verified FixtureMain.kt to src/jvmMain/kotlin/app/hypou/fixture/ first.
// Gradle build outside fixture netns; no build in runtime, no new dependency.
tasks.register<Sync>("stageHypouFixtureClasspath") {
    dependsOn("jvmJar")
    from(tasks.named<Jar>("jvmJar").flatMap { it.archiveFile })
    from(configurations.named("jvmRuntimeClasspath"))
    into(layout.buildDirectory.dir("hypou-fixture/lib"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

kotlin { sourceSets { jvmMain.dependencies { implementation(project(":feature-market")); implementation(project(":feature-comms")); implementation(project(":feature-explore")) } } }
