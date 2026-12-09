package com.bijoy.glorypro

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.URI
import java.util.concurrent.TimeUnit

private val Silver = Color(0xFFD7DEE8)
private val Gold = Color(0xFFD6B56D)
private val Ink = Color(0xFF080B10)
private val Panel = Color(0xFF151B24)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BijoyApp() }
    }
}

private object Api {
    private val cookieManager = CookieManager(null, CookiePolicy.ACCEPT_ALL)
    private val client = OkHttpClient.Builder()
        .cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val uri = URI(url.toString())
                val saved = cookies.map {
                    HttpCookie(it.name, it.value).apply {
                        path = it.path
                        isHttpOnly = it.httpOnly
                        secure = it.secure
                        maxAge = it.expiresAt / 1000L - System.currentTimeMillis() / 1000L
                    }
                }
                cookieManager.cookieStore.removeAll()
                saved.forEach { cookieManager.cookieStore.add(uri, it) }
            }
            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val uri = URI(url.toString())
                return (cookieManager.cookieStore.get(uri) ?: emptyList()).mapNotNull { c ->
                    try { Cookie.Builder().name(c.name).value(c.value).path(c.path ?: "/")
                        .apply { if (c.secure) secure() }.build() } catch (_: Exception) { null }
                }
            }
        })
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun post(path: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(BuildConfig.API_BASE_URL.trimEnd('/') + path)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(request).execute().use { JSONObject(it.body?.string().orEmpty()) }
    }

    suspend fun get(path: String): JSONObject = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(BuildConfig.API_BASE_URL.trimEnd('/') + path).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Server returned ${response.code}")
            JSONObject(response.body?.string().orEmpty())
        }
    }

    suspend fun fetchUpdateManifest(): JSONObject = withContext(Dispatchers.IO) {
        val url = BuildConfig.UPDATE_JSON_URL.trim()
        require(url.startsWith("https://")) { "Update manifest URL is not configured" }
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Update check failed (${response.code})")
            JSONObject(response.body?.string().orEmpty())
        }
    }

    suspend fun downloadVerifiedApk(context: android.content.Context, apkUrl: String, expectedSha256: String): File = withContext(Dispatchers.IO) {
        require(apkUrl.startsWith("https://")) { "APK URL must use HTTPS" }
        require(expectedSha256.matches(Regex("(?i)^[a-f0-9]{64}$"))) { "Invalid SHA-256 in update manifest" }
        val request = Request.Builder().url(apkUrl).get().build()
        val target = File(context.cacheDir, "bijoy-glory-pro-update.apk")
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("APK download failed (${response.code})")
            val body = response.body ?: error("Empty APK response")
            if (body.contentLength() > 150L * 1024L * 1024L) error("APK is too large")
            body.byteStream().use { input -> FileOutputStream(target).use { output -> input.copyTo(output) } }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(target.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (!digest.equals(expectedSha256, ignoreCase = true)) {
            target.delete()
            error("APK verification failed. Update file was rejected.")
        }
        target
    }
}

@Suppress("DEPRECATION")
private fun installedVersionCode(activity: ComponentActivity): Int {
    val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
    return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
}

private fun openApkInstaller(activity: ComponentActivity, apk: File) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
        val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${activity.packageName}"))
        activity.startActivity(settings)
        return
    }
    val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", apk)
    val install = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    activity.startActivity(install)
}

@Composable
private fun BijoyApp() {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loggedIn by remember { mutableStateOf(false) }
    var registerMode by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Sign in to your BIJOY account") }
    var credits by remember { mutableIntStateOf(0) }
    var admin by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf("App is up to date") }
    var updateBusy by remember { mutableStateOf(false) }
    var pendingUpdate by remember { mutableStateOf<JSONObject?>(null) }
    val activity = androidx.compose.ui.platform.LocalContext.current as ComponentActivity
    val scope = rememberCoroutineScope()

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Silver, secondary = Gold, background = Ink, surface = Panel,
        onPrimary = Ink, onBackground = Silver, onSurface = Silver
    )) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF202936), Ink)))) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Top),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bijoy_logo_banner),
                    contentDescription = "BIJOY GLORY PRO official logo",
                    modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 220.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(Modifier.height(18.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (!loggedIn) {
                            Text(if (registerMode) "CREATE ACCOUNT" else "WELCOME BACK", color = Silver,
                                fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            OutlinedTextField(username, { username = it }, label = { Text("Username") },
                                singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(password, { password = it }, label = { Text("Password") },
                                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth())
                            Text(message, color = Gold, fontSize = 13.sp)
                            Button(onClick = {
                                if (username.isBlank() || password.isBlank()) { message = "Enter username and password"; return@Button }
                                busy = true
                                scope.launch {
                                    try {
                                        val result = Api.post(if (registerMode) "/api/auth/register" else "/api/auth/login",
                                            JSONObject().put("username", username).put("password", password))
                                        if (result.optBoolean("ok")) {
                                            if (registerMode) {
                                                registerMode = false
                                                message = "Account created. Sign in now."
                                            } else {
                                                val me = Api.get("/api/auth/me")
                                                loggedIn = me.optBoolean("ok")
                                                credits = me.optInt("credits")
                                                admin = me.optBoolean("is_admin")
                                                message = if (loggedIn) "Signed in successfully" else "Could not load account"
                                            }
                                        } else message = result.optString("error", "Request failed")
                                    } catch (e: Exception) { message = "Connection error: ${e.message ?: "Please retry"}" }
                                    busy = false
                                }
                            }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text(if (busy) "PLEASE WAIT..." else if (registerMode) "REGISTER" else "SIGN IN")
                            }
                            TextButton(onClick = { registerMode = !registerMode; message = " " }) {
                                Text(if (registerMode) "Already have an account? Sign in" else "Create a new account")
                            }
                        } else {
                            Text("DASHBOARD", color = Silver, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text("Welcome, $username", color = Gold)
                            HorizontalDivider(color = Color(0xFF394454))
                            Text("CREDITS", color = Silver, fontSize = 12.sp)
                            Text("$credits", color = Gold, fontSize = 38.sp, fontWeight = FontWeight.Black)
                            Text(if (admin) "Administrator account" else "Standard account", color = Silver)
                            Text("Your account is connected to BIJOY GLORY PRO services.", color = Silver)
                            Text("Game automation controls are not included in this starter app.", color = Color.LightGray, fontSize = 12.sp)
                            Button(onClick = {
                                busy = true
                                scope.launch {
                                    try { Api.post("/api/auth/logout", JSONObject()); loggedIn = false; password = ""; message = "Signed out" }
                                    catch (_: Exception) { message = "Sign out request failed" }
                                    busy = false
                                }
                            }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Logout, contentDescription = null)
                                Spacer(Modifier.width(8.dp)); Text("SIGN OUT")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                OutlinedButton(onClick = {
                    if (updateBusy) return@OutlinedButton
                    updateBusy = true
                    updateMessage = "Checking for updates..."
                    scope.launch {
                        try {
                            val manifest = Api.fetchUpdateManifest()
                            val latestCode = manifest.getInt("versionCode")
                            val currentCode = installedVersionCode(activity)
                            if (latestCode <= currentCode) {
                                updateMessage = "You are using the latest version."
                            } else {
                                pendingUpdate = manifest
                                updateMessage = "Update ${manifest.optString("versionName", "available")} is ready. Tap INSTALL UPDATE."
                            }
                        } catch (e: Exception) {
                            updateMessage = e.message ?: "Could not check updates"
                        }
                        updateBusy = false
                    }
                }, enabled = !updateBusy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (updateBusy) "CHECKING..." else "CHECK FOR APP UPDATE")
                }
                pendingUpdate?.let { manifest ->
                    Text(manifest.optString("releaseNotes", "New version available"), color = Silver, fontSize = 12.sp)
                    Button(onClick = {
                        if (updateBusy) return@Button
                        updateBusy = true
                        updateMessage = "Downloading and verifying update..."
                        scope.launch {
                            try {
                                val apk = Api.downloadVerifiedApk(activity,
                                    manifest.getString("apkUrl"), manifest.getString("sha256"))
                                updateMessage = "Verified. Opening Android installer..."
                                openApkInstaller(activity, apk)
                                updateMessage = "If Android opened install permission settings, allow this app, return here, then tap INSTALL UPDATE again."
                            } catch (e: Exception) {
                                updateMessage = e.message ?: "Update failed"
                            }
                            updateBusy = false
                        }
                    }, enabled = !updateBusy, modifier = Modifier.fillMaxWidth()) {
                        Text(if (updateBusy) "PLEASE WAIT..." else "INSTALL UPDATE")
                    }
                }
                Text(updateMessage, color = Gold, fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                Text("NATIVE ANDROID • SECURE API CONNECTION", color = Color(0xFF8D99A8), fontSize = 10.sp, letterSpacing = 1.sp)
            }
        }
    }
}
