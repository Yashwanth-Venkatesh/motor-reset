package com.test.motorReset.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FirebaseRepository {

    private val database: DatabaseReference = FirebaseDatabase.getInstance().reference
    private val resetRef: DatabaseReference = database.child("motor_reset")
    private val updateRef: DatabaseReference = database.child("app_update")

    val todayDate: String
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    // Emits true when connected to Firebase servers, false when offline
    val isConnected: Flow<Boolean> = callbackFlow {
        val connectedRef = FirebaseDatabase.getInstance().getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Boolean::class.java) ?: false)
            }
            override fun onCancelled(error: DatabaseError) {
                trySend(false)
            }
        }
        connectedRef.addValueEventListener(listener)
        awaitClose { connectedRef.removeEventListener(listener) }
    }

    fun observeResetData(): Flow<ResetData?> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    val resetBy = snapshot.child("resetBy").getValue(String::class.java) ?: ""
                    val resetAt = snapshot.child("resetAt").getValue(Long::class.java) ?: 0L
                    val resetDate = snapshot.child("resetDate").getValue(String::class.java) ?: ""
                    trySend(ResetData(resetBy, resetAt, resetDate))
                } else {
                    trySend(null)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }

        resetRef.addValueEventListener(listener)
        awaitClose { resetRef.removeEventListener(listener) }
    }

    suspend fun markAsReset(userName: String) {
        val now = System.currentTimeMillis()
        val today = todayDate
        val data = mapOf(
            "resetBy" to userName,
            "resetAt" to now,
            "resetDate" to today
        )
        resetRef.setValue(data).await()
    }

    suspend fun clearReset() {
        resetRef.removeValue()
    }

    suspend fun fetchUpdateInfo(): AppUpdateInfo? {
        return try {
            val snapshot = updateRef.get().await()
            if (!snapshot.exists()) return null
            val versionCode = snapshot.child("latest_version_code").getValue(Long::class.java)
                ?: return null
            val downloadUrl = snapshot.child("download_url").getValue(String::class.java)
                ?: return null
            AppUpdateInfo(
                latestVersionCode = versionCode,
                latestVersionName = snapshot.child("latest_version_name").getValue(String::class.java) ?: "",
                downloadUrl = downloadUrl,
                releaseNotes = snapshot.child("release_notes").getValue(String::class.java) ?: ""
            )
        } catch (e: Exception) {
            null
        }
    }
}
