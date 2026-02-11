package org.ciploDown.ui

import android.annotation.SuppressLint
import android.content.*
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.os.*
import android.view.LayoutInflater
import android.view.View
import android.webkit.CookieManager
import android.widget.*
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.*
import org.json.JSONObject
import org.ciploDown.*
import org.ciploDown.databinding.ActivityMainBinding
import org.ciploDown.viewmodel.DownloadState
import org.ciploDown.viewmodel.MainViewModel
import java.io.File
import androidx.core.net.toUri
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private var cookiesYT: String? = null
    private var logSheet: LogBottomSheet? = null

    private var isAnalyzing = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val type = i?.getStringExtra("type")
            if (viewModel.downloadState.value is DownloadState.Cancelled && type == "PROGRESS") return

            when (type) {
                "PROGRESS" -> {
                    val value = i.getIntExtra("value", 0)
                    val size = i.getStringExtra("size") ?: ""
                    viewModel.updateState(DownloadState.Downloading(value, size))
                }
                "LOG" -> viewModel.addLog(i.getStringExtra("message") ?: "")
                "FINISHED" -> {
                    viewModel.updateState(DownloadState.Finished)
                    viewModel.addLog("[OK] Download finished successfully.")
                    showSuccessDialog()
                    refreshCiploDownFolder()
                }
                "CANCELLED" -> {
                    viewModel.updateState(DownloadState.Cancelled)
                    viewModel.addLog("[!] Process terminated.")
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag", "SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        Markwon.builder(this)
            .usePlugin(TablePlugin.create(this))
            .build()
            .setMarkdown(binding.textInfo, getString(R.string.legal_info))



        if (!Python.isStarted()) Python.start(AndroidPlatform(this))
        cookiesYT = getYouTubeCookies()

        if (AppSettings.isFirstRun(this)) {
            messageDialog(
                this,
                getString(R.string.setup_title),
                getString(R.string.setup_message)
            ) {
                 AppSettings.setFirstRun(this, false)
                startPermissionFlow()
            }
        } else {
            checkLoginStep()
        }

        viewModel.downloadState.observe(this) { state ->
            when (state) {
                is DownloadState.Downloading -> {
                    binding.progressContainer.visibility = View.VISIBLE
                    binding.progressBar.progress = state.progress
                    binding.progressLabel.text = "Status: ${state.progress}% (${state.size})"
                    binding.button.isEnabled = false
                }
                else -> {
                    binding.progressContainer.visibility = View.GONE
                    binding.button.isEnabled = true
                    binding.cancelButton.isEnabled = true
                    binding.progressBar.progress = 0
                }
            }
        }

        val filter = IntentFilter("DOWNLOAD_UPDATE")
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_EXPORTED)
        else registerReceiver(receiver, filter)

        setupClickListeners()
    }

    private fun setupClickListeners() {
        binding.button.setOnClickListener {
            if (isAnalyzing || viewModel.downloadState.value is DownloadState.Downloading) {
                return@setOnClickListener
            }

            val rawUrl = binding.textInputEditText.text.toString().trim()
            if (rawUrl.isNotEmpty()) {
                isAnalyzing = true
                val formattedUrl = formatYoutubeUrl(rawUrl)
                viewModel.updateState(DownloadState.Idle)
                cookiesYT = getYouTubeCookies()
                showPersistentLogs()
                viewModel.addLog(">_ Target: $formattedUrl")
                viewModel.addLog(">_ Processing data...")
                startFetch(formattedUrl)
            }
        }

        binding.btnShowLogs.setOnClickListener { showPersistentLogs() }

        binding.cancelButton.setOnClickListener {
            it.isEnabled = false
            viewModel.updateState(DownloadState.Cancelled)
            val intent = Intent(this, DownloadService::class.java).apply { action = "STOP_DOWNLOAD" }
            startService(intent)
            viewModel.addLog(">_ Kill signal sent to worker.")
        }

        binding.btnCoffee.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW,
                Constants.URL_MY_COFFE.toUri()))
        }
    }

    private fun startFetch(url: String) {
        binding.button.isEnabled = false
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val pyModule = Python.getInstance().getModule("youtube_module")
                val pyPlugin = pyModule.callAttr("YoutubePlugin")
                val responseString = pyPlugin.callAttr("get_video_info", url, cookiesYT ?: "").toString()
                val info = JSONObject(responseString)

                if (info.has("error")) {
                    isAnalyzing = false
                    viewModel.addLog("[!] ERROR: ${info.getString("error")}")
                    withContext(Dispatchers.Main) { binding.button.isEnabled = true }
                    return@launch
                }

                withContext(Dispatchers.Main) {
                    isAnalyzing = false
                    showDownloadOptionsDialog(url, info, pyPlugin)
                }
            } catch (e: Exception) {
                isAnalyzing = false
                viewModel.addLog("[!] CRITICAL_FAIL: ${e.message}")
                withContext(Dispatchers.Main) { binding.button.isEnabled = true }
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun showDownloadOptionsDialog(url: String, info: JSONObject, py: com.chaquo.python.PyObject) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_download_options, null)
        val container = view.findViewById<LinearLayout>(R.id.optionsContainer)
        val imgThumb = view.findViewById<ImageView>(R.id.imgThumbnail)
        val txtTitle = view.findViewById<TextView>(R.id.txtVideoTitle)

        txtTitle.text = info.optString("title", "Unknown_Entity")
        Glide.with(applicationContext).load(info.optString("thumbnail")).into(imgThumb)

        val dialog = AlertDialog.Builder(this, R.style.DialogTransparent1).setView(view).create()
        val optsArray = info.getJSONArray("options")

        for (i in 0 until optsArray.length()) {
            val o = optsArray.getJSONObject(i)
            val btn = Button(this).apply {
                text = "[${o.getString("resolution")}] - ${o.getString("size_mb")}MB"
                setTextColor(ContextCompat.getColor(context, R.color.hacker_green_neon))
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.hacker_dark_gray))
                typeface = Typeface.MONOSPACE
                setOnClickListener {
                    runDownload(url, o, info.getString("title"), info.getLong("duration"), py)
                    dialog.dismiss()
                }
            }
            container.addView(btn)
        }
        dialog.show()
        binding.button.isEnabled = true
    }

    private fun runDownload(url: String, opt: JSONObject, title: String, duration: Long, py: com.chaquo.python.PyObject) {
        viewModel.updateState(DownloadState.Downloading(0, "0 MB"))

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                viewModel.addLog(">_ Extracting streams...")
                val links = JSONObject(py.callAttr("get_download_links", url, opt.getString("format_id")).toString())
                val vUrl = links.getString("video_url")
                val aUrl = links.optString("audio_url", "")
                val type = opt.getString("type")

                val path = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), getString(R.string.app_name))
                if (!path.exists()) path.mkdirs()

                val ext = if (type.contains("mp3")) "mp3" else if (type.contains("m4a")) "m4a" else "mp4"
                val sanitizedTitle = title.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                val file = getUniqueFile(path, sanitizedTitle, ext)

                val userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

                val cmd = when {
                    type == "audio_m4a" ->
                        "-reconnect 1 -reconnect_streamed 1 -reconnect_delay_max 5 -user_agent \"$userAgent\" -threads 4 -i \"$vUrl\" -vn -sn -dn -c:a copy -y \"${file.absolutePath}\""

                    type == "audio_mp3" ->
                        "-reconnect 1 -reconnect_streamed 1 -reconnect_delay_max 5 -user_agent \"$userAgent\" -threads 4 -i \"$vUrl\" -vn -sn -dn -c:a libmp3lame -preset ultrafast -abr 1 -q:a 2 -y \"${file.absolutePath}\""

                    aUrl.isNotEmpty() ->
                        "-reconnect 1 -reconnect_streamed 1 -reconnect_delay_max 5 -user_agent \"$userAgent\" -thread_queue_size 4096 -i \"$vUrl\" -thread_queue_size 4096 -i \"$aUrl\" -c copy -map 0:v:0 -map 1:a:0 -shortest -y \"${file.absolutePath}\""

                    else ->
                        "-reconnect 1 -reconnect_streamed 1 -reconnect_delay_max 5 -user_agent \"$userAgent\" -threads 4 -i \"$vUrl\" -c copy -y \"${file.absolutePath}\""
                }

                val intent = Intent(this@MainActivity, DownloadService::class.java).apply {
                    putExtra("cmd", cmd); putExtra("title", title); putExtra("duration", duration)
                }

                withContext(Dispatchers.Main) {
                    startForegroundService(intent)
                    scanMediaFile(file)
                }
            } catch (e: Exception) {
                viewModel.addLog("[!] EXECUTION_ERROR: ${e.message}")
                withContext(Dispatchers.Main) { viewModel.updateState(DownloadState.Idle) }
            }
        }
    }

    private fun getUniqueFile(directory: File, baseName: String, extension: String): File {
        var file = File(directory, "$baseName.$extension")
        var suffix = 1
        while (file.exists()) {
            file = File(directory, "${baseName}_$suffix.$extension")
            suffix++
        }
        return file
    }

    private fun scanMediaFile(file: File) {
        MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), null) { path, _ ->
            viewModel.addLog(">_ Media Indexed: $path")
        }
    }

    private fun showSuccessDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.notif_finished_title))
            .setMessage(getString(R.string.notif_finished_msg))
            .setPositiveButton("OK", null)
            .show()
    }

    private fun getYouTubeCookies(): String? = CookieManager.getInstance().getCookie("https://www.youtube.com")

    private fun formatYoutubeUrl(inputUrl: String): String {
        return if (inputUrl.contains("/shorts/")) {
            val videoId = inputUrl.substringAfter("/shorts/").substringBefore("?").substringBefore("/")
            "https://m.youtube.com/watch?v=$videoId"
        } else inputUrl
    }

    private fun showPersistentLogs() {
        if (logSheet == null || !logSheet!!.isAdded) {
            logSheet = LogBottomSheet()
            logSheet!!.show(supportFragmentManager, "logs")
        }
    }

    private fun startPermissionFlow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            } else {
                checkLoginStep()
            }
        } else {
            checkLoginStep()
        }
    }

    private fun refreshCiploDownFolder(){

        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val ciploDownDir = File(downloadDir, getString(R.string.app_name))

        if (ciploDownDir.exists() && ciploDownDir.isDirectory){
            val files = ciploDownDir.listFiles()?.filter {
                it.isFile && listOf("mp4", "mp3", "m4a").contains(it.extension.lowercase())
            }?: return

            val filePaths = files.map { it.absolutePath }.toTypedArray()

            MediaScannerConnection.scanFile(
                this,
                filePaths,
                null,
                null
            )
        }

    }

    private fun checkLoginStep() {
        if (cookiesYT == null || !cookiesYT!!.contains("SID")) {
            val loginDialog = YoutubeLoginDialog(this) { capturedCookies ->
                cookiesYT = capturedCookies
                viewModel.addLog("System: Login success! Ready to download.")
            }
            loginDialog.show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            if (grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                viewModel.addLog("System: Notification permission granted.")
            } else {
                viewModel.addLog("Warning: Notification permission denied.")
            }
            checkLoginStep()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(receiver) } catch (e: Exception) {}
    }
}