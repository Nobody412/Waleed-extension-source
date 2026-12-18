import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

keiyoushi {
    name = "MangaBaka"
    pkgName = "all.mangabakabrowse"
    versionCode = 8
    contentWarning = ContentWarning.MIXED

    source {
        lang = "en"
        baseUrl = "https://mangabaka.org"
    }
}
