package com.starception.submission.family

import android.content.Context
import android.media.AudioManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Native SDK objects stay outside shared protocol/domain code. */
class AndroidFamilyMedia(
    private val context: Context,
    private val scope: CoroutineScope,
    private val signal: (JSONObject) -> Unit,
    private val connected: (Boolean) -> Unit,
    private val routeChanged: (String) -> Unit,
    private val failed: (String) -> Unit,
) {
    init {
        synchronized(AndroidFamilyMedia::class.java) {
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        }
    }
    val egl: EglBase = EglBase.create()
    val localVideo = MutableStateFlow<VideoTrack?>(null)
    val remoteVideo = MutableStateFlow<VideoTrack?>(null)
    private val frontCamera = MutableStateFlow(true)
    val localPreviewMirrored = frontCamera.asStateFlow()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = FamilyAudioFocus(audio, scope, FamilyTelecom.audioFocus)
    private var previousMode = AudioManager.MODE_NORMAL
    private var previousSpeaker = false
    private var ownsAudio = false
    private val factory: PeerConnectionFactory by lazy {
        PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext)).createPeerConnectionFactory()
    }
    private var peer: PeerConnection? = null
    private var microphone: AudioTrack? = null
    private var audioSource: AudioSource? = null
    private var cameraSource: VideoSource? = null
    private var capturer: CameraVideoCapturer? = null
    private var privacyProcessor: FamilyFacePrivacyProcessor? = null
    private var faceBlurEnabled = true
    private var texture: SurfaceTextureHelper? = null
    private var remoteDescription = false
    private val candidates = mutableListOf<IceCandidate>()
    private var epoch = 0
    private var routeJob: Job? = null
    private val routeClassifier = FamilyConnectionRoute()
    val ready: Boolean get() = peer != null
    internal var startupStep: String = "idle"
        private set
    private fun starting(step: String) {
        startupStep = step
        android.util.Log.i("FamilyCalls", "Media startup: step=$step")
    }

    suspend fun start(servers: JSONArray, video: Boolean, caller: Boolean, callId: String,
        isMuted: () -> Boolean = { false }, isCameraEnabled: () -> Boolean = { true },
        useSpeaker: () -> Boolean = { video }) {
        starting("audio-focus")
        close(preservePreview = video && caller && peer == null && localVideo.value != null)
        val token = epoch
        FamilyAudioSession.setActive(true)
        previousMode = audio.mode; previousSpeaker = audio.isSpeakerphoneOn
        focus.acquire(callId) { scope.launch { if (token == epoch) failed("Call interrupted by another audio session.") } }
        if (token != epoch) return
        ownsAudio = true
        starting("audio-routing")
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        speaker(useSpeaker())
        starting("ice-configuration")
        val iceServers = (0 until servers.length()).map { i ->
            val item = servers.getJSONObject(i); val urls = item.getJSONArray("urls")
            PeerConnection.IceServer.builder((0 until urls.length()).map { urls.getString(it) })
                .setUsername(item.getString("username")).setPassword(item.getString("credential")).createIceServer()
        }
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        starting("peer-connection")
        peer = factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(channel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onIceCandidate(candidate: IceCandidate) { scope.launch {
                if (token == epoch) signal(JSONObject().put("type", "ice").put("candidate", candidate.sdp)
                    .put("sdpMid", candidate.sdpMid).put("sdpMLineIndex", candidate.sdpMLineIndex))
            } }
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) { scope.launch {
                if (token != epoch) return@launch
                connected(state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED)
                if (state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED) collectRoute(token)
                else { routeJob?.cancel(); routeJob = null; routeChanged("unknown") }
                if (state == PeerConnection.IceConnectionState.FAILED) failed("Could not connect media. Check the relay and network connection.")
            } }
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) { scope.launch {
                if (token == epoch) remoteVideo.value = receiver?.track() as? VideoTrack
            } }
            override fun onTrack(transceiver: RtpTransceiver?) { scope.launch {
                if (token == epoch) remoteVideo.value = transceiver?.receiver?.track() as? VideoTrack
            } }
        }) ?: error("Could not create media session")
        starting("microphone")
        audioSource = factory.createAudioSource(MediaConstraints())
        microphone = factory.createAudioTrack("family-audio", audioSource)
        // Apply the latest pre-call choice before the track can send any audio.
        microphone!!.setEnabled(!isMuted())
        peer!!.addTrack(microphone, listOf("family"))
        if (video) {
            starting("camera")
            if (isCameraEnabled()) preview() else prepareCameraTrack()
            localVideo.value?.setEnabled(isCameraEnabled())
            peer!!.addTrack(localVideo.value, listOf("family"))
        }
        if (caller) {
            starting("create-offer")
            val offer = create(true)
            if (token != epoch) return
            starting("set-local-offer")
            set(offer, true)
            if (token == epoch) signal(JSONObject().put("type", "offer").put("sdp", offer.description))
        }
        starting("ready")
    }
    private fun collectRoute(token: Int) {
        if (routeJob?.isActive == true) return
        routeJob = scope.launch {
            while (token == epoch) {
                val connection = peer ?: return@launch
                val report = withTimeoutOrNull(3000) {
                    suspendCancellableCoroutine<RTCStatsReport> { continuation ->
                        connection.getStats { value -> if (continuation.isActive) continuation.resume(value) }
                    }
                }
                if (token != epoch || peer !== connection) return@launch
                val rows = JSONArray()
                report?.statsMap?.values?.filter { it.type in setOf("transport", "candidate-pair", "local-candidate", "remote-candidate") }?.forEach { stat ->
                    val row = JSONObject().put("id", stat.id).put("type", stat.type)
                    for (key in routeFields) stat.members[key]?.let { value ->
                        if (value is String || value is Boolean) row.put(key, value)
                    }
                    rows.put(row)
                }
                routeChanged(routeClassifier.classify(rows.toString()))
                delay(5000)
            }
        }
    }
    private val routeFields = listOf("selectedCandidatePairId", "dtlsState", "state", "localCandidateId",
        "remoteCandidateId", "candidateType", "selected", "nominated")
    /** Local-only camera. No peer, microphone or signalling is created. */
    fun preview() {
        if (capturer != null) return
        val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(context)) Camera2Enumerator(context) else Camera1Enumerator(false)
        val name = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) } ?: enumerator.deviceNames.first()
        capturer = enumerator.createCapturer(name, null) ?: error("Camera unavailable")
        frontCamera.value = enumerator.isFrontFacing(name)
        prepareCameraTrack()
        texture = SurfaceTextureHelper.create("FamilyCamera", egl.eglBaseContext)
        capturer!!.initialize(texture, context, privacyProcessor!!)
        capturer!!.startCapture(640, 480, 24)
    }
    /** A disabled outgoing video track can negotiate without opening the camera. */
    private fun prepareCameraTrack() {
        if (cameraSource == null) {
            cameraSource = factory.createVideoSource(false)
            privacyProcessor = FamilyFacePrivacyProcessor(cameraSource!!.capturerObserver).also {
                it.setEnabled(faceBlurEnabled)
            }
        }
        if (localVideo.value == null) localVideo.value = factory.createVideoTrack("family-video", cameraSource)
    }
    suspend fun receive(payload: JSONObject) {
        val token = epoch
        val connection = peer ?: return
        when (payload.optString("type")) {
            "ice" -> {
                val candidate = payload.optString("candidate")
                if (candidate.length !in 1..4096) return
                val ice = IceCandidate(payload.optString("sdpMid"), payload.optInt("sdpMLineIndex"), candidate)
                if (remoteDescription) connection.addIceCandidate(ice)
                else if (candidates.size < 256) candidates.add(ice)
            }
            "offer", "answer" -> {
                val sdp = payload.optString("sdp")
                if (sdp.length !in 1..35000) return
                val type = if (payload.getString("type") == "offer") SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
                set(SessionDescription(type, sdp), false)
                if (token != epoch) return
                remoteDescription = true
                candidates.forEach { connection.addIceCandidate(it) }; candidates.clear()
                if (type == SessionDescription.Type.OFFER) {
                    val answer = create(false)
                    if (token != epoch) return
                    set(answer, true)
                    if (token == epoch) signal(JSONObject().put("type", "answer").put("sdp", answer.description))
                }
            }
        }
    }
    private suspend fun create(offer: Boolean): SessionDescription = suspendCancellableCoroutine { continuation ->
        val observer = object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) { if (continuation.isActive) continuation.resume(sdp) }
            override fun onCreateFailure(error: String?) { if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Could not negotiate media")) }
            override fun onSetSuccess() = Unit
            override fun onSetFailure(error: String?) = Unit
        }
        if (offer) peer!!.createOffer(observer, MediaConstraints()) else peer!!.createAnswer(observer, MediaConstraints())
    }
    private suspend fun set(sdp: SessionDescription, local: Boolean): Unit = suspendCancellableCoroutine { continuation ->
        val observer = object : SdpObserver {
            override fun onSetSuccess() { if (continuation.isActive) continuation.resume(Unit) }
            override fun onSetFailure(error: String?) { if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Could not apply media negotiation")) }
            override fun onCreateSuccess(sdp: SessionDescription?) = Unit
            override fun onCreateFailure(error: String?) = Unit
        }
        if (local) peer!!.setLocalDescription(observer, sdp) else peer!!.setRemoteDescription(observer, sdp)
    }
    fun mute(muted: Boolean) { microphone?.setEnabled(!muted) }
    fun camera(enabled: Boolean) {
        if (enabled && capturer == null) preview()
        localVideo.value?.setEnabled(enabled)
    }
    fun faceBlur(enabled: Boolean) {
        faceBlurEnabled = enabled
        privacyProcessor?.setEnabled(enabled)
    }
    fun switchCamera() {
        val camera = capturer ?: return
        camera.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                scope.launch {
                    if (capturer === camera) frontCamera.value = isFrontCamera
                }
            }

            override fun onCameraSwitchError(errorDescription: String?) = Unit
        })
    }
    @Suppress("DEPRECATION") fun speaker(enabled: Boolean) { audio.isSpeakerphoneOn = enabled }
    fun close(preservePreview: Boolean = false) {
        epoch++; remoteDescription = false; candidates.clear()
        routeJob?.cancel(); routeJob = null; routeChanged("unknown")
        if (!preservePreview) {
            runCatching { capturer?.stopCapture() }; capturer?.dispose(); capturer = null
            privacyProcessor?.close(); privacyProcessor = null
            texture?.dispose(); texture = null
            localVideo.value?.dispose(); localVideo.value = null
            cameraSource?.dispose(); cameraSource = null
        }
        peer?.close(); peer?.dispose(); peer = null
        remoteVideo.value = null
        microphone?.dispose(); microphone = null
        audioSource?.dispose(); audioSource = null
        if (ownsAudio) {
            audio.mode = previousMode; speaker(previousSpeaker)
            ownsAudio = false
        }
        // Also revoke delayed focus when a call is cancelled before capture starts.
        focus.release()
        FamilyAudioSession.setActive(false)
        connected(false)
    }
}
