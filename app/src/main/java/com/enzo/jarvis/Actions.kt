package com.enzo.jarvis

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.util.Log
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object Actions {
    /** Devolve false se não conseguiu executar a ação. */
    fun run(c: Context, a: JSONObject?): Boolean {
        if (a == null) return true
        return try {
            when (a.optString("tipo")) {
                "alarme" -> alarme(c, a)
                "timer" -> timer(c, a)
                "evento" -> evento(c, a)
                "abrir_app" -> abrirApp(c, a.optString("nome"))
                "pc_abrir_app", "pc_abrir_site", "pc_comando", "pc_bloquear" -> {
                    Pc.send(c, a)
                    true
                }
                else -> true
            }
        } catch (e: Exception) {
            Log.e("Jarvis", "acao", e)
            false
        }
    }

    private fun alarme(c: Context, a: JSONObject): Boolean {
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, a.optInt("hora"))
            .putExtra(AlarmClock.EXTRA_MINUTES, a.optInt("minuto"))
            .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("texto", "Jarvis"))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return true
    }

    private fun timer(c: Context, a: JSONObject): Boolean {
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, a.optInt("segundos", 60))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return true
    }

    private fun evento(c: Context, a: JSONObject): Boolean {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val inicio = fmt.parse(a.getString("inicio"))?.time ?: return false
        val fim = inicio + a.optInt("duracao_min", 60) * 60000L
        val cr = c.contentResolver

        var calId = -1L
        cr.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID),
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${CalendarContract.Calendars.VISIBLE} = 1",
            arrayOf("500"),
            null
        )?.use { if (it.moveToFirst()) calId = it.getLong(0) }
        if (calId < 0) return false

        val v = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calId)
            put(CalendarContract.Events.TITLE, a.optString("titulo", "Compromisso"))
            put(CalendarContract.Events.DTSTART, inicio)
            put(CalendarContract.Events.DTEND, fim)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        val uri = cr.insert(CalendarContract.Events.CONTENT_URI, v) ?: return false
        val id = uri.lastPathSegment?.toLongOrNull() ?: return true
        val lembrete = ContentValues().apply {
            put(CalendarContract.Reminders.EVENT_ID, id)
            put(CalendarContract.Reminders.MINUTES, 10)
            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
        }
        cr.insert(CalendarContract.Reminders.CONTENT_URI, lembrete)
        return true
    }

    private fun abrirApp(c: Context, nome: String): Boolean {
        val pm = c.packageManager
        val lista = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
        val alvo = nome.lowercase().trim()
        val achado = lista.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(alvo) } ?: return false
        val i = pm.getLaunchIntentForPackage(achado.activityInfo.packageName) ?: return false
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}
