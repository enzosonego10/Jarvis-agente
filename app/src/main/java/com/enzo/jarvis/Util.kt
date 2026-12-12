package com.enzo.jarvis

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun get(c: Context, k: String, d: String = ""): String =
        (sp(c).getString(k, d) ?: d).ifBlank { d }

    fun set(c: Context, k: String, v: String) {
        sp(c).edit().putString(k, v.trim()).apply()
    }
}

object Net {
    fun bytes(
        method: String,
        url: String,
        body: String?,
        headers: Map<String, String>,
        timeoutMs: Int
    ): Pair<Int, ByteArray> {
        val con = URL(url).openConnection() as HttpURLConnection
        con.requestMethod = method
        con.connectTimeout = timeoutMs
        con.readTimeout = timeoutMs
        headers.forEach { (k, v) -> con.setRequestProperty(k, v) }
        if (body != null) {
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = con.responseCode
        val stream = if (code in 200..299) con.inputStream else con.errorStream
        val dados = stream?.use { it.readBytes() } ?: ByteArray(0)
        con.disconnect()
        return code to dados
    }

    fun call(
        method: String,
        url: String,
        body: String?,
        headers: Map<String, String>,
        timeoutMs: Int
    ): Pair<Int, String> {
        val (code, dados) = bytes(method, url, body, headers, timeoutMs)
        return code to String(dados, Charsets.UTF_8)
    }
}

/** Voz do Jarvis pelo Fish Audio. Se der qualquer problema, devolve null e o app usa a voz do Android. */
object FishVoice {
    const val VOZ_PADRAO = "a5b93aeddcc948c19ea04f0afe9d178c"

    fun gerar(c: Context, texto: String): java.io.File? {
        val chave = Prefs.get(c, "fish")
        if (chave.isEmpty()) return null
        return try {
            val corpo = JSONObject()
                .put("text", texto)
                .put("reference_id", Prefs.get(c, "voz", VOZ_PADRAO))
                .put("format", "mp3")
                .put("latency", "low")
                .put("normalize", true)
                .put("language", "pt-BR")
            val cab = mapOf(
                "Authorization" to "Bearer $chave",
                "model" to Prefs.get(c, "fish_modelo", "s2.1-pro-free")
            )
            val (code, dados) = Net.bytes("POST", "https://api.fish.audio/v1/tts", corpo.toString(), cab, 15000)
            if (code !in 200..299 || dados.isEmpty()) {
                Log.e("Jarvis", "Fish Audio respondeu $code")
                return null
            }
            val arq = java.io.File(c.cacheDir, "fala.mp3")
            arq.writeBytes(dados)
            arq
        } catch (e: Exception) {
            Log.e("Jarvis", "Fish Audio", e)
            null
        }
    }
}

object Pc {
    private fun base(c: Context) = "http://${Prefs.get(c, "ip")}:8765"
    private fun token(c: Context) = mapOf("X-Token" to Prefs.get(c, "token"))

    fun send(c: Context, acao: JSONObject) {
        Thread {
            try {
                Net.call("POST", base(c) + "/cmd", acao.toString(), token(c), 5000)
            } catch (e: Exception) {
                Log.e("Jarvis", "PC", e)
            }
        }.start()
    }

    fun ping(c: Context): String {
        if (Prefs.get(c, "ip").isEmpty()) return "Preencha o IP do computador."
        return try {
            val (code, _) = Net.call("GET", base(c) + "/ping", null, token(c), 4000)
            when (code) {
                200 -> "Computador conectado."
                401 -> "Computador achado, mas o código está errado."
                else -> "O computador respondeu com erro $code."
            }
        } catch (e: Exception) {
            "Não consegui falar com o computador. Confira o IP, o Wi-Fi e se o programa do PC está aberto."
        }
    }
}
