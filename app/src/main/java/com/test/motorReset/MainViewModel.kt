package com.test.motorReset

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.pm.PackageInfoCompat
import com.test.motorReset.data.AppUpdateInfo
import com.test.motorReset.data.FirebaseRepository
import com.test.motorReset.data.ResetData
import com.test.motorReset.data.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val CHANNEL_ID = "motor_reset_channel"
        private const val NOTIFICATION_ID = 1001
    }

    private val repository = FirebaseRepository()
    private val userPreferences = UserPreferences(application)

    // null = DataStore not yet loaded; "" = loaded but no name saved; else = saved name
    val userName: StateFlow<String?> = userPreferences.userName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)  // null = loading

    val isDarkTheme: StateFlow<Boolean> = userPreferences.isDarkTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _resetData = MutableStateFlow<ResetData?>(null)
    val resetData: StateFlow<ResetData?> = _resetData.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _updateInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val updateInfo: StateFlow<AppUpdateInfo?> = _updateInfo.asStateFlow()

    private val _isResetting = MutableStateFlow(false)
    val isResetting: StateFlow<Boolean> = _isResetting.asStateFlow()

    // Non-null while the 5-second undo window is open
    private val _pendingResetName = MutableStateFlow<String?>(null)
    val pendingResetName: StateFlow<String?> = _pendingResetName.asStateFlow()

    private val _undoSecondsLeft = MutableStateFlow(0)
    val undoSecondsLeft: StateFlow<Int> = _undoSecondsLeft.asStateFlow()

    private var undoJob: Job? = null

    // true = connected to Firebase; initial true to avoid a false "offline" flash during startup
    val isConnected: StateFlow<Boolean> = repository.isConnected
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _showChangeNameDialog = MutableStateFlow(false)
    val showChangeNameDialog: StateFlow<Boolean> = _showChangeNameDialog.asStateFlow()

    fun requestNameChange() { _showChangeNameDialog.value = true }
    fun cancelNameChange()  { _showChangeNameDialog.value = false }

    private var isFirstEmission = true
    private var isLocalReset = false

    init {
        createNotificationChannel(application)
        observeResetStatus()
        scheduleMidnightReset(application)
        checkForUpdate(application)
    }

    private fun observeResetStatus() {
        viewModelScope.launch {
            repository.observeResetData().collect { data ->
                _isLoading.value = false
                val today = repository.todayDate
                // Auto-reset if stored date is not today
                if (data != null && data.resetDate != today) {
                    repository.clearReset()
                    _resetData.value = null
                } else {
                    // Notify other devices when a new reset is detected (null → non-null transition)
                    // Skip the first emission (stale state on app open) and the device that pressed the button
                    if (!isFirstEmission && data != null && _resetData.value == null && !isLocalReset) {
                        showResetNotification(data.resetBy)
                    }
                    isLocalReset = false
                    _resetData.value = data
                }
                isFirstEmission = false
            }
        }
    }

    fun markAsReset(name: String) {
        undoJob?.cancel()
        _pendingResetName.value = name
        undoJob = viewModelScope.launch {
            for (remaining in 5 downTo 1) {
                _undoSecondsLeft.value = remaining
                delay(1_000)
            }
            val pending = _pendingResetName.value ?: return@launch
            _pendingResetName.value = null
            _undoSecondsLeft.value = 0
            commitReset(pending)
        }
    }

    fun undoReset() {
        undoJob?.cancel()
        undoJob = null
        _pendingResetName.value = null
        _undoSecondsLeft.value = 0
    }

    private suspend fun commitReset(name: String) {
        _isResetting.value = true
        isLocalReset = true
        try {
            repository.markAsReset(name)
        } finally {
            _isResetting.value = false
        }
    }

    private fun createNotificationChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Motor Reset",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Motor reset status updates"
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    private fun showResetNotification(name: String) {
        val context = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_rotate)
            .setContentTitle("Motor Reset")
            .setContentText("$name completed the motor reset!!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun checkForUpdate(context: Context) {
        viewModelScope.launch {
            val info = repository.fetchUpdateInfo() ?: return@launch
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val currentVersionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
            if (info.latestVersionCode > currentVersionCode) {
                _updateInfo.value = info
            }
        }
    }

    fun dismissUpdate() {
        _updateInfo.value = null
    }

    fun saveUserName(name: String) {
        viewModelScope.launch {
            userPreferences.saveUserName(name)
            _showChangeNameDialog.value = false
        }
    }

    fun toggleTheme() {
        viewModelScope.launch {
            userPreferences.saveThemePreference(!isDarkTheme.value)
        }
    }

    private fun scheduleMidnightReset(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, MidnightResetReceiver::class.java).apply {
            action = "com.test.motorReset.MIDNIGHT_RESET"
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Schedule for next midnight
        val midnight = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        alarmManager.setRepeating(
            AlarmManager.RTC_WAKEUP,
            midnight.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }
}
