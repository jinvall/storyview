package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "Auth"
private const val AUTO_SIGN_IN_TIMEOUT_MS = 1_500L
private const val INTERACTIVE_CREDENTIAL_TIMEOUT_MS = 15_000L
private const val FIREBASE_EXCHANGE_TIMEOUT_MS = 15_000L

private tailrec fun Context?.findActivity(): Activity? = when (this) {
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
): Job? {
    val existingUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    if (existingUser != null) {
        onAuthSuccess()
        return null
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return null
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return null
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return scope.launch {
        try {
            val response = withTimeoutOrNull(AUTO_SIGN_IN_TIMEOUT_MS) {
                credentialManager.getCredential(activity, request)
            }
            val cred = response?.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                withTimeoutOrNull(FIREBASE_EXCHANGE_TIMEOUT_MS) {
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                } ?: run {
                    onUnauthenticated()
                    return@launch
                }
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

private fun formatSigningDiagnostics(context: Context): String {
    val pkg = context.packageName
    val certs = runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            if (signingInfo == null) emptyList()
            else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners.toList()
            else signingInfo.signingCertificateHistory.toList()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures?.toList().orEmpty()
        }
    }.getOrDefault(emptyList())

    val sha1 = certs.firstOrNull()?.let { cert ->
        runCatching {
            MessageDigest.getInstance("SHA-1").digest(cert.toByteArray())
                .joinToString(":") { "%02X".format(it) }
        }.getOrNull()
    } ?: "Unavailable"

    val sha256 = certs.firstOrNull()?.let { cert ->
        runCatching {
            MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())
                .joinToString(":") { "%02X".format(it) }
        }.getOrNull()
    } ?: "Unavailable"

    val webClientSuffix = runCatching {
        context.getString(R.string.default_web_client_id).take(18) + "…"
    }.getOrElse { "MISSING" }

    return "Package: $pkg\nRuntime SHA-1: $sha1\nRuntime SHA-256: $sha256\nWeb Client ID: $webClientSuffix"
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String?) -> Unit = {},
    priorAutoSignInJob: Job? = null,
    onStatusUpdate: (String) -> Unit = {}
): Job? {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return null
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return null
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    return scope.launch {
        var currentStage = "Opening Google account picker…"
        try {
            if (priorAutoSignInJob?.isActive == true) {
                priorAutoSignInJob.cancelAndJoin()
            }
            onStatusUpdate(currentStage)
            val cred = withTimeout(INTERACTIVE_CREDENTIAL_TIMEOUT_MS) {
                credentialManager.getCredential(activity, request)
            }.credential

            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                currentStage = "Signing in with Firebase Auth…"
                onStatusUpdate(currentStage)
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                withTimeout(FIREBASE_EXCHANGE_TIMEOUT_MS) {
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                }
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned: ${cred.type}")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Google Sign-In timed out at stage: $currentStage", e)
            val diag = formatSigningDiagnostics(context)
            onAuthError(
                "Sign-in timed out while: $currentStage\nCheck that Google Play Services is active, a Google account is signed in on the device/emulator, and internet access is working.\n$diag"
            )
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            val diag = formatSigningDiagnostics(context)
            onAuthCancelled(
                "Google Sign-In did not complete.\nDetail: ${e.message ?: "Cancelled"}\n$diag"
            )
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credentials available: ${e.message}", e)
            val diag = formatSigningDiagnostics(context)
            onAuthError(
                "No Google account credential available. Ensure a Google account is signed in on this device/emulator (with Play Services) and the APK fingerprints below match Firebase.\nDetail: ${e.message ?: e::class.java.simpleName}\n$diag"
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e(TAG, "Credential provider configuration error", e)
            onAuthError(
                "Google Sign-In provider is unavailable on this device/emulator (${e.message ?: "check Google Play Services"})."
            )
        } catch (e: GetCredentialUnsupportedException) {
            Log.e(TAG, "Credential Manager unsupported on device", e)
            onAuthError(
                "Credential Manager is unsupported on this device/emulator image (${e.message ?: "use a Google Play image"})."
            )
        } catch (e: GetCredentialCustomException) {
            Log.e(TAG, "Custom credential error: ${e.type} - ${e.errorMessage}", e)
            val diag = formatSigningDiagnostics(context)
            onAuthError(
                "Credential error (${e.type}): ${e.errorMessage ?: e.localizedMessage ?: "Unknown"}\n$diag"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed at stage: $currentStage", e)
            val diag = formatSigningDiagnostics(context)
            onAuthError("${e::class.java.simpleName} ($currentStage): ${e.localizedMessage ?: "Sign in failed."}\n$diag")
        }
    }
}

fun onGoogleBrowserSignInClicked(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    priorAutoSignInJob: Job? = null,
    onStatusUpdate: (String) -> Unit = {}
): Job? {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google browser sign-in without an Activity context.")
        return null
    }
    return scope.launch {
        try {
            if (priorAutoSignInJob?.isActive == true) {
                priorAutoSignInJob.cancelAndJoin()
            }
            onStatusUpdate("Opening Google sign-in in browser…")
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            val pending = Firebase.auth.pendingAuthResult
            if (pending != null) {
                pending.await()
            } else {
                Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
            }
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Browser Google Sign-In failed", e)
            val diag = formatSigningDiagnostics(context)
            onAuthError("${e::class.java.simpleName}: ${e.localizedMessage ?: "Browser sign-in failed."}\n$diag")
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(onAuthSuccess: () -> Unit) {
    val context = LocalContext.current
    val activityContext = remember(context) { context.findActivity() ?: context }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(activityContext) { CredentialManager.create(activityContext) }

    var checkingSession by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(false) }
    var loadingStage by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }
    var activeSignInJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        autoSignInJob = attemptAutoSignIn(
            context = activityContext,
            credentialManager = credentialManager,
            onAuthSuccess = {
                checkingSession = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                checkingSession = false
            },
            scope = scope
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                        .clip(MaterialTheme.shapes.large)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1797016899526),
                        contentDescription = stringResource(R.string.cd_studio_hero),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.12f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.90f)
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_storyforge_mark_1797016899007),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.studio_tagline),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.auth_heading),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.auth_subhead),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FeatureLine(Icons.Default.AutoAwesome, stringResource(R.string.auth_feat_narrative))
                        FeatureLine(Icons.Default.PhotoLibrary, stringResource(R.string.auth_feat_consistency))
                        FeatureLine(Icons.Default.MovieCreation, stringResource(R.string.auth_feat_timeline))
                        FeatureLine(Icons.Default.VerifiedUser, stringResource(R.string.auth_feat_sync))

                        if (errorMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = errorMessage ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        Button(
                            onClick = {
                                checkingSession = false
                                errorMessage = null
                                loadingStage = "Opening Google account picker…"
                                isLoading = true
                                activeSignInJob?.cancel()
                                activeSignInJob = onGoogleSignInClicked(
                                    context = activityContext,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isLoading = false
                                        loadingStage = ""
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        loadingStage = ""
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = { msg ->
                                        isLoading = false
                                        loadingStage = ""
                                        if (!msg.isNullOrBlank()) {
                                            errorMessage = msg
                                        }
                                    },
                                    priorAutoSignInJob = autoSignInJob,
                                    onStatusUpdate = { stage ->
                                        loadingStage = stage
                                    }
                                )
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("google_sign_in_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(text = stringResource(R.string.auth_signing_in))
                            } else {
                                Text(
                                    text = stringResource(R.string.auth_google_button),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (isLoading) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (loadingStage.isNotBlank()) {
                                    Text(
                                        text = loadingStage,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        activeSignInJob?.cancel()
                                        activeSignInJob = null
                                        isLoading = false
                                        loadingStage = ""
                                        errorMessage = "Sign-in cancelled.\n${formatSigningDiagnostics(activityContext)}"
                                    }
                                ) {
                                    Text("Cancel Sign-In")
                                }
                            }
                        } else {
                            if (checkingSession) {
                                Text(
                                    text = stringResource(R.string.auth_checking),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    checkingSession = false
                                    errorMessage = null
                                    loadingStage = "Opening Google sign-in in browser…"
                                    isLoading = true
                                    activeSignInJob?.cancel()
                                    activeSignInJob = onGoogleBrowserSignInClicked(
                                        context = activityContext,
                                        onAuthSuccess = {
                                            isLoading = false
                                            loadingStage = ""
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            loadingStage = ""
                                            errorMessage = msg
                                        },
                                        scope = scope,
                                        priorAutoSignInJob = autoSignInJob,
                                        onStatusUpdate = { stage ->
                                            loadingStage = stage
                                        }
                                    )
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("google_browser_sign_in_button")
                            ) {
                                Text(
                                    text = "Sign in with Google (Browser Fallback)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.auth_privacy_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureLine(icon: ImageVector, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
