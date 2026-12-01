package foo.pilz.bettersober.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import foo.pilz.bettersober.data.room.Photo

object PhotoBitmapCache {
  private val maxBytes =
      (Runtime.getRuntime().maxMemory() / 8L).coerceIn(4L * 1024 * 1024, 32L * 1024 * 1024).toInt()

  private val cache =
      object : LruCache<String, ImageBitmap>(maxBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 2).coerceAtLeast(1)
      }

  fun get(id: String): ImageBitmap? = if (id.isEmpty()) null else cache.get(id)

  fun decode(photo: Photo): ImageBitmap? {
    if (photo.jpeg.isEmpty()) return null
    if (photo.id.isNotEmpty())
        cache.get(photo.id)?.let {
          return it
        }
    return runCatching {
          val bytes = Base64.decode(photo.jpeg, Base64.DEFAULT)
          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
          if (bounds.outWidth in 1..1024 && bounds.outHeight in 1..1024) {
            val options =
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()?.also {
              if (photo.id.isNotEmpty()) cache.put(photo.id, it)
            }
          } else null
        }
        .getOrNull()
  }

  fun clear() {
    cache.evictAll()
  }
}
