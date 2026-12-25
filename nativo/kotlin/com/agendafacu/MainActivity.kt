package com.agendafacu

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import android.os.Build
import android.os.Bundle
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private var esperando: MethodChannel.Result? = null

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 7) return
        val res = esperando ?: return
        esperando = null
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) { res.success(null); return }
        try {
            guardarAudio(uri)
            res.success(null)
        } catch (x: Exception) {
            res.error("audio", "No se pudo usar ese audio", null)
        }
    }

    private fun guardarAudio(uri: Uri) {
        val temporal = File(filesDir, "sonido_nuevo")
        contentResolver.openInputStream(uri)!!.use { entrada ->
            temporal.outputStream().use { entrada.copyTo(it) }
        }
        check(temporal.renameTo(File(filesDir, "sonido_propio")))
        var nombre = "Audio elegido"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) nombre = it.getString(0) ?: nombre
        }
        Datos.prefs(this).edit().putString("tono", "propio").putString("propioNombre", nombre)
            .putLong("propioSello", System.currentTimeMillis()).apply()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun configureFlutterEngine(engine: FlutterEngine) {
        super.configureFlutterEngine(engine)
        MethodChannel(engine.dartExecutor.binaryMessenger, "agenda").setMethodCallHandler { call, res ->
            val p = Datos.prefs(this)
            when (call.method) {
                "leer" -> { Datos.guardar(this, Datos.eventos(this)); res.success(p.all) }
                "poner" -> {
                    val k = call.argument<String>("k")!!
                    when (val v = call.argument<Any>("v")) {
                        is Boolean -> p.edit().putBoolean(k, v).apply()
                        is Int -> p.edit().putInt(k, v).apply()
                        is String -> p.edit().putString(k, v).apply()
                    }
                    res.success(null)
                }
                // Cancela los avisos, guarda la lista y los vuelve a programar
                "eventos" -> {
                    Datos.eventos(this).forEach { Aviso.cancelar(this, it) }
                    p.edit().putString("eventos", call.arguments as String).apply()
                    res.success(Datos.eventos(this).filter { !Aviso.programar(this, it) }.map { it.id })
                }
                "archivo" -> {
                    esperando?.success(null)
                    esperando = res
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 7)
                }
                "probar" -> { Aviso().mostrar(this, 0, "Aviso de prueba", System.currentTimeMillis()); res.success(null) }
                else -> res.notImplemented()
            }
        }
    }
}
