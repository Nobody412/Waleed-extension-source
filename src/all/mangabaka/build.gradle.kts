import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

keiyoushi {
    name = "MangaBaka Browse"
    // Own package name so this installs next to the official Keiyoushi extensions
    pkgName = "all.mangabakabrowse"
    versionCode = 2
    contentWarning = ContentWarning.MIXED

    source {
        name = "MangaBaka Browse"
        lang = "en"
        baseUrl = "https://mangabaka.org"
    }
}
