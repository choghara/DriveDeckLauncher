package com.drivedeck.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class AssistantActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val authIo = Executors.newSingleThreadExecutor()
    private val preferences by lazy { getSharedPreferences("repo_assistant", MODE_PRIVATE) }
    private val history = mutableListOf<Pair<String, String>>()
    private var githubToken: String? = null
    private var branches = emptyList<Branch>()
    private var pendingChanges: JSONArray? = null
    private var pendingBaseSha: String? = null
    private lateinit var serverInput: EditText
    private lateinit var ownerInput: EditText
    private lateinit var repoInput: EditText
    private lateinit var clientIdInput: EditText
    private lateinit var branchSpinner: Spinner
    private lateinit var messages: LinearLayout
    private lateinit var messageInput: EditText
    private lateinit var sendButton: Button
    private lateinit var branchAdapter: ArrayAdapter<String>

    private data class Branch(val name: String, val sha: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(9, 13, 20)
        window.navigationBarColor = Color.rgb(9, 13, 20)
        buildScreen()
    }

    override fun onDestroy() {
        io.shutdownNow()
        authIo.shutdownNow()
        super.onDestroy()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setBackgroundColor(Color.rgb(10, 16, 26))
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("REPOSITORY ASSISTANT", 18f, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(button("HOME") { finish() })
        root.addView(header)

        val settings = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        serverInput = input("Backend HTTPS URL", preferences.getString("server", "") ?: "")
        ownerInput = input("GitHub owner", preferences.getString("owner", "choghara") ?: "choghara")
        repoInput = input("Repository", preferences.getString("repo", "DriveDeckLauncher") ?: "DriveDeckLauncher")
        clientIdInput = input("GitHub OAuth client ID", preferences.getString("client_id", "") ?: "")
        settings.addView(serverInput, weight(1f))
        settings.addView(ownerInput, weight(.68f))
        settings.addView(repoInput, weight(.9f))
        settings.addView(clientIdInput, weight(1.1f))
        root.addView(settings, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(7) })

        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        controls.addView(button("SAVE SETTINGS") { saveSettings() })
        controls.addView(button("CONNECT GITHUB") { startDeviceLogin() }, LinearLayout.LayoutParams(-2, dp(36)).apply { marginStart = dp(6) })
        branchSpinner = Spinner(this).apply {
            setBackgroundColor(Color.rgb(38, 65, 88))
        }
        branchAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, mutableListOf("Sign in to load branches"))
        branchAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        branchSpinner.adapter = branchAdapter
        controls.addView(branchSpinner, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(8) })
        controls.addView(button("REFRESH") { loadBranches() }, LinearLayout.LayoutParams(-2, dp(36)).apply { marginStart = dp(6) })
        root.addView(controls, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(5) })

        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(messages)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(7) })

        val composer = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        messageInput = input("Ask about the repository or request a code change", "")
        messageInput.minLines = 1
        messageInput.maxLines = 3
        composer.addView(messageInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        sendButton = button("SEND") { sendMessage() }
        composer.addView(sendButton, LinearLayout.LayoutParams(dp(90), dp(44)).apply { marginStart = dp(8) })
        root.addView(composer, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(7) })
        setContentView(root)
        appendMessage("assistant", "Connect GitHub, select a branch, then ask a question or request a code change. Proposed edits are not committed until you approve them.")
    }

    private fun saveSettings() {
        val base = secureBackendUrl(serverInput.text.toString())
        if (base == null) {
            toast("Use the backend's HTTPS URL")
            return
        }
        preferences.edit()
            .putString("server", base)
            .putString("owner", ownerInput.text.toString().trim())
            .putString("repo", repoInput.text.toString().trim())
            .putString("client_id", clientIdInput.text.toString().trim())
            .apply()
        toast("Settings saved")
    }

    private fun startDeviceLogin() {
        saveSettings()
        val clientId = clientIdInput.text.toString().trim()
        if (clientId.isEmpty()) {
            toast("Enter your GitHub OAuth client ID")
            return
        }
        setBusy(true)
        authIo.execute {
            try {
                val data = "client_id=${formEncode(clientId)}&scope=repo"
                val device = request("https://github.com/login/device/code", "POST", data, null, true)
                val code = device.getString("user_code")
                val deviceCode = device.getString("device_code")
                val verifyUrl = device.optString("verification_uri", "https://github.com/login/device")
                val interval = device.optLong("interval", 5).coerceAtLeast(5)
                val expiresAt = System.currentTimeMillis() + device.optLong("expires_in", 900) * 1000
                runOnUiThread {
                    AlertDialog.Builder(this)
                        .setTitle("Authorize DriveDeck")
                        .setMessage("Visit $verifyUrl and enter this one-time code:\n\n$code\n\nThis grants repository access requested by your GitHub OAuth app.")
                        .setNegativeButton("Use another device", null)
                        .setPositiveButton("Open GitHub") { _, _ ->
                            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(verifyUrl))) }
                            catch (_: Exception) { toast("Open $verifyUrl on another device") }
                        }
                        .show()
                }
                var waitSeconds = interval
                while (System.currentTimeMillis() < expiresAt && !Thread.currentThread().isInterrupted) {
                    Thread.sleep(waitSeconds * 1000)
                    val tokenResponse = request(
                        "https://github.com/login/oauth/access_token",
                        "POST",
                        "client_id=${formEncode(clientId)}&device_code=${formEncode(deviceCode)}&grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Adevice_code",
                        null,
                        true
                    )
                    when (tokenResponse.optString("error")) {
                        "authorization_pending" -> Unit
                        "slow_down" -> waitSeconds += 5
                        "expired_token", "access_denied" -> throw IOException(tokenResponse.optString("error_description", "GitHub authorization was not completed."))
                        else -> {
                            val acquired = tokenResponse.optString("access_token")
                            if (acquired.isNotEmpty()) {
                                githubToken = acquired
                                runOnUiThread {
                                    setBusy(false)
                                    toast("GitHub connected")
                                    loadBranches()
                                }
                                return@execute
                            }
                            throw IOException(tokenResponse.optString("error_description", "GitHub sign-in failed."))
                        }
                    }
                }
                throw IOException("GitHub authorization timed out.")
            } catch (error: Exception) {
                runOnUiThread {
                    setBusy(false)
                    toast(error.message ?: "GitHub sign-in failed")
                }
            }
        }
    }

    private fun loadBranches() {
        val token = githubToken
        if (token == null) {
            toast("Connect GitHub first")
            return
        }
        saveSettings()
        setBusy(true)
        io.execute {
            try {
                val query = "?owner=${formEncode(ownerInput.text.toString().trim())}&repo=${formEncode(repoInput.text.toString().trim())}"
                val result = apiRequest("GET", "/api/branches$query", null, token)
                val list = result.getJSONArray("branches")
                val loaded = (0 until list.length()).map { index ->
                    val item = list.getJSONObject(index)
                    Branch(item.getString("name"), item.getString("sha"))
                }
                runOnUiThread {
                    branches = loaded
                    branchAdapter.clear()
                    branchAdapter.addAll(loaded.map { it.name })
                    branchAdapter.notifyDataSetChanged()
                    branchSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                            pendingChanges = null
                        }
                        override fun onNothingSelected(parent: AdapterView<*>?) {}
                    }
                    setBusy(false)
                    if (loaded.isEmpty()) toast("No branches found")
                }
            } catch (error: Exception) {
                runOnUiThread { setBusy(false); toast(error.message ?: "Could not load branches") }
            }
        }
    }

    private fun sendMessage() {
        val token = githubToken
        val branch = selectedBranch()
        val question = messageInput.text.toString().trim()
        if (token == null) { toast("Connect GitHub first"); return }
        if (branch == null) { toast("Select a repository branch"); return }
        if (question.isEmpty()) return
        val requestHistory = history.takeLast(8)
        history.add("user" to question)
        appendMessage("you", question)
        messageInput.setText("")
        setBusy(true)
        io.execute {
            try {
                val body = repositoryRequest(branch).apply {
                    put("question", question)
                    put("history", JSONArray().apply {
                        requestHistory.forEach { (role, content) ->
                            put(JSONObject().put("role", role).put("content", content))
                        }
                    })
                }
                val result = apiRequest("POST", "/api/chat", body, token)
                val answer = result.getString("answer")
                val changes = result.getJSONArray("changes")
                runOnUiThread {
                    history.add("assistant" to answer)
                    appendMessage("assistant", answer)
                    if (changes.length() > 0) showProposal(changes, result.getString("baseSha"), branch)
                    setBusy(false)
                }
            } catch (error: Exception) {
                runOnUiThread { setBusy(false); appendMessage("error", error.message ?: "Assistant request failed") }
            }
        }
    }

    private fun showProposal(changes: JSONArray, baseSha: String, branch: Branch) {
        pendingChanges = changes
        pendingBaseSha = baseSha
        val paths = (0 until changes.length()).joinToString("\n") { changes.getJSONObject(it).getString("path") }
        val proposal = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(Color.rgb(29, 48, 65))
        }
        proposal.addView(label("PROPOSED FILES\n$paths", 13f, Color.WHITE))
        proposal.addView(button("REVIEW AND COMMIT TO ${branch.name}") {
            val review = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
            }
            for (index in 0 until changes.length()) {
                val item = changes.getJSONObject(index)
                review.addView(label("FILE: ${item.getString("path")}", 14f, Color.rgb(126, 190, 255)))
                review.addView(label(item.getString("content"), 11f, Color.WHITE),
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5); bottomMargin = dp(14) })
            }
            val reviewScroll = ScrollView(this).apply { addView(review) }
            AlertDialog.Builder(this)
                .setTitle("Review complete file contents")
                .setView(reviewScroll)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Approve and commit") { _, _ ->
                    AlertDialog.Builder(this)
                        .setTitle("Commit to ${branch.name}?")
                        .setMessage("This will create one commit with ${changes.length()} approved file change(s).")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Commit") { _, _ -> applyChanges(branch) }
                        .show()
                }
                .show()
        }, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(7) })
        messages.addView(proposal)
    }

    private fun applyChanges(branch: Branch) {
        val token = githubToken ?: return
        val changes = pendingChanges ?: return
        val baseSha = pendingBaseSha ?: return
        val body = repositoryRequest(branch).apply {
            put("baseSha", baseSha)
            put("changes", changes)
        }
        setBusy(true)
        io.execute {
            try {
                val result = apiRequest("POST", "/api/apply", body, token)
                runOnUiThread {
                    appendMessage("assistant", "Committed approved changes: ${result.optString("url")}")
                    pendingChanges = null
                    setBusy(false)
                    loadBranches()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    setBusy(false)
                    appendMessage("error", error.message ?: "Could not apply changes")
                }
            }
        }
    }

    private fun repositoryRequest(branch: Branch) = JSONObject()
        .put("owner", ownerInput.text.toString().trim())
        .put("repo", repoInput.text.toString().trim())
        .put("branch", branch.name)
        .put("baseSha", branch.sha)

    private fun selectedBranch(): Branch? =
        branches.getOrNull(branchSpinner.selectedItemPosition)

    private fun apiRequest(method: String, path: String, body: JSONObject?, token: String): JSONObject {
        val base = secureBackendUrl(preferences.getString("server", "") ?: "")
            ?: throw IOException("Configure an HTTPS backend URL and save settings.")
        return request("$base$path", method, body?.toString(), token, false)
    }

    private fun request(url: String, method: String, body: String?, token: String?, oauthForm: Boolean): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 90_000
            connection.setRequestProperty("Accept", "application/json")
            if (oauthForm) connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            else if (body != null) connection.setRequestProperty("Content-Type", "application/json")
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            val json = JSONObject(response)
            if (oauthForm && json.has("error")) return json
            if (status !in 200..299) throw IOException(json.optString("error", json.optString("error_description", "Request failed ($status)")))
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun appendMessage(role: String, text: String) {
        val color = when (role) {
            "you" -> Color.rgb(126, 190, 255)
            "error" -> Color.rgb(255, 160, 140)
            else -> Color.WHITE
        }
        val view = TextView(this).apply {
            this.text = "${role.uppercase()}: $text"
            textSize = 13f
            setTextColor(color)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        messages.addView(view)
    }

    private fun input(hintText: String, value: String) = EditText(this).apply {
        hint = hintText
        setText(value)
        textSize = 12f
        singleLine = true
        setTextColor(Color.WHITE)
        setHintTextColor(Color.rgb(160, 177, 198))
        setPadding(dp(8), 0, dp(8), 0)
        setBackgroundColor(Color.rgb(29, 48, 65))
    }

    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        textSize = 10f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(38, 65, 88))
        setOnClickListener { action() }
    }

    private fun label(text: String, size: Float, color: Int) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
    }

    private fun weight(value: Float) = LinearLayout.LayoutParams(0, -1, value).apply { marginEnd = dp(5) }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun formEncode(value: String): String = URLEncoder.encode(value, "UTF-8")
    private fun secureBackendUrl(value: String): String? {
        val base = value.trim().trimEnd('/')
        val uri = try { URI(base) } catch (_: Exception) { return null }
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() ||
            uri.userInfo != null || uri.query != null || uri.fragment != null) return null
        return base
    }
    private fun setBusy(busy: Boolean) { if (::sendButton.isInitialized) sendButton.isEnabled = !busy }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
