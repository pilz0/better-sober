package foo.pilz.bettersober.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import foo.pilz.bettersober.data.room.Photo
import java.io.ByteArrayOutputStream

object LocalPhotoStore {
  fun import(context: Context, uri: Uri): Photo {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT) {
      "Photo must come from a content provider."
    }
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bitmap =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          val ratio = maxOf(info.size.width, info.size.height) / 1024.0
          if (ratio > 1)
              decoder.setTargetSize(
                  (info.size.width / ratio).toInt().coerceAtLeast(1),
                  (info.size.height / ratio).toInt().coerceAtLeast(1),
              )
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
        }
    return try {
      var encoded = ""
      for (quality in listOf(82, 65, 50)) {
        val out = ByteArrayOutputStream(64 * 1024)
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out))
        encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        if (encoded.length <= 1_800_000) break
      }
      check(encoded.length <= 1_800_000) { "Photo exceeds maximum encoded size." }
      Photo(jpeg = encoded).also { PhotoBitmapCache.decode(it) }
    } finally {
      bitmap.recycle()
    }
  }
}
