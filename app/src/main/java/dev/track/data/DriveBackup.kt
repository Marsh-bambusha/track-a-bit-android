package dev.track.data

import com.google.gson.JsonParser
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** No disk cache, credential store, redirects or automatic retries of creates. */
object DriveBackup {
    const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val NAME = "track-a-bit.json"
    private const val FILES = "https://www.googleapis.com/drive/v3/files"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
    private val client = OkHttpClient.Builder().followRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(90, TimeUnit.SECONDS).build()
    private val reader = client.newBuilder().retryOnConnectionFailure(true).build()

    private suspend fun <T> request(token: String, builder: Request.Builder, read: (InputStream) -> T): T =
        suspendCancellableCoroutine { result ->
            val request = builder.header("Authorization", "Bearer $token").build()
            val transport = if (request.method() == "GET") reader else client
            val call = transport.newCall(request)
            result.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = result.resumeWithException(e)
                override fun onResponse(call: Call, response: okhttp3.Response) {
                    try {
                        val value = response.use {
                            when (it.code()) {
                                401, 403 -> throw BackupProblem("Drive access denied. Check permissions and available storage, then reconnect.")
                                404 -> missing()
                            }
                            if (!it.isSuccessful) throw BackupProblem("Google Drive is unavailable. Try again later.")
                            read(checkNotNull(it.body()).byteStream())
                        }
                        result.resume(value)
                    } catch (e: Exception) {
                        result.resumeWithException(e)
                    }
                }
            })
        }

    private fun missing(): Nothing = throw BackupProblem("No Track a Bit backup found in this Google Drive.")

    private suspend fun find(token: String): String? {
        val url = HttpUrl.get(FILES).newBuilder()
            .addQueryParameter("spaces", "appDataFolder")
            .addQueryParameter("q", "trashed = false and name = '$NAME'")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("fields", "files(id),nextPageToken")
            .build()
        return request(token, Request.Builder().url(url)) { stream ->
            val page = JsonParser.parseReader(stream.reader()).asJsonObject
            val files = page.getAsJsonArray("files")
            if (files.size() == 0) {
                check(!page.has("nextPageToken"))
                null
            } else files[0].asJsonObject.get("id").asString.also {
                require(it.matches(Regex("[a-zA-Z0-9_-]+")))
            }
        }
    }

    suspend fun upload(token: String, bytes: ByteArray) {
        val id = find(token)
        val json = MediaType.get("application/json")
        val content = RequestBody.create(json, bytes)
        val builder = if (id == null) {
            val metadata = """{"name":"$NAME","parents":["appDataFolder"]}"""
            val multipart = MultipartBody.Builder().setType(MediaType.get("multipart/related"))
                .addPart(RequestBody.create(json, metadata)).addPart(content).build()
            Request.Builder().url("$UPLOAD?uploadType=multipart").post(multipart)
        } else Request.Builder().url("$UPLOAD/$id?uploadType=media").patch(content)
        request(token, builder) { Unit }
    }

    suspend fun download(token: String): DiaryBackup {
        val id = find(token) ?: missing()
        return request(token, Request.Builder().url("$FILES/$id?alt=media"), BackupJson::decode)
    }
}
