plugins {
    id(ThunderbirdPlugins.App.androidCompose)
}

android {
    namespace = "io.mavis.mail.preview"

    defaultConfig {
        applicationId = "io.mavis.mail.preview"
        testApplicationId = "io.mavis.mail.preview.test"
        versionCode = 1
        versionName = "0.1.0"
    }
}

androidComponents {
    // The sample data/UI only exists in app-common's debug source set.
    beforeVariants(selector().withBuildType("release")) { it.enable = false }
}

dependencies {
    debugImplementation(projects.appCommon)
}
