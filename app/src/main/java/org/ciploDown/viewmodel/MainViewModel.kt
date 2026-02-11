package org.ciploDown.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import java.text.SimpleDateFormat
import java.util.*

sealed class DownloadState {
    object Idle : DownloadState()
    data class Downloading(val progress: Int, val size: String) : DownloadState()
    object Finished : DownloadState()
    object Cancelled : DownloadState()
}

class MainViewModel : ViewModel() {
    private val _logs = MutableLiveData<String>("")
    val logs: LiveData<String> get() = _logs

    private val _downloadState = MutableLiveData<DownloadState>(DownloadState.Idle)
    val downloadState: LiveData<DownloadState> get() = _downloadState

    fun updateState(state: DownloadState) {
        _downloadState.postValue(state)
    }

//    fun prepareForNewDownload() {
//        _downloadState.value = DownloadState.Idle
//    }

    fun clearLogs() {
        _logs.postValue("")
    }



    fun addLog(message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.ENGLISH).format(Date())
        val currentText = _logs.value ?: ""
        _logs.postValue("$currentText[$time] $message\n")
    }
}