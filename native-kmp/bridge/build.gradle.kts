plugins { alias(libs.plugins.kmp) }
val products = listOf(":shared", ":feature-account", ":feature-explore", ":feature-market", ":feature-comms")
kotlin {
    listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach { target ->
        target.binaries.framework {
            baseName = "HypouShared"
            isStatic = true
            products.forEach { export(project(it)) }
        }
    }
    sourceSets.commonMain.dependencies { products.forEach { api(project(it)) } }
}
