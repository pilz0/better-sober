package foo.pilz.bettersober.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import foo.pilz.bettersober.data.room.Photo
import java.io.ByteArrayOutputStream

object LocalPhotoStore {
  fun import(context: Context, uri: Uri): Photo {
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
        }
    return try {
      val out = ByteArrayOutputStream()
      check(bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out))
      Photo(jpeg = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
    } finally {
      bitmap.recycle()
    }
  }
}
