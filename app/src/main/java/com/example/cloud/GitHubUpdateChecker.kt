package com.example.cloud

import android.util.Log
import com.example.data.NetworkUsageCategory
import com.example.data.NetworkUsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "GitHubUpdateChecker"
internal const val GITHUB_OWNER = "jkilerBR"
internal const val GITHUB_REPO = "G.E.M.E-"
internal const val GITHUB_REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
private const val LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
private const val LATEST_COMMIT_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/commits?per_page=1"
private const val HTTP_TIMEOUT_MS = 8_000

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(
        val currentVersion: String,
        val latestRefLabel: String,
        val summary: String,
        val repoUrl: String,
        val checkedAtMs: Long
    ) : AppUpdateUiState
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val title: String,
        val notes: String,
        val publishedDate: String,
        val downloadOrPageUrl: String,
        val isRelease: Boolean
    ) : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

data class GitHubCheckResult(
    val uiState: AppUpdateUiState,
    val latestCommitSha: String? = null
)

class GitHubUpdateChecker(
    private val networkTracker: NetworkUsageTracker? = null
) {

    suspend fun checkForUpdates(
        currentVersionName: String,
        lastSeenCommitSha: String?
    ): GitHubCheckResult = withContext(Dispatchers.IO) {
        try {
            val releaseResp = fetchGet(LATEST_RELEASE_API)
            when (releaseResp.code) {
                200 -> {
                    val state = parseLatestRelease(releaseResp.body, currentVersionName)
                    return@withContext GitHubCheckResult(uiState = state)
                }
                404 -> {
                    // No formal GitHub Release yet: fall back to checking the latest commit pushed to the repo.
                    val commitResp = fetchGet(LATEST_COMMIT_API)
                    return@withContext when (commitResp.code) {
                        200 -> parseLatestCommit(commitResp.body, currentVersionName, lastSeenCommitSha)
                        403 -> GitHubCheckResult(
                            AppUpdateUiState.Error("Limite temporário da API do GitHub atingido. Tente novamente em alguns minutos.")
                        )
                        404 -> GitHubCheckResult(
                            AppUpdateUiState.Error("Repositório GitHub não encontrado ou privado ($GITHUB_OWNER/$GITHUB_REPO).")
                        )
                        else -> GitHubCheckResult(
                            AppUpdateUiState.Error("Falha ao verificar commits no GitHub (HTTP ${commitResp.code}).")
                        )
                    }
                }
                403 -> return@withContext GitHubCheckResult(
                    AppUpdateUiState.Error("Limite temporário da API do GitHub atingido. Tente novamente em alguns minutos.")
                )
                else -> return@withContext GitHubCheckResult(
                    AppUpdateUiState.Error("Falha ao verificar atualizações no GitHub (HTTP ${releaseResp.code}).")
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "GitHub update check failed", e)
            val raw = e.localizedMessage.orEmpty().lowercase()
            val msg = if ("unable to resolve" in raw || "unknownhost" in raw || "connect" in raw || "timeout" in raw) {
                "Sem conexão com o GitHub no momento. Verifique sua internet e tente novamente."
            } else {
                "Não foi possível consultar atualizações no GitHub agora."
            }
            GitHubCheckResult(AppUpdateUiState.Error(msg))
        }
    }

    private data class HttpResult(val code: Int, val body: String)

    private fun fetchGet(urlString: String): HttpResult {
        val startedNs = System.nanoTime()
        val sentBytes = NetworkUsageTracker.urlRequestBytes(urlString, method = "GET")
        var receivedBytes = 0L
        var succeeded = false
        val label = if (urlString.contains("/releases/")) "GitHub (release)" else "GitHub (commits)"
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = HTTP_TIMEOUT_MS
            readTimeout = HTTP_TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "IA-das-Trevas-Android")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            receivedBytes = NetworkUsageTracker.utf8Size(body)
            succeeded = code in 200..299
            HttpResult(code, body)
        } finally {
            conn.disconnect()
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            networkTracker?.record(
                category = NetworkUsageCategory.UPDATES,
                label = label,
                bytesSent = sentBytes,
                bytesReceived = receivedBytes,
                durationMs = elapsedMs,
                succeeded = succeeded,
                isEstimatedPayload = false
            )
        }
    }

    companion object {
        internal fun parseLatestRelease(jsonBody: String, currentVersion: String): AppUpdateUiState {
            val obj = JSONObject(jsonBody)
            val tagName = obj.optString("tag_name").trim().ifBlank { "release" }
            val name = obj.optString("name").trim().ifBlank { tagName }
            val body = obj.optString("body").trim().take(280)
                .ifBlank { "Nova versão publicada no repositório oficial do ASSISTENTE." }
            val publishedAt = obj.optString("published_at").take(10)
            val htmlUrl = obj.optString("html_url").trim()
            val safePageUrl = htmlUrl.takeIf { isSafeGitHubUrl(it) } ?: GITHUB_REPO_URL

            val assets = obj.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name").lowercase()
                    val downloadUrl = asset.optString("browser_download_url").trim()
                    if (assetName.endsWith(".apk") && isSafeGitHubUrl(downloadUrl)) {
                        apkUrl = downloadUrl
                        break
                    }
                }
            }

            return if (isVersionNewer(tagName, currentVersion)) {
                AppUpdateUiState.UpdateAvailable(
                    currentVersion = currentVersion,
                    latestVersion = tagName,
                    title = name,
                    notes = body,
                    publishedDate = publishedAt,
                    downloadOrPageUrl = apkUrl ?: safePageUrl,
                    isRelease = true
                )
            } else {
                AppUpdateUiState.UpToDate(
                    currentVersion = currentVersion,
                    latestRefLabel = tagName,
                    summary = "Você já está na versão mais recente publicada no GitHub.",
                    repoUrl = safePageUrl,
                    checkedAtMs = System.currentTimeMillis()
                )
            }
        }

        internal fun parseLatestCommit(
            jsonBody: String,
            currentVersion: String,
            lastSeenCommitSha: String?
        ): GitHubCheckResult {
            val arr = JSONArray(jsonBody)
            if (arr.length() == 0) {
                return GitHubCheckResult(
                    AppUpdateUiState.UpToDate(
                        currentVersion = currentVersion,
                        latestRefLabel = "v$currentVersion",
                        summary = "Nenhum commit recente encontrado no repositório.",
                        repoUrl = GITHUB_REPO_URL,
                        checkedAtMs = System.currentTimeMillis()
                    )
                )
            }
            val latest = arr.getJSONObject(0)
            val sha = latest.optString("sha").trim()
            val shortSha = sha.take(7).ifBlank { "latest" }
            val commitObj = latest.optJSONObject("commit")
            val message = commitObj?.optString("message").orEmpty().lineSequence().firstOrNull().orEmpty().trim()
                .ifBlank { "Alterações enviadas ao repositório." }
            val date = commitObj?.optJSONObject("committer")?.optString("date").orEmpty().take(10)
            val htmlUrl = latest.optString("html_url").trim()
            val safeUrl = htmlUrl.takeIf { isSafeGitHubUrl(it) } ?: GITHUB_REPO_URL

            val isNewCommit = sha.isNotBlank() && sha != lastSeenCommitSha
            return if (isNewCommit && !lastSeenCommitSha.isNullOrBlank()) {
                GitHubCheckResult(
                    uiState = AppUpdateUiState.UpdateAvailable(
                        currentVersion = currentVersion,
                        latestVersion = "commit $shortSha",
                        title = "Novos arquivos no GitHub",
                        notes = message.take(220),
                        publishedDate = date,
                        downloadOrPageUrl = safeUrl,
                        isRelease = false
                    ),
                    latestCommitSha = sha
                )
            } else {
                GitHubCheckResult(
                    uiState = AppUpdateUiState.UpToDate(
                        currentVersion = currentVersion,
                        latestRefLabel = "commit $shortSha",
                        summary = if (date.isNotBlank()) {
                            "Último envio em $date: $message"
                        } else {
                            message
                        },
                        repoUrl = safeUrl,
                        checkedAtMs = System.currentTimeMillis()
                    ),
                    latestCommitSha = sha.ifBlank { null }
                )
            }
        }

        internal fun isVersionNewer(remoteTag: String, currentVersion: String): Boolean {
            val remoteParts = extractVersionParts(remoteTag)
            val currentParts = extractVersionParts(currentVersion)
            if (remoteParts.isEmpty() || currentParts.isEmpty()) return false
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private fun extractVersionParts(raw: String): List<Int> {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            val core = cleaned.substringBefore("-").substringBefore("+")
            return core.split(".").mapNotNull { it.trim().toIntOrNull() }
        }

        internal fun isSafeGitHubUrl(raw: String): Boolean {
            if (!raw.startsWith("https://github.com/")) return false
            return runCatching {
                val uri = URL(raw)
                uri.protocol.equals("https", ignoreCase = true) &&
                    uri.host.equals("github.com", ignoreCase = true) &&
                    uri.path.startsWith("/$GITHUB_OWNER/$GITHUB_REPO", ignoreCase = true)
            }.getOrDefault(false)
        }
    }
}
