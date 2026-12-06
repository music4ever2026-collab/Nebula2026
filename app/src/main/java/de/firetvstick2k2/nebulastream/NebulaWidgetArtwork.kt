package de.firetvstick2k2.nebulastream

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Loads widget artwork off the main thread and caches decoded bitmaps.
 * Supports both MediaStore/content URIs and remote station-logo URLs.
 */
internal object NebulaWidgetArtwork {
    private val executor = Executors.newSingleThreadExecutor()
    private val cache = LruCache<String, Bitmap>(8 * 1024) // approx. 8 MiB
    private val pending = ConcurrentHashMap<String, MutableList<(Bitmap?) -> Unit>>()

    fun cached(rawUri: String?): Bitmap? {
        val key = rawUri?.takeIf { it.isNotBlank() } ?: return null
        return synchronized(cache) { cache.get(key) }
    }

    fun load(context: Context, rawUri: String?, callback: (Bitmap?) -> Unit) {
        val key = rawUri?.takeIf { it.isNotBlank() } ?: run {
            callback(null)
            return
        }
        synchronized(cache) {
            cache.get(key)?.let {
                callback(it)
                return
            }
        }
        val callbacks = synchronized(pending) {
            val existing = pending[key]
            if (existing != null) {
                existing.add(callback)
                return
            }
            mutableListOf(callback).also { pending[key] = it }
        }
        executor.execute {
            val bitmap = runCatching { decode(context.applicationContext, key) }.getOrNull()
            if (bitmap != null) synchronized(cache) {
                cache.put(key, bitmap)
            }
            val waiting = synchronized(pending) { pending.remove(key)?.toList().orEmpty() }
            waiting.forEach { listener -> runCatching { listener(bitmap) } }
        }
    }

    private fun decode(context: Context, rawUri: String): Bitmap? {
        val uri = Uri.parse(rawUri)
        return when (uri.scheme?.lowercase()) {
            "http", "https" -> {
                val connection = (URL(rawUri).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 7000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "NEBULA-Stream/1.0")
                }
                try {
                    connection.connect()
                    if (connection.responseCode !in 200..299) return null
                    connection.inputStream.use { BitmapFactory.decodeStream(it) }
                } finally {
                    connection.disconnect()
                }
            }
            "content", "file", null ->
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            else -> null
        }
    }
}
