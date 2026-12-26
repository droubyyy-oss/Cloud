// Increase this number with every change, otherwise the app will not offer the update.
version = 1

cloudstream {
    description = "Public domain and Creative Commons films from archive.org"
    authors = listOf("droubyyy-oss")

    // 0: Down, 1: Ok, 2: Slow, 3: Beta-only
    status = 1

    tvTypes = listOf("Movie", "TvSeries")
    language = "en"

    // Also builds a .jar, which the catalog exporter runs outside of Android.
    isCrossPlatform = true
    iconUrl = "https://www.google.com/s2/favicons?domain=archive.org&sz=%size%"
}
