package dev.track

import android.accounts.Account
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.track.data.*
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class DriveAction { CONNECT, UPLOAD, DOWNLOAD }

@HiltViewModel
class BackupModel @Inject constructor(private val app: Application, private val dao: DiaryDao) : ViewModel() {
    private val prefs = app.getSharedPreferences("drive-session", 0)
    private var account by mutableStateOf(prefs.getString("account", null))
    val signedIn get() = account != null
    private val work get() = WorkManager.getInstance(app)
    private val prompts = Channel<PendingIntent>(Channel.BUFFERED)
    val consent = prompts.receiveAsFlow()
    private var task: Job? = null
    private var authorization: Pair<DriveAction, String>? = null
    var busy by mutableStateOf(false)
        private set
    var canSignOut by mutableStateOf(true)
        private set
    var message by mutableStateOf("")
        private set
    var pending by mutableStateOf<DiaryBackup?>(null)
        private set
    var revision by mutableIntStateOf(0)
        private set

    fun notice(text: String) { message = text }

    private fun runAction(drive: Boolean = false, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        canSignOut = drive
        message = ""
        task = viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupProblem) {
                message = e.explanation
            } catch (_: ApiException) {
                message = "Google authorization failed. Check your connection, Play services and account access."
            } catch (e: IOException) {
                message = if (drive) when (e) {
                    is java.net.UnknownHostException -> "Drive address lookup failed. Try another network or check Private DNS."
                    is javax.net.ssl.SSLException -> "Secure connection to Drive failed. Check your phone’s date and time and try another network."
                    is java.io.InterruptedIOException -> "Drive transfer timed out or was interrupted. Try again on a stable connection."
                    is java.net.ConnectException -> "Could not connect to Drive. Try switching between Wi-Fi and mobile data."
                    else -> "Drive transfer interrupted. Check your connection and try again."
                }
                    else "Cannot read or write the file. Check the file and available storage."
            } catch (_: Exception) {
                message = if (drive) "Drive action failed. Check Google Play services and try again."
                    else "Backup or restore failed. Your diary was not replaced."
            } finally {
                if (isActive) {
                    busy = authorization != null
                    canSignOut = true
                }
            }
        }
    }

    private suspend fun bytes() = withContext(Dispatchers.IO) {
        val enabled = work.getWorkInfosForUniqueWorkFlow(WEEKLY_KEY).first().any { !it.state.isFinished }
        BackupJson.encode(dao.snapshot(enabled))
    }

    fun export(uri: Uri) = runAction {
        val data = bytes()
        withContext(Dispatchers.IO) {
            checkNotNull(app.contentResolver.openOutputStream(uri, "wt")).use { it.write(data) }
        }
        message = "Backup file saved."
    }

    fun importFile(uri: Uri) = runAction {
        pending = withContext(Dispatchers.IO) {
            checkNotNull(app.contentResolver.openInputStream(uri)).use(BackupJson::decode)
        }
    }

    fun discard() { pending = null }

    fun restore() {
        val data = pending ?: return
        pending = null
        runAction {
            dao.replaceDiary(data)
            revision++
            message = "Diary restored."
        }
    }

    fun authorize(action: DriveAction, name: String? = account) {
        if (name.isNullOrBlank()) return notice("No Google account selected.")
        runAction(drive = true) {
            val request = AuthorizationRequest.builder()
                .setAccount(Account(name, "com.google"))
                .setRequestedScopes(listOf(Scope(DriveBackup.SCOPE))).build()
            val result = suspendCancellableCoroutine<AuthorizationResult> { continuation ->
                Identity.getAuthorizationClient(app).authorize(request)
                    .addOnSuccessListener { continuation.resume(it) }
                    .addOnFailureListener { continuation.resumeWithException(it) }
                    .addOnCanceledListener { continuation.resumeWithException(BackupProblem("Google sign-in cancelled.")) }
            }
            if (result.hasResolution()) {
                val prompt = checkNotNull(result.pendingIntent)
                authorization = action to name
                prompts.trySend(prompt)
            } else finishAuthorization(action, name, result)
        }
    }

    fun consentResult(intent: Intent?) {
        val (action, name) = authorization ?: return
        authorization = null
        busy = false
        if (intent == null) return notice("Google authorization cancelled. No changes made.")
        runAction(drive = true) {
            finishAuthorization(action, name, Identity.getAuthorizationClient(app).getAuthorizationResultFromIntent(intent))
        }
    }

    private suspend fun finishAuthorization(action: DriveAction, name: String, result: AuthorizationResult) {
        val token = result.accessToken ?: throw BackupProblem("Drive access was not granted.")
        if (DriveBackup.SCOPE !in result.grantedScopes) throw BackupProblem("Drive access was not granted.")
        when (action) {
            DriveAction.CONNECT -> {
                prefs.edit().putString("account", name).apply()
                account = name
                message = "Connected. Use Back up now to save a copy to Drive."
            }
            DriveAction.UPLOAD -> {
                DriveBackup.upload(token, bytes())
                message = "Backup saved to your Google Drive."
            }
            DriveAction.DOWNLOAD -> pending = DriveBackup.download(token)
        }
    }

    fun signOut() {
        if (!canSignOut) return
        val interrupted = busy
        task?.cancel()
        authorization = null
        busy = false
        pending = null
        prefs.edit().remove("account").apply()
        account = null
        message = if (interrupted) "Signed out. Drive action interrupted. A backup already received by Drive may be saved."
            else "Signed out. Your diary stays on this phone."
    }
}
