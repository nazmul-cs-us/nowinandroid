package com.starception.submission.family

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import org.jivesoftware.smack.ConnectionListener
import org.jivesoftware.smack.XMPPConnection
import org.jivesoftware.smack.packet.IQ
import org.jivesoftware.smack.packet.Message
import org.jivesoftware.smack.packet.XmlEnvironment
import org.jivesoftware.smack.provider.IQProvider
import org.jivesoftware.smack.provider.ProviderManager
import org.jivesoftware.smack.tcp.XMPPTCPConnection
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration
import org.jivesoftware.smack.xml.XmlPullParser
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HttpsURLConnection

internal val FAMILY_DOMAIN = FamilyEndpoint().domain
internal const val FAMILY_NS = "urn:starception:family:1"

data class FamilyWebPairing(val code: String, val url: String, val expires: Long)
data class FamilyMember(val jid: String, val status: String, val presence: String = "unknown", val lastSeenAt: Long = 0)
data class FamilyCall(
    val id: String, val caller: String, val callee: String, val kind: String,
    val stage: String, val version: Long, val expires: Long, val selected: Boolean,
) { fun peer(me: String) = if (caller == me) callee else caller }
data class FamilyUiState(
    val me: String = "", val connected: Boolean = false, val busy: Boolean = false, val reconnecting: Boolean = false,
    val serviceReady: Boolean = false,
    val webPairing: FamilyWebPairing? = null,
    val callError: String? = null, val pushRegistrationError: String? = null,
    val members: List<FamilyMember> = emptyList(), val call: FamilyCall? = null,
    val error: String? = null, val muted: Boolean = false, val camera: Boolean = true, val faceBlur: Boolean = true,
    val speaker: Boolean = false, val mediaConnected: Boolean = false,
    val connectionRoute: String = "unknown",
    val connectedAtElapsed: Long? = null,
    val conversations: List<FamilyConversation> = emptyList(), val notifications: List<FamilyNotice> = emptyList(),
    val unreadCount: Int = 0, val chatPeer: String? = null, val messages: List<FamilyChatMessage> = emptyList(),
    val chatLoading: Boolean = false, val chatSending: Boolean = false, val nextBefore: Long = 0,
    val chatDraft: String = "", val chatError: String? = null,

)

private class FamilyIq(val body: String) : IQ("family", FAMILY_NS) {
    init { type = Type.set }
    override fun getIQChildElementBuilder(xml: IQChildElementXmlStringBuilder): IQChildElementXmlStringBuilder {
        xml.rightAngleBracket(); xml.escape(body); return xml
    }
}
private class FamilyIqProvider : IQProvider<FamilyIq>() {
    override fun parse(parser: XmlPullParser, initialDepth: Int, xmlEnvironment: XmlEnvironment): FamilyIq =
        FamilyIq(parser.nextText())
}

/** One process-level socket and media owner; screens never own the connection. */
@Singleton
class FamilyClient @Inject constructor(@ApplicationContext private val context: Context) {
    internal val credentials = FamilyCredentials(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow(FamilyUiState())
    val state = mutable.asStateFlow()
    private var connection: XMPPTCPConnection? = null
    private var generation = 0
    private var rtcCallId: String? = null
    private val callReducer = FamilyCallReducer()
    private val presenceCache = FamilyPresenceCache()
    private val restorePolicy = FamilySessionRestorePolicy()
    private var restoreJob: Job? = null
    private var restoreEpoch = 0
    private var foreground = false
    private var activityVersion = 0L
    private val terminal = LinkedHashSet<String>()
    private val queuedSignals = mutableListOf<Pair<String, JSONObject>>()
    private var ringingJob: Job? = null
    private var heartbeat: Job? = null
    private var chatGeneration = 0
    private var receiptVersion = 0
    private var deliverySync: Job? = null
    private var inboxVersion = 0L
    private var retryMessage: Pair<String, String>? = null
    private val visibleActivities = mutableSetOf<android.app.Activity>()
    internal val hasForegroundActivity: Boolean get() = visibleActivities.isNotEmpty()
    init {
        android.util.Log.w("FamilyCalls", "Diagnostics v2 loaded; startup tracing enabled; package=${context.packageName}")
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) { activityChanged(true) }
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) { activityChanged(false) }
        })
        // A fresh default route also probes a socket that may have become half-open
        // during Wi-Fi/mobile handoff. Reconnect only if the authenticated probe fails.
        runCatching {
            context.getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) { scope.launch {
                    if (!foreground) return@launch
                    if (!mutable.value.connected) restoreSavedSession()
                    else {
                        val token = generation
                        try { apply(request("snapshot")) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { if (token == generation && mutable.value.connected) lost(token) }
                    }
                } }
            })
        }
        (context.applicationContext as android.app.Application).registerActivityLifecycleCallbacks(
            object : android.app.Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: android.app.Activity) { visibleActivities.add(activity) }
                override fun onActivityStopped(activity: android.app.Activity) {
                    // An activity (notably the splash) may have started before this
                    // singleton existed. Its stop must not hide the new activity.
                    visibleActivities.remove(activity)
                    // Telecom and the call foreground service now own background calls.
                }
                override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) = Unit
                override fun onActivityResumed(a: android.app.Activity) = Unit
                override fun onActivityPaused(a: android.app.Activity) = Unit
                override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) = Unit
                override fun onActivityDestroyed(a: android.app.Activity) { visibleActivities.remove(a) }
            })
    }
    private fun activityChanged(active: Boolean) {
        val changed = foreground != active
        foreground = active
        if (changed) activityVersion++
        if (active) restoreSavedSession() else restoreJob?.cancel()
        if (changed && mutable.value.connected) scope.launch {
            val token = generation
            if (!active) runCatching { request("presence") }
            else try { apply(request("snapshot")) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (token == generation && mutable.value.connected) lost(token) }
        }
    }
    internal fun restoreSavedSession() {
        if (restoreJob?.isActive == true || !foreground || !restorePolicy.canRestore(mutable.value.connected, mutable.value.busy)) return
        val epoch = restoreEpoch
        restoreJob = scope.launch {
            val saved = withContext(Dispatchers.IO) { credentials.load() }
            if (!foreground || epoch != restoreEpoch || !restorePolicy.canRestore(mutable.value.connected, mutable.value.busy)) return@launch
            if (saved == null) { mutable.value = mutable.value.copy(reconnecting = false); return@launch }
            mutable.value = mutable.value.copy(reconnecting = true)
            var attempt = 0
            while (isActive && foreground && epoch == restoreEpoch && restorePolicy.canRestore(mutable.value.connected, mutable.value.busy)) {
                if (attempt > 0) delay(restorePolicy.retryDelayMillis(attempt - 1))
                if (!foreground || epoch != restoreEpoch || !restorePolicy.canRestore(mutable.value.connected, mutable.value.busy)) return@launch
                login(saved.first, saved.second, restoring = true).join()
                attempt++
            }
        }
    }
    private var mediaInstance: AndroidFamilyMedia? = null
    val media: AndroidFamilyMedia get() = mediaInstance ?: createMedia().also { mediaInstance = it }
    private fun createMedia() = AndroidFamilyMedia(context, scope,
        signal = { payload -> mutable.value.call?.let { call ->
            scope.launch {
                if (mutable.value.call?.id != call.id) return@launch
                try { request("signal", "callId" to call.id, "payload" to payload) }
                catch (error: CancellationException) { throw error }
                catch (error: Exception) {
                    android.util.Log.w("FamilyCalls", familySignalFailureDiagnostic(payload, error))
                    if (mutable.value.call?.id == call.id) endWithError("Call signalling was interrupted.")
                }
            }
        } },
        connected = { connected -> mutable.value = mutable.value.copy(mediaConnected = connected,
            connectedAtElapsed = mutable.value.connectedAtElapsed ?: if (connected) android.os.SystemClock.elapsedRealtime() else null) },
        routeChanged = { route -> mutable.value = mutable.value.copy(connectionRoute = route) },
        failed = { message -> scope.launch { endWithError(message) } },
    )

    fun signUp(username: String, password: String, confirmation: String) = scope.launch {
        if (mutable.value.busy || mutable.value.connected) return@launch
        val policy = FamilyRegistrationPolicy()
        policy.validate(username, password, confirmation)?.let {
            mutable.value = mutable.value.copy(error = policy.message(it)); return@launch
        }
        val name = policy.username(username) ?: return@launch
        disconnect(clearSaved = false)
        val token = generation
        mutable.value = mutable.value.copy(busy = true, error = null)
        try {
            withContext(Dispatchers.IO) {
                val socket = XMPPTCPConnection(XMPPTCPConnectionConfiguration.builder()
                    .setXmppDomain(FAMILY_DOMAIN).setHost(FAMILY_DOMAIN).setPort(FamilyEndpoint().port)
                    .setSecurityMode(org.jivesoftware.smack.ConnectionConfiguration.SecurityMode.required)
                    .setHostnameVerifier(HttpsURLConnection.getDefaultHostnameVerifier()).build())
                try {
                    socket.replyTimeout = 15000
                    socket.connect()
                    check(socket.isSecureConnection) { "TLS required" }
                    org.jivesoftware.smackx.iqregister.AccountManager.getInstance(socket)
                        .createAccount(org.jxmpp.jid.parts.Localpart.from(name), password)
                } finally { runCatching { socket.disconnect() } }
            }
            if (token != generation) return@launch
            mutable.value = mutable.value.copy(busy = false)
            login("$name@$FAMILY_DOMAIN", password).join()
            if (generation == token + 1 && !mutable.value.connected) {
                mutable.value = mutable.value.copy(error = "Account created. Sign in with your new username and password. " + (mutable.value.error ?: ""))
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            android.util.Log.w("FamilyConnection", "Signup failed: ${e.javaClass.simpleName}")
            if (token == generation) {
                val code = (e as? org.jivesoftware.smack.XMPPException.XMPPErrorException)?.stanzaError?.condition?.toString() ?: "unknown"
                mutable.value = mutable.value.copy(busy = false, error = policy.message(code))
            }
        }
    }

    fun login(jidInput: String, password: String, restoring: Boolean = false) = scope.launch {
        if (mutable.value.busy) return@launch
        if (!restoring) { restoreEpoch++; restoreJob?.cancel(); restorePolicy.manualSignIn() }
        val jid = FamilyEndpoint().account(jidInput)
        if (jid == null || !jid.endsWith("@$FAMILY_DOMAIN") || password.isBlank()) {
            mutable.value = mutable.value.copy(error = "Enter your family account and password."); return@launch
        }
        val restoreToken = restoreEpoch
        val previous = mutable.value
        disconnect(clearSaved = false)
        val token = generation
        mutable.value = if (restoring) previous.copy(me = jid, connected = false, busy = true, reconnecting = true, serviceReady = false, call = null, error = null)
            else FamilyUiState(me = jid, busy = true)
        var attemptedSocket: XMPPTCPConnection? = null
        var signInPhase = "initialization"
        try {
            ProviderManager.addIQProvider("family", FAMILY_NS, FamilyIqProvider())
            val socket = withContext(Dispatchers.IO) {
                XMPPTCPConnection(XMPPTCPConnectionConfiguration.builder()
                    .setXmppDomain(FAMILY_DOMAIN).setHost(FAMILY_DOMAIN).setPort(FamilyEndpoint().port)
                    .setUsernameAndPassword(jid.substringBefore('@'), password)
                    .setResource("android-${credentials.deviceId}-${UUID.randomUUID().toString().take(8)}")
                    .setSecurityMode(org.jivesoftware.smack.ConnectionConfiguration.SecurityMode.required)
                    .setHostnameVerifier(HttpsURLConnection.getDefaultHostnameVerifier())
                    .build()).also { socket ->
                    attemptedSocket = socket
                    socket.replyTimeout = 15000
                    socket.addAsyncStanzaListener({ stanza ->
                        val message = stanza as? Message
                        if (message?.from?.toString() == FAMILY_DOMAIN) {
                            runCatching { JSONObject(message.body ?: "") }.getOrNull()?.let { body ->
                                scope.launch { if (token == generation) event(body) }
                            }
                        }
                    }, org.jivesoftware.smack.filter.StanzaTypeFilter.MESSAGE)
                    socket.addConnectionListener(object : ConnectionListener {
                        override fun connectionClosed() {
                            android.util.Log.w("FamilyCalls", "XMPP connection closed normally")
                            scope.launch { if (mutable.value.connected) lost(token) }
                        }
                        override fun connectionClosedOnError(e: Exception) {
                            android.util.Log.w("FamilyCalls", "XMPP connection closed: ${e.javaClass.simpleName}")
                            scope.launch { if (mutable.value.connected) lost(token) }
                        }
                    })
                    signInPhase = "connect"
                    socket.connect()
                    signInPhase = "authenticate"
                    socket.login()
                }
            }
            if (token != generation) { withContext(Dispatchers.IO) { socket.disconnect() }; return@launch }
            signInPhase = "local-session"
            connection = socket
            mutable.value = mutable.value.copy(connected = true, busy = false, reconnecting = false, error = null)
            if (!restoring) runCatching { credentials.save(jid, password) }.onFailure {
                mutable.value = mutable.value.copy(error = "Family is connected for now. This device could not save your sign-in for next time.")
            }
            registerPushToken()
            refresh()
            if (mutable.value.chatPeer != null) loadMessages()
            heartbeat = scope.launch {
                var failures = 0
                while (isActive) {
                    delay(20000)
                    try { apply(request("snapshot")); failures = 0 }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { if (++failures >= 2 && token == generation && foreground) { lost(token); return@launch } }
                }
            }
        } catch (e: Exception) {
            // Never log exception messages/stanzas: they can contain account or authentication data.
            val causes = generateSequence<Throwable>(e) { it.cause }.take(8).toList()
            val types = causes.joinToString(" > ") { it.javaClass.simpleName }
            android.util.Log.w("FamilyConnection", "Sign-in failed at $signInPhase: $types")
            if (token == generation) {
                val authError = causes.filterIsInstance<org.jivesoftware.smack.sasl.SASLErrorException>()
                    .firstOrNull()?.getSASLFailure()?.getSASLError()
                val temporaryAuthFailure = authError == org.jivesoftware.smack.sasl.SASLError.temporary_auth_failure
                if (authError != null && !temporaryAuthFailure) {
                    restorePolicy.authenticationRejected()
                }
                val errorMessage = if (temporaryAuthFailure) "Family sign-in is temporarily unavailable. Try again shortly."
                    else signInError(e)
                generation++
                mutable.value = mutable.value.copy(busy = false, connected = false,
                    serviceReady = false, reconnecting = restoring && restorePolicy.canRestore(false, false), error = errorMessage)
            }
            withContext(Dispatchers.IO) { runCatching { attemptedSocket?.disconnect() } }
            if (e is CancellationException) throw e
            if (restoring && restoreToken == restoreEpoch && foreground && restoreJob?.isActive != true) restoreSavedSession()
        }
    }

    fun disconnect(clearSaved: Boolean = true) {
        android.util.Log.i("FamilyCalls", "Session reset: clearSaved=$clearSaved; hadCall=${mutable.value.call != null}")
        if (clearSaved) { restoreEpoch++; restoreJob?.cancel(); restorePolicy.explicitSignOut(); credentials.clear() }
        generation++
        receiptVersion = 0; deliverySync?.cancel(); deliverySync = null
        readAcknowledgement?.cancel(); readAcknowledgement = null
        inboxVersion = 0L
        presenceCache.clear()
        heartbeat?.cancel(); heartbeat = null
        val oldCall = mutable.value.call
        val old = connection
        if (old != null) scope.launch(Dispatchers.IO) {
            if (clearSaved) runCatching {
                val iq = FamilyIq(JSONObject().put("v", 1).put("action", "unregister_device")
                    .put("deviceId", credentials.deviceId).toString())
                iq.to = org.jxmpp.jid.impl.JidCreate.domainBareFrom(FAMILY_DOMAIN)
                old.createStanzaCollectorAndSend(iq).nextResultOrThrow<FamilyIq>()
            }
            if (oldCall != null) runCatching {
                val iq = FamilyIq(JSONObject().put("v", 1).put("action", "end_call").put("callId", oldCall.id).toString())
                iq.to = org.jxmpp.jid.impl.JidCreate.domainBareFrom(FAMILY_DOMAIN)
                old.createStanzaCollectorAndSend(iq).nextResultOrThrow<FamilyIq>()
            }
            runCatching { old.disconnect() }
        }
        connection = null
        ringingJob?.cancel(); mediaInstance?.faceBlur(true); mediaInstance?.close(); rtcCallId = null; queuedSignals.clear(); terminal.clear(); callReducer.clear()
        mutable.value = FamilyUiState()
    }
    private fun lost(token: Int) {
        if (token != generation) return
        android.util.Log.w("FamilyCalls", "Session lost: hadCall=${mutable.value.call != null}")
        deliverySync?.cancel(); deliverySync = null
        generation++
        val failed = connection; connection = null
        scope.launch(Dispatchers.IO) { runCatching { failed?.disconnect() } }
        presenceCache.clear()
        heartbeat?.cancel(); heartbeat = null
        mediaInstance?.close(); rtcCallId = null; queuedSignals.clear(); ringingJob?.cancel()
        mutable.value = mutable.value.copy(connected = false, serviceReady = false, busy = false, call = null,
            connectedAtElapsed = null, webPairing = null,
            reconnecting = true, error = "Reconnecting to Family…")
        restoreSavedSession()
    }
    fun dismissError() { mutable.value = mutable.value.copy(error = null) }
    fun registerPushToken() {
        val session = generation
        fun unavailable() {
            if (session == generation && mutable.value.connected) {
                mutable.value = mutable.value.copy(pushRegistrationError =
                    "Background call registration is unavailable. Calls can still work while both apps are open.")
            }
        }
        // Firebase is optional. A missing/default-app configuration must never undo XMPP authentication.
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    if (session == generation && mutable.value.connected) scope.launch {
                        try {
                            registerDevice(token)
                            if (session == generation) mutable.value = mutable.value.copy(pushRegistrationError = null)
                        } catch (error: CancellationException) { throw error }
                        catch (_: Exception) { unavailable() }
                    }
                }
                .addOnFailureListener { scope.launch { unavailable() } }
        } catch (error: Exception) {
            android.util.Log.w("FamilyConnection", "Optional push setup unavailable: ${error.javaClass.simpleName}")
            unavailable()
        }
    }
    internal suspend fun registerDevice(token: String) {
        request("register_device", "deviceId" to credentials.deviceId, "platform" to "android",
            "token" to token, "environment" to "production")
    }
    internal suspend fun ensureSession(): Boolean {
        if (!mutable.value.connected) {
            val saved = credentials.load() ?: return false
            if (mutable.value.busy) {
                withTimeoutOrNull(16000) { state.first { !it.busy } }
            } else login(saved.first, saved.second).join()
        }
        return mutable.value.connected
    }
    internal suspend fun resumeForPush(callId: String): Boolean {
        if (!ensureSession()) return false
        return runCatching {
            apply(request("snapshot"))
            mutable.value.call?.let { it.id.equals(callId, ignoreCase = true) && it.callee == mutable.value.me && it.stage == "ringing" } == true
        }.getOrDefault(false)
    }
    fun requestWebHelper() = perform {
        val value = request("pair_web_helper", "deviceId" to credentials.deviceId).getJSONObject("webPairing")
        val uri = android.net.Uri.parse(value.getString("url"))
        check(uri.scheme == "https" && uri.host == FAMILY_DOMAIN && uri.path?.trimEnd('/') == "/family-helper")
        mutable.value = mutable.value.copy(webPairing = FamilyWebPairing(value.getString("code"), uri.toString(), value.getLong("expires")))
    }
    fun dismissWebHelper() { mutable.value = mutable.value.copy(webPairing = null) }
    fun openChat(peer: String) {
        if (!mutable.value.members.any { it.jid == peer && it.status == "accepted" }) return
        chatGeneration++; retryMessage = null
        mutable.value = mutable.value.copy(chatPeer = peer, messages = emptyList(), chatDraft = "", chatError = null, nextBefore = 0, chatLoading = false, chatSending = false)
        loadMessages()
    }
    fun closeChat() { chatGeneration++; retryMessage = null; mutable.value = mutable.value.copy(chatPeer = null, chatDraft = "", messages = emptyList(), chatError = null, chatLoading = false, chatSending = false) }
    fun chatDraft(text: String) { mutable.value = mutable.value.copy(chatDraft = text) }
    fun loadMessages(older: Boolean = false) = scope.launch {
        val peer = mutable.value.chatPeer ?: return@launch
        val chatToken = chatGeneration
        if (mutable.value.chatLoading) return@launch
        val before = if (older) mutable.value.nextBefore else 9007199254740991L
        if (before <= 0) return@launch
        mutable.value = mutable.value.copy(chatLoading = true, chatError = null)
        try {
            val reply = request("chat_history", "peer" to peer, "before" to before)
            if (mutable.value.chatPeer != peer || chatToken != chatGeneration) return@launch
            val rows = reply.getJSONArray("messages")
            val messages = (0 until rows.length()).map { FamilyChatMessage.parse(rows.getJSONObject(it)) }
            messages.mapNotNull { it.call?.kind }.distinct().forEach {
                android.util.Log.i("FamilyCalls", "Call history loaded: kind=$it")
            }
            mergeMessages(messages)
            receiptVersion = maxOf(receiptVersion, reply.optInt("receiptVersion"))
            syncDelivery()
            mutable.value = mutable.value.copy(nextBefore = reply.optLong("nextBefore"))
        } catch (e: Exception) { if (mutable.value.chatPeer == peer && chatToken == chatGeneration) mutable.value = mutable.value.copy(chatError = chatError(e)) }
        finally { if (mutable.value.chatPeer == peer && chatToken == chatGeneration) mutable.value = mutable.value.copy(chatLoading = false) }
    }
    fun sendMessage() = scope.launch {
        val start = mutable.value; val peer = start.chatPeer ?: return@launch
        val chatToken = chatGeneration
        if (start.chatSending) return@launch
        if (!FamilyChatPolicy().valid(start.chatDraft)) { mutable.value = start.copy(chatError = FamilyChatPolicy().error()); return@launch }
        val text = start.chatDraft
        val id = retryMessage?.takeIf { it.second == text }?.first ?: UUID.randomUUID().toString()
        retryMessage = id to text
        mutable.value = start.copy(chatSending = true, chatError = null)
        try {
            val result = request("send_message", "peer" to peer, "id" to id, "text" to text)
            if (mutable.value.chatPeer != peer || chatToken != chatGeneration) return@launch
            val message = FamilyChatMessage.parse(result.getJSONObject("message"))
            mergeMessages(listOf(message))
            mutable.value = mutable.value.copy(chatDraft = if (mutable.value.chatDraft == text) "" else mutable.value.chatDraft)
            retryMessage = null
        } catch (e: Exception) { if (mutable.value.chatPeer == peer && chatToken == chatGeneration) mutable.value = mutable.value.copy(chatError = chatError(e)) }
        finally { if (mutable.value.chatPeer == peer && chatToken == chatGeneration) mutable.value = mutable.value.copy(chatSending = false) }
    }
    private fun mergeMessages(rows: List<FamilyChatMessage>) {
        val current = mutable.value
        val peer = current.chatPeer ?: return
        val byId = current.messages.associateBy { it.id }.toMutableMap()
        rows.filter { setOf(it.from, it.to) == setOf(peer, current.me) }.forEach { row ->
            byId[row.id] = byId[row.id]?.mergeReceipt(row) ?: row
        }
        mutable.value = current.copy(messages = byId.values.sortedBy { it.sequence })
    }
    // Durable recipient acknowledgements, including messages received while offline.
    private fun syncDelivery() {
        if (receiptVersion < 1 || !mutable.value.connected || deliverySync?.isActive == true) return
        val token = generation
        deliverySync = scope.launch {
            try {
                do {
                    val reply = request("pending_messages")
                    if (token != generation) return@launch
                    val values = reply.getJSONArray("messages")
                    val rows = (0 until values.length()).map { FamilyChatMessage.parse(values.getJSONObject(it)) }
                    if (rows.isEmpty()) break
                    rows.filter { it.to == mutable.value.me && it.call == null }.groupBy { it.from }.forEach { (peer, messages) ->
                        val ack = request("message_receipts", "peer" to peer, "ids" to JSONArray(messages.map { it.id }))
                        if (token != generation) return@launch
                        mergeReceiptReply(ack)
                    }
                } while (reply.optBoolean("hasMore"))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Retry on the next snapshot/reconnect. */ }
        }
    }
    private fun mergeReceiptReply(body: JSONObject) {
        body.optJSONArray("messages")?.let { rows ->
            mergeMessages((0 until rows.length()).map { FamilyChatMessage.parse(rows.getJSONObject(it)) })
        }
    }
    private var readAcknowledgement: kotlinx.coroutines.Job? = null
    fun markChatRead(ids: List<String>): kotlinx.coroutines.Job {
        readAcknowledgement?.takeIf { it.isActive }?.let { return it }
        return scope.launch {
        val s = mutable.value; val peer = s.chatPeer ?: return@launch
        val visible = s.messages.filter { it.id in ids }
        if (!foreground || s.call != null || visible.isEmpty()) return@launch
        val token = generation
        try {
            val reply = request("read_messages", "peer" to peer, "through" to visible.maxOf { it.sequence },
                "ids" to JSONArray(visible.filter { it.to == s.me && it.call == null && it.seenAt == 0L }.take(50).map { it.id }))
            if (token == generation) apply(reply)
            android.util.Log.i("FamilyReceipts", "Seen acknowledgement completed; protocolVersion=${reply.optInt("receiptVersion")}")
        } catch (e: CancellationException) { throw e }
        catch (failure: Exception) {
            android.util.Log.w("FamilyReceipts", "Seen acknowledgement failed: ${failure.javaClass.simpleName}")
        }
        }.also { readAcknowledgement = it }
    }
    fun acknowledgeNotifications() = perform { apply(request("ack_notifications")) }
    private fun chatError(e: Exception): String = when (e.message) {
        "not_family" -> "This conversation is no longer available. Refresh your family list."
        "message_rate_limited" -> "You’re sending messages too quickly. Please wait a moment."
        "chat_storage_full" -> "Chat storage is full. Contact the server administrator."
        else -> "Could not sync this conversation. Your draft is still here. Please retry."
    }

    fun refresh() = perform { apply(request("snapshot")) }
    fun invite(input: String) = perform {
        val peer = FamilyEndpoint().account(input) ?: error("invalid_member")
        apply(request("invite", "peer" to peer))
    }
    fun acceptMember(peer: String) = perform { apply(request("accept_member", "peer" to peer)) }
    fun removeMember(peer: String) = perform { apply(request("remove_member", "peer" to peer)) }
    fun call(peer: String, video: Boolean) = perform(callAction = true) {
        mutable.value = mutable.value.copy(error = null, callError = null)
        check(mutable.value.call == null)
        check(mutable.value.members.any { it.jid == peer && FamilyPolicy().canCall(it.status) })
        val kind = if (video) "video" else "voice"
        android.util.Log.i("FamilyCalls", "Outgoing call requested: kind=$kind")
        val response = request("invite_call", "peer" to peer, "kind" to kind, "callId" to UUID.randomUUID().toString())
        check(response.getJSONObject("call").optString("kind") == kind) { "call_kind_mismatch" }
        apply(response)
    }
    fun acceptCall() = perform(callAction = true) {
        mutable.value.call?.let { apply(request("accept_call", "callId" to it.id)) }
    }
    fun hangup(origin: String = "in-app") = scope.launch {
        val call = mutable.value.call ?: return@launch
        android.util.Log.i("FamilyCalls", "Hangup requested: origin=$origin; stage=${call.stage}")
        finish(call.id, "local-hangup")
        runCatching { request("end_call", "callId" to call.id) }
    }
    fun previewCamera(callId: String? = null) {
        val call = mutable.value.call ?: return
        if (call.stage != "ringing" || call.kind != "video" || call.caller != mutable.value.me || (callId != null && call.id != callId)) return
        if (!mutable.value.camera) { mediaInstance?.close(); return }
        runCatching { media.preview() }.onSuccess {
            mutable.value = mutable.value.copy(callError = null)
        }.onFailure {
            mediaInstance?.close()
            android.util.Log.w("FamilyCalls", "Camera preview failed: ${it.javaClass.simpleName}")
            mutable.value = mutable.value.copy(callError = "Camera preview could not start. Cancel and retry the video call.")
        }
    }
    fun stopPreview(callId: String) {
        if (mutable.value.call?.let { it.id == callId && it.stage == "ringing" } == true) mediaInstance?.close()
    }
    fun mute() { val mute = !mutable.value.muted; media.mute(mute); mutable.value = mutable.value.copy(muted = mute) }
    fun toggleCamera() { val enabled = !mutable.value.camera; media.camera(enabled); mutable.value = mutable.value.copy(camera = enabled) }
    fun toggleFaceBlur() {
        val enabled = !mutable.value.faceBlur
        media.faceBlur(enabled)
        mutable.value = mutable.value.copy(faceBlur = enabled)
    }
    fun switchCamera() { media.switchCamera() }
    fun speaker() {
        val enabled = !mutable.value.speaker
        if (mutable.value.call?.stage == "active") media.speaker(enabled)
        mutable.value = mutable.value.copy(speaker = enabled)
    }

    private fun perform(callAction: Boolean = false, action: suspend () -> Unit) = scope.launch {
        val token = generation
        try { action() } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (token == generation) mutable.value = if (callAction && mutable.value.call != null)
                mutable.value.copy(callError = friendly(e.message)) else mutable.value.copy(error = friendly(e.message))
        }
    }
    private suspend fun request(action: String, vararg values: Pair<String, Any>): JSONObject {
        val activity = withContext(Dispatchers.Main.immediate) { Triple(foreground, activityVersion, callReducer.snapshotRevision) }
        return withContext(Dispatchers.IO) {
            val socket = connection ?: error("not_connected")
            val token = generation
            val body = JSONObject().put("v", 1).put("action", action)
            if (action == "snapshot" || action == "presence") body.put("active", activity.first).put("activityVersion", activity.second)
            values.forEach { body.put(it.first, it.second) }
            val iq = FamilyIq(body.toString()).also { it.to = org.jxmpp.jid.impl.JidCreate.domainBareFrom(FAMILY_DOMAIN) }
            val response = try {
                socket.createStanzaCollectorAndSend(iq).nextResultOrThrow<FamilyIq>()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (action == "snapshot") {
                    withContext(Dispatchers.Main.immediate) {
                        if (token == generation) mutable.value = mutable.value.copy(serviceReady = false)
                    }
                    error("family_unavailable")
                }
                throw e
            }
            check(token == generation && mutable.value.connected) { "not_connected" }
            JSONObject(response.body).also {
                if (!it.optBoolean("ok")) error(it.optString("error", "unavailable"))
                // Local request context, never taken from a server-supplied field.
                it.put("_localCallRevision", activity.third)
            }
        }
    }
    internal suspend fun apply(body: JSONObject) {
        receiptVersion = maxOf(receiptVersion, body.optInt("receiptVersion"))
        if (body.optString("event") == "chat_receipts") mergeReceiptReply(body)
        val applyInbox = body.optLong("inboxVersion") > inboxVersion
        if (applyInbox) inboxVersion = body.optLong("inboxVersion")
        if (applyInbox) body.optJSONArray("conversations")?.let { rows ->
            mutable.value = mutable.value.copy(conversations = (0 until rows.length()).map { i -> val o = rows.getJSONObject(i)
                FamilyConversation(o.getString("peer"), o.optInt("unread"), o.optJSONObject("lastMessage")?.let(FamilyChatMessage::parse)) })
        }
        if (applyInbox) body.optJSONArray("notifications")?.let { rows ->
            mutable.value = mutable.value.copy(notifications = (0 until rows.length()).map { i -> val o = rows.getJSONObject(i)
                FamilyNotice(o.getString("id"), o.getString("kind"), o.getString("peer"), o.optInt("count"), o.optBoolean("unread"), o.getLong("createdAt")) }.sortedByDescending { it.createdAt }, unreadCount = body.optInt("unreadCount"))
        }
        if (body.optString("event") == "chat") body.optJSONObject("message")?.let { o ->
            val message = FamilyChatMessage.parse(o); val peer = mutable.value.chatPeer
            message.call?.let { android.util.Log.i("FamilyCalls", "Call history event: kind=${it.kind}") }
            if (peer != null && setOf(message.from, message.to) == setOf(peer, mutable.value.me)) {
                mergeMessages(listOf(message))
            }
        }
        if (body.has("members") || body.optString("event") == "chat") syncDelivery()
        presenceCache.beginEpoch(body.optString("presenceEpoch"))
        if (body.has("members")) {
            val rows = body.getJSONArray("members")
            val members = (0 until rows.length()).map { i ->
                val row = rows.getJSONObject(i)
                val jid = row.getString("jid"); val status = row.getString("status")
                if (status == "accepted") presenceCache.apply(jid, row.optString("presence"), row.optLong("presenceVersion"), row.optLong("lastSeenAt"))
                FamilyMember(jid, status)
            }
            presenceCache.retain(members.filter { it.status == "accepted" }.map { it.jid })
            mutable.value = mutable.value.copy(serviceReady = true, members = members.map { it.copy(presence = presenceCache.status(it.jid), lastSeenAt = presenceCache.lastSeenAt(it.jid)) })
        } else if (body.optString("event") == "presence") {
            val jid = body.optString("jid")
            if (mutable.value.members.any { it.jid == jid && it.status == "accepted" }) {
                presenceCache.apply(jid, body.optString("presence"), body.optLong("presenceVersion"), body.optLong("lastSeenAt"))
            }
            mutable.value = mutable.value.copy(members = mutable.value.members.map { it.copy(presence = presenceCache.status(it.jid), lastSeenAt = presenceCache.lastSeenAt(it.jid)) })
        }
        if (body.has("members") && mutable.value.chatPeer != null && mutable.value.members.none { it.jid == mutable.value.chatPeer && it.status == "accepted" }) closeChat()
        body.optJSONObject("call")?.let { updateCall(it) }
        body.optJSONArray("calls")?.let { calls ->
            if (calls.length() == 0) {
                if (callReducer.canClearFromSnapshot(body.optLong("_localCallRevision", -1)))
                    mutable.value.call?.let { finish(it.id, "current-empty-snapshot") }
            } else updateCall(calls.getJSONObject(0))
        }
    }
    private suspend fun event(body: JSONObject) {
        if (!mutable.value.connected || body.optInt("v") != 1) return
        if (body.optString("event") == "signal") {
            val id = body.optString("callId")
            if (mutable.value.call?.id == id && id !in terminal) {
                val payload = body.optJSONObject("payload") ?: return
                if (rtcCallId == id && media.ready) runCatching { media.receive(payload) }
                    .onFailure { if (mutable.value.call?.id == id) endWithError("Could not negotiate this call’s media.") }
                else if (queuedSignals.size < 64) queuedSignals.add(id to payload)
            }
        } else apply(body)
    }
    private suspend fun updateCall(value: JSONObject) {
        val call = FamilyCall(value.getString("id"), value.getString("caller"), value.getString("callee"),
            value.getString("kind"), value.getString("stage"), value.getLong("version"),
            value.getLong("expires"), value.optBoolean("selected"))
        if (call.id in terminal) return
        val current = mutable.value.call
        if (current != null && (current.id != call.id || current.version >= call.version)) return
        if (!callReducer.apply(call.id, call.version, call.stage, call.expires, System.currentTimeMillis())) return
        // Fixed enums/numbers only. Never log JIDs, payloads, credentials or SDP.
        val reason = value.optString("reason").takeIf { it in setOf("hangup", "expired", "family_removed", "") } ?: "other"
        android.util.Log.i("FamilyCalls", "Call update: stage=${call.stage}; version=${call.version}; selected=${call.selected}; remainingMs=${call.expires - System.currentTimeMillis()}; serverReason=$reason")
        if (callReducer.stage == "ended" || (call.stage == "active" && !call.selected)) { finish(call.id, "terminal-expired-or-other-device"); return }
        if (call.stage == "ringing" && call.expires <= System.currentTimeMillis()) { finish(call.id, "terminal-expired-or-other-device"); return }
        if (current == null) mediaInstance?.faceBlur(true)
        mutable.value = mutable.value.copy(faceBlur = if (current == null) true else mutable.value.faceBlur, call = call, speaker = if (current == null) call.kind == "video" else mutable.value.speaker)
        // Acceptance, rather than ICE connectivity, ends Telecom's ringing/dialling
        // state. Waiting for media here can leave audio focus locked by the system.
        if (call.stage == "active") FamilyTelecom.accepted(call.id)
        FamilyCallService.ensure(context, microphone = call.stage == "active" && hasForegroundActivity,
            camera = call.stage == "active" && call.kind == "video" && hasForegroundActivity)
        if (call.stage == "ringing") {
            ringingJob?.cancel()
            ringingJob = scope.launch { delay((call.expires - System.currentTimeMillis()).coerceAtLeast(0));
                if (mutable.value.call?.id == call.id && mutable.value.call?.stage == "ringing") finish(call.id, "ring-timeout") }
        }
        if (call.stage == "active" && rtcCallId != call.id) {
            ringingJob?.cancel(); rtcCallId = call.id
            var startupStep = "relay-credentials"
            try {
                android.util.Log.i("FamilyCalls", "Call startup: step=$startupStep")
                val servers = request("turn", "callId" to call.id).getJSONArray("iceServers")
                if (mutable.value.call?.id != call.id) return
                startupStep = "native-initialization"
                val activeMedia = media
                startupStep = "native-media"
                FamilyTelecom.update(context, mutable.value)
                activeMedia.start(servers, call.kind == "video", call.caller == mutable.value.me, call.id,
                    isMuted = { mutable.value.muted }, isCameraEnabled = { mutable.value.camera },
                    useSpeaker = { mutable.value.speaker })
                startupStep = "queued-signals"
                val pending = queuedSignals.filter { it.first == call.id }; queuedSignals.clear()
                pending.forEach { media.receive(it.second) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                val step = if (startupStep == "native-media") mediaInstance?.startupStep ?: startupStep else startupStep
                // Exception messages may contain protocol data. Only print known server codes.
                val code = error.message?.takeIf { it in setOf("not_active", "call_not_found", "not_family",
                    "not_connected", "invalid_signal", "invalid_request", "unavailable") } ?: "none"
                android.util.Log.w("FamilyCalls", "Call startup failed: step=$step; type=${error.javaClass.simpleName}; serverCode=$code")
                if (mutable.value.call?.id == call.id) endWithError(if (error is FamilyAudioFocus.Unavailable)
                    "Call audio is unavailable. End other calls, keep Deenly open, and try again."
                    else "Could not start this call. Check microphone/camera permissions and relay configuration.")
            }
        }
    }
    private fun finish(id: String, reason: String = "media-failure") {
        callReducer.finishCall(id)
        terminal.add(id); while (terminal.size > 256) terminal.remove(terminal.first())
        if (mutable.value.call?.id == id) {
            android.util.Log.i("FamilyCalls", "Ending local call presentation: $reason")
            mutable.value = mutable.value.copy(call = null, muted = false, camera = true, faceBlur = true, speaker = false, mediaConnected = false, connectionRoute = "unknown", connectedAtElapsed = null, callError = null)
            ringingJob?.cancel(); mediaInstance?.faceBlur(true); mediaInstance?.close(); rtcCallId = null; queuedSignals.clear()
        }
    }
    private suspend fun endWithError(message: String) {
        android.util.Log.w("FamilyCalls", "Media/signalling failure: hadCall=${mutable.value.call != null}")
        val call = mutable.value.call
        call?.let { finish(it.id); runCatching { request("end_call", "callId" to it.id) } }
        mutable.value = mutable.value.copy(error = message)
    }
    private fun signInError(error: Exception): String {
        val causes = generateSequence<Throwable>(error) { it.cause }.take(8).toList()
        return when {
            causes.any { it is org.jivesoftware.smack.sasl.SASLErrorException } ->
                "The family account or password was rejected. Use the password created on your server."
            causes.any { it is javax.net.ssl.SSLException } ->
                "The server certificate could not be verified. Check the device clock and server certificate."
            else -> "Could not reach the family server. Check that this device’s network is allowed through the server firewall on TCP 5222."
        }
    }
    private fun friendly(code: String?) = when (code) {
        "call_kind_mismatch" -> "The server returned a different call type. Refresh Family and try again."
        "web_helper_unavailable" -> "Temporary call alerts are not enabled on the server yet."
        "family_unavailable" -> "Signed in, but the Family service did not respond. Tap Refresh to retry."

        "not_family" -> "Only accepted family members can call each other."
        "busy" -> "One of you is already in a call."
        "member_not_found", "invalid_member" -> "Enter a valid family account on this server."
        "invitation_not_found", "accept_invitation_first" -> "Accept the pending invitation first."
        "call_ended", "answered_elsewhere" -> "This call has ended or was answered on another device."
        else -> "Could not complete this action. Refresh your family list and try again."
    }
}
