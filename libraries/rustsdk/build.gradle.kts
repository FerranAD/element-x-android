plugins {
    id("io.element.android-common")
}

configurations.maybeCreate("default")
val localRustSdk = rootDir.resolve(
    providers.gradleProperty("localMatrixSdkAar").getOrElse("libraries/rustsdk/matrix-rust-sdk.aar")
)
artifacts.add("default", localRustSdk)
