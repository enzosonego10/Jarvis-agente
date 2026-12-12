package com.enzo.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val campos = LinkedHashMap<String, EditText>()
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val ciano = Color.parseColor("#22D3EE")

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(40), px(20), px(28))
        }
        col.addView(TextView(this).apply {
            text = "JARVIS"
            textSize = 30f
            setTextColor(ciano)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.25f
        })
        col.addView(TextView(this).apply {
            text = "Configure uma vez e toque em Ligar."
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, px(4), 0, px(16))
        })

        fun campo(chave: String, rotulo: String, padrao: String = "") {
            col.addView(TextView(this).apply {
                text = rotulo
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, px(12), 0, 0)
            })
            val e = EditText(this).apply {
                setSingleLine()
                setTextColor(Color.WHITE)
                setHintTextColor(Color.parseColor("#64748B"))
                hint = padrao
                setText(Prefs.get(this@MainActivity, chave))
            }
            campos[chave] = e
            col.addView(e)
        }
        campo("gemini", "Chave do Gemini")
        campo("pv", "Chave da Picovoice (opcional)")
        campo("modelo", "Modelo do Gemini", "gemini-2.5-flash")
        campo("fish", "Chave do Fish Audio (voz do Jarvis)")
        campo("voz", "ID da voz no Fish Audio", FishVoice.VOZ_PADRAO)
        campo("fish_modelo", "Modelo do Fish Audio", "s2.1-pro-free")
        campo("ip", "IP do computador", "192.168.0.10")
        campo("token", "Código do computador")

        fun botao(texto: String, destaque: Boolean, acao: () -> Unit) {
            col.addView(Button(this).apply {
                this.text = texto
                isAllCaps = false
                setTextColor(if (destaque) Color.parseColor("#0B1220") else Color.WHITE)
                setBackgroundColor(if (destaque) ciano else Color.parseColor("#1E293B"))
                setOnClickListener { acao() }
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(52))
                lp.topMargin = px(10)
                layoutParams = lp
            })
        }
        botao("Salvar", false) { salvar(); mostrar("Salvo.") }
        botao("Permitir abrir telas (alarme, apps)", false) { permissaoSobrePosta() }
        botao("Testar ligação com o computador", false) {
            salvar()
            mostrar("Testando...")
            Thread { val r = Pc.ping(this); runOnUiThread { mostrar(r) } }.start()
        }
        botao("Ligar Jarvis", true) { ligar(null) }
        botao("Falar agora (sem dizer Jarvis)", false) { ligar("FALAR") }
        botao("Desligar", false) {
            stopService(Intent(this, JarvisService::class.java))
            mostrar("Jarvis desligado.")
        }

        status = TextView(this).apply {
            setTextColor(ciano)
            setPadding(0, px(18), 0, 0)
        }
        col.addView(status)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B1220"))
            addView(col)
        })
    }

    private fun mostrar(t: String) { status.text = t }

    private fun salvar() {
        campos.forEach { (k, v) -> Prefs.set(this, k, v.text.toString()) }
    }

    private fun permissaoSobrePosta() {
        if (Settings.canDrawOverlays(this)) {
            mostrar("Essa permissão já está ativa.")
        } else {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
    }

    private fun ligar(acao: String?) {
        salvar()
        if (Prefs.get(this, "gemini").isEmpty()) {
            mostrar("Falta a chave do Gemini.")
            return
        }
        val precisa = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR
        )
        if (Build.VERSION.SDK_INT >= 33) precisa.add(Manifest.permission.POST_NOTIFICATIONS)
        val faltam = precisa.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (faltam.isNotEmpty()) {
            requestPermissions(faltam.toTypedArray(), 1)
            mostrar("Aceite as permissões e toque em Ligar de novo.")
            return
        }
        startForegroundService(Intent(this, JarvisService::class.java).setAction(acao))
        mostrar(if (acao == null) "Jarvis ligado. Diga \"Jarvis\"." else "Pode falar, senhor.")
    }
}
