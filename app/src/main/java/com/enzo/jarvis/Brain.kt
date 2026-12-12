package com.enzo.jarvis

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Reply(val fala: String, val acao: JSONObject?)

/** Comandos simples resolvidos no próprio celular, sem internet: resposta instantânea. */
object Local {
    private val ptBR = Locale("pt", "BR")

    fun tryHandle(texto: String): Reply? {
        val t = texto.lowercase(ptBR).trim()

        if (Regex("\\bque horas\\b|\\bhoras são\\b|\\bme diga as horas\\b").containsMatchIn(t)) {
            val c = Calendar.getInstance()
            val h = c.get(Calendar.HOUR_OF_DAY)
            val m = c.get(Calendar.MINUTE)
            val inicio = if (h == 1) "É 1 hora" else "São $h horas"
            val min = when {
                m == 0 -> " em ponto"
                m == 1 -> " e 1 minuto"
                else -> " e $m minutos"
            }
            return Reply("$inicio$min, senhor.", null)
        }

        if (Regex("\\bque dia é hoje\\b|\\bqual a data\\b|\\bdata de hoje\\b").containsMatchIn(t)) {
            val data = SimpleDateFormat("EEEE, d 'de' MMMM", ptBR).format(Date())
            return Reply("Hoje é $data, senhor.", null)
        }

        val abrir = Regex("^(abra|abre|abrir|inicie|iniciar)\\s+(o |a |os |as )?(.+)$").find(t)
        if (abrir != null && !t.contains("computador") && !t.contains(" pc")) {
            val nome = abrir.groupValues[3].trim()
            val acao = JSONObject().put("tipo", "abrir_app").put("nome", nome)
            return Reply("Abrindo $nome, senhor.", acao)
        }
        return null
    }
}

/** Gemini: devolve a fala e, quando preciso, uma ação em JSON. */
object Brain {
    private fun prompt(): String {
        val agora = SimpleDateFormat("EEEE, dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date())
        return """
Você é o Jarvis, assistente pessoal por voz do Enzo. Trate-o sempre por "senhor".
Fale em português do Brasil, com educação e um toque de humor seco. Respostas curtíssimas: no máximo 2 frases, sem listas, sem emojis, pois serão lidas em voz alta.
Agora é: $agora.

Responda SOMENTE com um JSON neste formato: {"fala": "texto para falar", "acao": null}
Quando o pedido exigir uma ação, preencha "acao" com UM destes formatos:
{"tipo":"alarme","hora":7,"minuto":30,"texto":"Acordar"}
{"tipo":"timer","segundos":600}
{"tipo":"evento","titulo":"Dentista","inicio":"2026-12-15 14:00","duracao_min":60}
{"tipo":"abrir_app","nome":"whatsapp"}
{"tipo":"pc_abrir_app","nome":"chrome"}
{"tipo":"pc_abrir_site","url":"https://www.youtube.com"}
{"tipo":"pc_comando","comando":"comando do sistema do computador"}
{"tipo":"pc_bloquear"}
Use as ações "pc_..." só quando ele pedir algo no computador. "alarme" e "timer" valem para o celular. Datas relativas ("amanhã", "sexta") devem ser convertidas para a data real usando o dia de hoje.
Se não precisar de ação, use "acao": null.
""".trimIndent()
    }

    fun ask(c: Context, texto: String): Reply {
        val key = Prefs.get(c, "gemini")
        val modelo = Prefs.get(c, "modelo", "gemini-2.5-flash")
        if (key.isEmpty()) return Reply("Falta a chave do Gemini, senhor.", null)
        return try {
            val gen = JSONObject()
                .put("responseMimeType", "application/json")
                .put("maxOutputTokens", 400)
                .put("temperature", 0.6)
            if (modelo.contains("2.5")) {
                gen.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            }
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt()))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", texto)))))
                .put("generationConfig", gen)

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelo:generateContent"
            val (code, resp) = Net.call("POST", url, body.toString(), mapOf("x-goog-api-key" to key), 20000)
            if (code == 429) return Reply("Atingi o limite gratuito do Gemini, senhor. Tente de novo em um minuto.", null)
            if (code !in 200..299) return Reply("O Gemini respondeu com erro $code, senhor.", null)

            val saida = JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            val limpo = saida.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val o = JSONObject(limpo)
            Reply(o.optString("fala", "Pronto, senhor."), o.optJSONObject("acao"))
        } catch (e: Exception) {
            Reply("Tive um problema de conexão, senhor.", null)
        }
    }
}
