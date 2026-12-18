import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

keiyoushi {
    name = "MangaUpdates"
    pkgName = "all.mangaupdatesbrowse"
    versionCode = 0
    contentWarning = ContentWarning.MIXED

    source {
        lang = "en"
        baseUrl = "https://www.mangaupdates.com"
    }
}
