package app.mnemo.platform

/** Downloads [url] (following redirects); throws on a network error or a non-2xx answer. */
expect suspend fun httpGet(url: String): ByteArray
