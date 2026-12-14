package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class AccountCredentialsRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val contactsRepo by lazy { ShamContactsRepository(context, db, auth) }

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("يرجى تسجيل الدخول بحساب Google أولاً.")

    suspend fun reauthenticateWithGoogle(googleIdToken: String): Result<Unit> {
        return try {
            val user = requireUser()
            val cred = GoogleAuthProvider.getCredential(googleIdToken, null)
            try {
                user.reauthenticate(cred).await()
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                throw RecentLoginRequiredException()
            }
            user.reload().await()
            contactsRepo.ensureProfileAndDirectoryBootstrapped()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }
}
