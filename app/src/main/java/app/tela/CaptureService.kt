package app.tela
import android.app.*
import android.content.Intent
import android.graphics.*
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.*
import android.os.*
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream

class CaptureService : Service() {
  private var projection: MediaProjection? = null
  private var last = 0L
  override fun onBind(i: Intent?) = null
  override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
    if (i == null || i.action == "STOP") { stopSelf(); return START_NOT_STICKY }
    getSystemService(NotificationManager::class.java)
      .createNotificationChannel(NotificationChannel("tela", "Tela", NotificationManager.IMPORTANCE_DEFAULT))
    val stop = PendingIntent.getService(this, 0, Intent(this, javaClass).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
    startForeground(1, Notification.Builder(this, "tela").setSmallIcon(android.R.drawable.ic_menu_view)
      .setContentTitle("Sua tela está sendo compartilhada").setOngoing(true)
      .addAction(Notification.Action.Builder(null, "PARAR", stop).build()).build())
    @Suppress("DEPRECATION") val data = i.getParcelableExtra<Intent>("data")!!
    val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(i.getIntExtra("code", 0), data)!!
    projection = p
    p.registerCallback(object : MediaProjection.Callback() { override fun onStop() = stopSelf() }, Handler(Looper.getMainLooper()))
    val m = resources.displayMetrics
    val w = m.widthPixels / 2; val h = m.heightPixels / 2
    val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
    reader.setOnImageAvailableListener({ r ->
      val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
      img.use {
        val now = SystemClock.elapsedRealtime()
        val ws = Link.socket
        if (now - last >= 250 && ws != null && ws.queueSize() < 1_000_000) {
          last = now
          val pl = it.planes[0]
          val full = Bitmap.createBitmap(pl.rowStride / pl.pixelStride, h, Bitmap.Config.ARGB_8888)
          full.copyPixelsFromBuffer(pl.buffer)
          val out = ByteArrayOutputStream()
          Bitmap.createBitmap(full, 0, 0, w, h).compress(Bitmap.CompressFormat.JPEG, 55, out)
          ws.send(out.toByteArray().toByteString())
        }
      }
    }, Handler(Looper.getMainLooper()))
    p.createVirtualDisplay("tela", w, h, m.densityDpi / 2, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, null)
    return START_NOT_STICKY
  }
  override fun onDestroy() {
    Link.socket?.close(1000, null); Link.socket = null
    projection?.stop()
  }
}
