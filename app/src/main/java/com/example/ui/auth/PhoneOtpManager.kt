package com.example.ui.auth

import android.app.Activity
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

object PhoneOtpManager {
    private const val TAG = "PhoneOtpManager"

    fun normalizeInternationalPhone(countryCode: String, rawNumber: String): String {
        val cc = countryCode.trim().let { if (it.startsWith("+")) it else "+$it" }
        val digits = rawNumber.filter { it.isDigit() }
        val trimmedLocal = rawNumber.trim()
        return if (trimmedLocal.startsWith("+")) {
            "+" + trimmedLocal.filter { it.isDigit() }
        } else {
            cc + digits.trimStart('0')
        }
    }

    fun isValidE164(phone: String): Boolean {
        return Regex("^\\+[1-9][0-9]{6,14}$").matches(phone.trim())
    }

    fun sendOtp(
        activity: Activity,
        e164Phone: String,
        forceResendingToken: PhoneAuthProvider.ForceResendingToken? = null,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
        onAutoVerified: (PhoneAuthCredential) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isValidE164(e164Phone)) {
            onError("Enter a valid international phone number (E.164 format, e.g. +8801712345678)")
            return
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onAutoVerified(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.w(TAG, "Phone OTP verification failed: ${e.message}", e)
                val friendly = when {
                    e.message?.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) == true ||
                        e.message?.contains("SMS unable to be sent", ignoreCase = true) == true ||
                        e.message?.contains("disabled", ignoreCase = true) == true ->
                        "Phone Sign-In is not yet enabled in Firebase Console. Enable Phone provider under Authentication > Sign-in method."
                    e.message?.contains("BILLING", ignoreCase = true) == true ->
                        "Firebase Blaze plan or test phone numbers are required for SMS OTP delivery."
                    else -> e.localizedMessage ?: "OTP request failed"
                }
                onError(friendly)
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId, token)
            }
        }

        val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(e164Phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (forceResendingToken != null) {
            builder.setForceResendingToken(forceResendingToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    suspend fun signInWithOtp(
        verificationId: String,
        code: String
    ): Result<String> {
        return try {
            val credential = PhoneAuthProvider.getCredential(verificationId, code.trim())
            signInWithCredential(credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithCredential(credential: PhoneAuthCredential): Result<String> {
        return try {
            val result = Firebase.auth.signInWithCredential(credential).await()
            val phone = result.user?.phoneNumber ?: ""
            Result.success(phone)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "OTP sign-in failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun linkPhoneToCurrentUser(
        verificationId: String,
        code: String
    ): Result<String> {
        return try {
            val credential = PhoneAuthProvider.getCredential(verificationId, code.trim())
            linkWithCredential(credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Phone OTP linking failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun linkWithCredential(credential: PhoneAuthCredential): Result<String> {
        return try {
            val user = Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("Not signed in"))
            val result = user.linkWithCredential(credential).await()
            Result.success(result.user?.phoneNumber ?: "")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Phone OTP credential linking failed: ${e.message}", e)
            Result.failure(e)
        }
    }
}
