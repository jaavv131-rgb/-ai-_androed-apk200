package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class GoogleAuthSignInResult(
    val uid: String,
    val isNewUser: Boolean,
    val email: String?,
    val approvalState: LoginApprovalUiState = LoginApprovalUiState.Pending(null)
)

class ShamAuthRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val contactsRepo by lazy { ShamContactsRepository(context, db, auth) }
    private val loginApprovalRepo by lazy {
        LoginApprovalRepository(
            context = context,
            governance = OwnerGovernanceRepository(context, db, auth),
            db = db,
            auth = auth
        )
    }

    suspend fun completeGoogleAuth(googleIdToken: String): Result<GoogleAuthSignInResult> {
        return try {
            val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(googleIdToken, null)).await()
            val user = result.user ?: throw IllegalStateException("تعذر تسجيل الدخول عبر Google.")
            val isNewUser = result.additionalUserInfo?.isNewUser ?: false
            val approvalState = loginApprovalRepo.ensureLoginRequestAndFetchStatus()
                .getOrElse { LoginApprovalUiState.Pending(null) }
            if (approvalState is LoginApprovalUiState.Approved) {
                runCatching { contactsRepo.ensureProfileAndDirectoryBootstrapped() }
            }
            Result.success(
                GoogleAuthSignInResult(
                    uid = user.uid,
                    isNewUser = isNewUser,
                    email = user.email,
                    approvalState = approvalState
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(AccountValidation.mapAuthException(e), e))
        }
    }
}
