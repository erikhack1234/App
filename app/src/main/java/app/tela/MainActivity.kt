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
    val url = EditText(this).apply { hint = "seu-app.onrender.com" }
    status = TextView(this).apply { textSize = 22f }
    val start = Button(this).apply { text = "Gerar código v2"; setOnClickListener { connect(url.text.toString()) } }
    val stop = Button(this).apply { text = "Parar compartilhamento"; setOnClickListener { end() } }
    setContentView(LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; setPadding(48, 400, 48, 48)
      listOf(url, start, status, stop).forEach { addView(it) }
    })
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 2)
  }
  private fun end() {
    Link.socket?.close(1000, null); Link.socket = null
    stopService(Intent(this, CaptureService::class.java))
    status.text = "Parado"
  }
  private fun connect(typed: String) {
    val host = typed.replace(" ", "").substringAfter("://").substringBefore("/").lowercase()
    if (!host.contains(".")) { status.text = "Digite o endereço do Render"; return }
    end()
    status.text = "Conectando…"
    Link.socket = OkHttpClient().newWebSocket(Request.Builder().url("wss://$host").build(), object : WebSocketListener() {
      override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send("""{"t":"host"}""") }
      override fun onMessage(webSocket: WebSocket, text: String) {
        val m = JSONObject(text)
        runOnUiThread {
          if (webSocket !== Link.socket) return@runOnUiThread
          if (m.getString("t") == "code") status.text = "Código: " + m.getString("code")
          if (m.getString("t") == "request") ask(m.getString("name"))
        }
      }
      override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); lost(webSocket, "Sessão encerrada") }
      override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { lost(webSocket, "Falhou: " + t.message) }
      private fun lost(ws: WebSocket, why: String) = runOnUiThread { if (ws === Link.socket) { end(); status.text = why } }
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
    Link.socket?.send("""{"t":"allow"}""")
    startForegroundService(Intent(this, CaptureService::class.java).putExtra("code", result).putExtra("data", data))
    status.text = "Compartilhando sua tela"
  }
}
