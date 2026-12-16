package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val activity = context.findActivity()
            if (activity == null) {
                onUnauthenticated()
                return@launch
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun acquireGoogleIdToken(
    context: Context,
    credentialManager: CredentialManager,
    onTokenReceived: (String) -> Unit,
    onError: (String) -> Unit,
    scope: CoroutineScope,
    onCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onError("إعداد Google Sign-In غير مكتمل في المشروع.")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onError("تعذر فتح نافذة Google من السياق الحالي.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                onTokenReceived(token)
            } else {
                onError("نوع بيانات اعتماد غير متوقع.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Credential flow cancelled or dismissed: ${e.message}", e)
            onCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Google Credential flow failed", e)
            onError(e.localizedMessage ?: "تعذر التحقق من حساب Google.")
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    acquireGoogleIdToken(
        context = context,
        credentialManager = credentialManager,
        onTokenReceived = { token ->
            scope.launch {
                try {
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("Auth", "Firebase Google Sign-In failed", e)
                    onAuthError(e.localizedMessage ?: "فشل تسجيل الدخول بحساب Google.")
                }
            }
        },
        onError = onAuthError,
        scope = scope,
        onCancelled = onAuthCancelled
    )
}

fun signOutGoogle(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun GoogleSignInButton(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }

    Button(
        onClick = {
            isLoading = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    onAuthError(msg)
                },
                scope = scope,
                onAuthCancelled = { isLoading = false }
            )
        },
        enabled = !isLoading,
        colors = ButtonDefaults.buttonColors(
            containerColor = ShamEmerald,
            contentColor = ShamObsidian
        ),
        modifier = modifier
            .height(50.dp)
            .testTag("google_sign_in_button")
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = ShamObsidian,
                strokeWidth = 2.dp
            )
        } else {
            Icon(Icons.Outlined.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.guest_sign_in_google_cta), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun AccountStatusCard(
    userEmail: String?,
    displayName: String?,
    photoUrl: String? = null,
    avatarBase64: String? = null,
    isSignedIn: Boolean = !userEmail.isNullOrBlank(),
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val customBitmap = remember(avatarBase64) {
        avatarBase64?.let { raw ->
            runCatching {
                val bytes = Base64.decode(raw, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    ShamGlassCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isSignedIn) {
                val primaryContact = userEmail?.takeIf { it.isNotBlank() } ?: "حساب Google موثّق"

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (customBitmap != null) {
                        Image(
                            bitmap = customBitmap,
                            contentDescription = "الصورة الشخصية للحساب",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                        )
                    } else if (!photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = "صورة الحساب",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        ShamGlowIconBox(
                            icon = Icons.Outlined.CloudDone,
                            contentDescription = "متصل بحساب Google",
                            boxSize = 44.dp,
                            iconTint = ShamEmerald
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(displayName?.takeIf { it.isNotBlank() } ?: "مستخدم شام AI", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        Text(primaryContact, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onSyncNow,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                        modifier = Modifier.weight(1f).testTag("sync_now_button")
                    ) {
                        Text("مزامنة الآن")
                    }
                    OutlinedButton(
                        onClick = { signOutGoogle(credentialManager, scope, onSignOut) },
                        modifier = Modifier.weight(1f).testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تسجيل الخروج")
                    }
                }
            } else {
                Text(
                    "الوصول الكامل مفعل محلياً (بدون تسجيل دخول)",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamEmerald
                )
                Text(
                    "تعمل جميع أدوات التطبيق والذكاء الاصطناعي بالكامل. يمكنك اختيارياً تسجيل الدخول بحساب Google للمزامنة السحابية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
                GoogleSignInButton(
                    onAuthSuccess = {
                        errorMsg = null
                        onAuthSuccess()
                    },
                    onAuthError = { errorMsg = it },
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = ShamWarning)
                }
            }
        }
    }
}

@Composable
fun GuestSignedInRequiredScreen(
    featureTitle: String,
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var authError by remember { mutableStateOf<String?>(null) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp)
            .testTag("guest_feature_locked_screen")
    ) {
        ShamGlassCard(modifier = Modifier.widthIn(max = 520.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("guest_locked_back_btn")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
                    }
                    ShamGlowIconBox(
                        icon = Icons.Outlined.Lock,
                        contentDescription = null,
                        boxSize = 40.dp,
                        iconTint = ShamWarning
                    )
                    Column(Modifier.weight(1f)) {
                        Text(featureTitle, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        Text(
                            stringResource(R.string.guest_feature_locked_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = ShamWarning
                        )
                    }
                }

                Text(
                    stringResource(R.string.guest_feature_locked_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )

                GoogleSignInButton(
                    onAuthSuccess = {
                        authError = null
                        onAuthSuccess()
                    },
                    onAuthError = { authError = it },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = onContinueAsGuest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("guest_locked_continue_chat_btn")
                ) {
                    Text("العودة للمحادثة النصية المجانية كزائر", color = ShamEmerald)
                }

                authError?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = ShamError)
                }
            }
        }
    }
}

@Composable
fun GuestMigrationDialog(
    guestChatCount: Int,
    isBusy: Boolean,
    onMigrate: () -> Unit,
    onDiscard: () -> Unit,
    onDismissLater: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismissLater() },
        icon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = ShamEmerald) },
        title = { Text(stringResource(R.string.guest_migration_title), color = ShamSilverBright) },
        text = {
            Text(
                "لديك $guestChatCount محادثة محلية محفوظة من جلسة الزائر. هل ترغب بنقلها ودمجها مع حساب Google الخاص بك أم تجاهلها وحذفها؟",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
        },
        confirmButton = {
            Button(
                onClick = onMigrate,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                modifier = Modifier.testTag("guest_migration_confirm_btn")
            ) {
                Text(stringResource(R.string.guest_migration_confirm))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = onDiscard,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("guest_migration_discard_btn")
                ) {
                    Text(stringResource(R.string.guest_migration_discard), color = ShamError)
                }
            }
        },
        modifier = Modifier.testTag("guest_migration_dialog")
    )
}
