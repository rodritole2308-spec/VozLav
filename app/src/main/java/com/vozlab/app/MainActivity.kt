package com.vozlab.app

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var recordingFile: File? = null
    private var selectedUri: Uri? = null
    private var isRecording = false
    private lateinit var status: TextView
    private lateinit var recordButton: Button

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startRecording()
            else status.text = "Permiso denegado. Activa el micrófono en Ajustes."
        }

    private val audioPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                selectedUri = uri
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                }
                status.text = "Audio seleccionado. Ya puedes reproducirlo."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        status.text = "Listo. Permite el micrófono para comenzar."
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(0xFF10101A.toInt())
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val title = TextView(this).apply {
            text = "VozLab"
            textSize = 32f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "Tu pequeño estudio de grabación"
            textSize = 15f
            setTextColor(0xFFBDB5D6.toInt())
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFE5DFFF.toInt())
            setPadding(12, 24, 12, 24)
            gravity = Gravity.CENTER
        }
        recordButton = makeButton("●  Grabar voz") { onRecordPressed() }
        val stop = makeButton("■  Detener grabación") { stopRecording() }
        val play = makeButton("▶  Reproducir audio") { playAudio() }
        val importButton = makeButton("＋  Importar canción o audio") {
            audioPicker.launch(arrayOf("audio/*"))
        }
        val save = makeButton("↓  Guardar grabación en Música") { exportRecording() }
        val share = makeButton("Compartir grabación") { shareRecording() }
        val note = TextView(this).apply {
            text = "Esta primera versión permite grabar con el micrófono, importar y reproducir audios, y guardar o compartir tus grabaciones."
            textSize = 13f
            setTextColor(0xFFAAA5B8.toInt())
            setPadding(8, 28, 8, 8)
        }
        content.addView(title, lp())
        content.addView(subtitle, lp())
        content.addView(status, lp())
        listOf(recordButton, stop, play, importButton, save, share).forEach {
            content.addView(it, lp())
        }
        content.addView(note, lp())
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun lp() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply {
        bottomMargin = 14
    }

    private fun makeButton(label: String, action: () -> Unit) =
        Button(this).apply {
            text = label
            textSize = 15f
            setOnClickListener { action() }
        }

    private fun onRecordPressed() {
        if (isRecording) {
            stopRecording()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startRecording()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startRecording() {
        if (isRecording) return
        try {
            val dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir
            if (!dir.exists()) dir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            recordingFile = File(dir, "VozLab_$stamp.m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(128000)
            r.setAudioSamplingRate(44100)
            r.setOutputFile(recordingFile!!.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            isRecording = true
            recordButton.text = "■  Detener grabación"
            status.text = "Grabando… Habla cerca del micrófono."
        } catch (e: Exception) {
            releaseRecorder()
            status.text =
                "No se pudo iniciar la grabación: ${e.localizedMessage ?: "error del micrófono"}"
        }
    }

    private fun stopRecording() {
        if (!isRecording) {
            status.text = "No hay ninguna grabación en curso."
            return
        }
        try {
            recorder?.stop()
            status.text = "Grabación terminada. Puedes reproducirla, guardarla o compartirla."
        } catch (_: Exception) {
            status.text = "La grabación fue demasiado corta o falló."
            recordingFile?.delete()
            recordingFile = null
        } finally {
            releaseRecorder()
            isRecording = false
            recordButton.text = "●  Grabar voz"
        }
    }

    private fun releaseRecorder() {
        try {
            recorder?.reset()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
    }

    private fun playAudio() {
        try {
            player?.release()
            player = MediaPlayer()
            val file = recordingFile
            if (file != null && file.exists()) {
                player!!.setDataSource(file.absolutePath)
            } else if (selectedUri != null) {
                player!!.setDataSource(this, selectedUri!!)
            } else {
                status.text = "Primero graba o importa un audio."
                player?.release()
                player = null
                return
            }
            player!!.setOnPreparedListener {
                it.start()
                status.text = "Reproduciendo audio…"
            }
            player!!.setOnCompletionListener {
                status.text = "Reproducción finalizada."
            }
            player!!.setOnErrorListener { _, what, extra ->
                status.text = "No se pudo reproducir el audio (código $what/$extra)."
                true
            }
            player!!.prepareAsync()
        } catch (e: Exception) {
            status.text = "Error al reproducir: ${e.localizedMessage}"
        }
    }

    private fun exportRecording() {
        val file = recordingFile
        if (file == null || !file.exists()) {
            status.text = "Todavía no hay una grabación para guardar."
            return
        }
        try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                if (Build.VERSION.SDK_INT >= 29) {
                    put(
                        MediaStore.Audio.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_MUSIC + "/VozLab"
                    )
                }
            }
            val uri = contentResolver.insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: throw IllegalStateException("No se pudo crear el archivo")
            contentResolver.openOutputStream(uri).use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out!!)
                }
            }
            status.text = "Guardado en Música/VozLab."
        } catch (e: Exception) {
            status.text = "No se pudo guardar: ${e.localizedMessage}"
        }
    }

    private fun shareRecording() {
        val file = recordingFile
        if (file == null || !file.exists()) {
            status.text = "Primero graba un audio para compartir."
            return
        }
        val uri = FileProvider.getUriForFile(
            this,
            "$packageName.fileprovider",
            file
        )
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(share, "Compartir grabación"))
    }

    override fun onDestroy() {
        if (isRecording) {
            try {
                recorder?.stop()
            } catch (_: Exception) {
            }
        }
        releaseRecorder()
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        super.onDestroy()
    }
}
