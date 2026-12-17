package app.tela
import android.app.*
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.*
import android.widget.*
import okhttp3.*
import org.json.JSONObject

object Link { var socket: WebSocket? = null }

class MainActivity : Activity() {
  private lateinit var status: TextView
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val url = EditText(this).apply { hint = "wss://seu-servidor.onrender.com" }
    status = TextView(this).apply { textSize = 22f }
    val start = Button(this).apply { text = "Gerar código"; setOnClickListener { connect(url.text.toString().trim()) } }
    val stop = Button(this).apply { text = "Parar compartilhamento"; setOnClickListener { end() } }
    setContentView(LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; setPadding(48, 160, 48, 48)
      listOf(url, start, status, stop).forEach { addView(it) }
    })
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 2)
  }
  private fun end() {
    Link.socket?.close(1000, null); Link.socket = null
    stopService(Intent(this, CaptureService::class.java))
    status.text = "Parado"
  }
  private fun connect(url: String) {
    if (!url.startsWith("wss://")) { status.text = "Use um endereço wss://"; return }
    end()
    status.text = "Conectando…"
    Link.socket = OkHttpClient().newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
      override fun onOpen(ws: WebSocket, r: Response) { ws.send("""{"t":"host"}""") }
      override fun onMessage(ws: WebSocket, text: String) {
        val m = JSONObject(text)
        runOnUiThread {
          if (ws !== Link.socket) return@runOnUiThread
          if (m.getString("t") == "code") status.text = "Código: " + m.getString("code")
          if (m.getString("t") == "request") ask(m.getString("name"))
        }
      }
      override fun onClosing(ws: WebSocket, c: Int, r: String) { ws.close(1000, null); lost(ws) }
      override fun onFailure(ws: WebSocket, t: Throwable, r: Response?) { lost(ws) }
      private fun lost(ws: WebSocket) = runOnUiThread { if (ws === Link.socket) end() }
    })
  }
  private fun ask(name: String) {
    AlertDialog.Builder(this).setTitle("$name quer ver sua tela")
      .setMessage("Tudo o que aparecer será visto, inclusive senhas e mensagens. Só permita se conhece essa pessoa.")
      .setCancelable(false)
      .setNegativeButton("Recusar") { _, _ -> end() }
      .setPositiveButton("Permitir") { _, _ ->
        startActivityForResult(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(), 1)
      }.show()
  }
  override fun onActivityResult(req: Int, result: Int, data: Intent?) {
    if (req != 1) return
    if (result != RESULT_OK || data == null || Link.socket == null) { end(); return }
    startForegroundService(Intent(this, CaptureService::class.java).putExtra("code", result).putExtra("data", data))
    status.text = "Compartilhando sua tela"
  }
}
