package com.example.data

import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

object MediaStorageHelper {
    private const val TAG = "MediaStorage"

    suspend fun uploadImage(chatId: String, imageUri: Uri): Result<String> {
        return try {
            val storageRef = Firebase.storage.reference
                .child("chats/$chatId/images/${UUID.randomUUID()}.jpg")
            storageRef.putFile(imageUri).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Image upload failed (enable Firebase Storage in Console): ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun uploadVoiceNote(chatId: String, file: File): Result<String> {
        return try {
            val storageRef = Firebase.storage.reference
                .child("chats/$chatId/voice/${UUID.randomUUID()}.m4a")
            storageRef.putFile(Uri.fromFile(file)).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Voice upload failed (enable Firebase Storage in Console): ${e.message}", e)
            Result.failure(e)
        }
    }
}
