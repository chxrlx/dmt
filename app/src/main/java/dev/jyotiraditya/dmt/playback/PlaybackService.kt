package dev.jyotiraditya.dmt.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.os.Bundle
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import dagger.hilt.android.AndroidEntryPoint
import dev.jyotiraditya.dmt.MainActivity
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.UiText
import dev.jyotiraditya.dmt.data.repository.LibraryRepository
import dev.jyotiraditya.dmt.data.repository.PlayHistoryRepository
import dev.jyotiraditya.dmt.data.repository.PreferencesRepository
import dev.jyotiraditya.dmt.data.repository.TrackMediaRepository
import dev.jyotiraditya.dmt.domain.model.ActiveAudioDecoder
import dev.jyotiraditya.dmt.domain.model.AlbumRunTracker
import dev.jyotiraditya.dmt.domain.model.AudioDecoderPreference
import dev.jyotiraditya.dmt.domain.model.AudioOutputDevice
import dev.jyotiraditya.dmt.domain.model.LastSession
import dev.jyotiraditya.dmt.domain.model.LibrarySnapshot
import dev.jyotiraditya.dmt.domain.model.OutputAudioPrefs
import dev.jyotiraditya.dmt.domain.model.OutputDeviceKind
import dev.jyotiraditya.dmt.domain.model.PlayHistoryEntry
import dev.jyotiraditya.dmt.domain.model.ShufflePlan
import dev.jyotiraditya.dmt.domain.model.classifyQualityTier
import dev.jyotiraditya.dmt.domain.model.isPlayCompleted
import dev.jyotiraditya.dmt.domain.model.resolveProfileSwitch
import dev.jyotiraditya.dmt.domain.model.steppedSpeed
import dev.jyotiraditya.dmt.domain.model.trackMemoryKey
import dev.jyotiraditya.dmt.domain.model.upsertOutputProfile
import dev.jyotiraditya.dmt.domain.usecase.ScanLibraryUseCase
import dev.jyotiraditya.dmt.presentation.main.Notices
import dev.jyotiraditya.dmt.presentation.settings.fallbackLabelRes
import dev.jyotiraditya.dmt.util.AppLocale
import dev.jyotiraditya.dmt.util.notificationPermission
import dev.jyotiraditya.dmt.util.playedAudioFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import kotlin.random.Random

private const val RESUME_CHANNEL_ID = "resume"
private const val RESUME_NOTIFICATION_ID = 2
private const val MIN_COUNTED_PLAY_MS = 5_000L

/** Plays music in the background and serves the library to the app, the system and Android Auto. */
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject lateinit var scanLibrary: ScanLibraryUseCase

    @Inject lateinit var preferencesRepository: PreferencesRepository

    @Inject lateinit var dataSourceFactory: DataSource.Factory

    @Inject lateinit var trackMediaRepository: TrackMediaRepository

    @Inject lateinit var libraryRepository: LibraryRepository

    @Inject lateinit var playHistoryRepository: PlayHistoryRepository

    @Inject lateinit var notices: Notices

    private var mediaSession: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var sleepTimer: SleepTimer
    private lateinit var abLoopController: AbLoopController
    private var normalizeVolume = false

    /** The ReplayGain volume of the playing track. */
    private var trackVolume = 1f

    /** The sleep timer's fade-out level. */
    private var fadeLevel = 1f
    private var stopOnDismiss = false
    private val gainCache = LruCache<Long, Float>(512)
    private var shufflePlan: ShufflePlan? = null
    private var pendingShuffle: LastSession? = null
    private var albumMode = false
    private val albumRunTracker = AlbumRunTracker()
    private var activeTrackId: Long? = null
    private var activeOutputDevice: AudioOutputDevice? = null
    private var outputProfilesEnabled = true
    private var outputProfilesAutoSave = true
    private var keepPitch = true
    private var lastObservedSpeed = 1f
    private var applyingOutputProfile = false
    private var settingsReady = false
    private lateinit var activePlayer: ExoPlayer
    private var activeDecoderPreference = AudioDecoderPreference.SYSTEM_FIRST
    private var playerStatsListener: AnalyticsListener? = null
    private var playerDecoderListener: AnalyticsListener? = null
    private var playerListener: Player.Listener? = null
    private val playbackMetaByTrackId = LinkedHashMap<Long, TrackPlaybackSnapshot>()

    private data class TrackPlaybackSnapshot(
        val codecs: String = "",
        val sampleRateHz: Int? = null,
        val decoderName: String? = null,
        val outputDevice: AudioOutputDevice? = null,
    )

    /** Whether a controller just set a new queue, to shuffle once it has loaded. */
    private var queueReplaced = false
    private val browseTree by lazy { MediaBrowseTree(this) }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_stat_dmt) },
        )
        setListener(
            object : Listener {
                override fun onForegroundServiceStartNotAllowedException() = notifyResumeBlocked()
            },
        )

        activeDecoderPreference =
            preferencesRepository.loadedSettings.value?.decoderPreference
                ?: AudioDecoderPreference.SYSTEM_FIRST
        val player = buildMusicPlayer(dataSourceFactory, activeDecoderPreference)
        activePlayer = player
        sleepTimer =
            SleepTimer(
                scope = scope,
                player = activePlayer,
                onLevel = { level ->
                    fadeLevel = level
                    applyVolume()
                },
                onChange = { publishSessionExtras() },
            )
        abLoopController =
            AbLoopController(
                scope = scope,
                player = activePlayer,
                onChange = { publishSessionExtras() },
            )
        attachPlayerListeners(activePlayer)
        if (activePlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            broadcastEffectSession(
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION,
                activePlayer.audioSessionId,
            )
        }

        val callback =
            PlaybackLibraryCallback(
                appPackage = packageName,
                scope = scope,
                browseTree = browseTree,
                preferences = preferencesRepository,
                sleepTimer = sleepTimer,
                abLoopController = abLoopController,
                library = ::library,
                onQueueReplaced = { queueReplaced = true },
                onAlbumModeSet = { enabled -> applyAlbumMode(activePlayer, enabled) },
            )
        // Covers are decoded no larger than the notification and Android Auto show them.
        val artworkLoader =
            DataSourceBitmapLoader.Builder(this).setMaximumOutputDimension(1024).build()
        mediaSession =
            MediaLibrarySession.Builder(this, activePlayer, callback)
                .setBitmapLoader(FreshCopyBitmapLoader(CacheBitmapLoader(artworkLoader)))
                .setSessionActivity(sessionActivity())
                .setMediaButtonPreferences(sessionButtons(activePlayer))
                .build()

        scope.launch {
            pendingShuffle = preferencesRepository.lastSession()?.takeIf { it.shuffle }
        }
        scope.launch {
            val initialSettings = preferencesRepository.settings.first()
            stopOnDismiss = initialSettings.stopOnDismiss
            normalizeVolume = initialSettings.normalizeVolume
            keepPitch = initialSettings.keepPitch
            outputProfilesEnabled = initialSettings.outputProfilesEnabled
            outputProfilesAutoSave = initialSettings.outputProfilesAutoSave
            lastObservedSpeed = steppedSpeed(preferencesRepository.savedSpeed())
            if (initialSettings.decoderPreference != activeDecoderPreference) {
                swapPlayer(initialSettings.decoderPreference)
            }
            if (albumMode != initialSettings.albumMode) {
                applyAlbumMode(activePlayer, initialSettings.albumMode)
            }
            applyPlaybackParameters(activePlayer, lastObservedSpeed, keepPitch)
            if (normalizeVolume) {
                applyReplayGain(activePlayer.currentMediaItem)
            }
            settingsReady = true

            launch {
                preferencesRepository.settings.drop(1).collect { settings ->
                    stopOnDismiss = settings.stopOnDismiss
                    outputProfilesEnabled = settings.outputProfilesEnabled
                    outputProfilesAutoSave = settings.outputProfilesAutoSave
                    if (settings.decoderPreference != activeDecoderPreference) {
                        swapPlayer(settings.decoderPreference)
                    }
                    if (albumMode != settings.albumMode) {
                        applyAlbumMode(activePlayer, settings.albumMode)
                    }
                    val normChanged = normalizeVolume != settings.normalizeVolume
                    val pitchChanged = keepPitch != settings.keepPitch
                    if (normChanged) {
                        normalizeVolume = settings.normalizeVolume
                        applyReplayGain(activePlayer.currentMediaItem)
                    }
                    if (pitchChanged) {
                        keepPitch = settings.keepPitch
                        applyPlaybackParameters(activePlayer, lastObservedSpeed, keepPitch)
                    }
                    if (
                        (normChanged || pitchChanged) &&
                            !applyingOutputProfile &&
                            outputProfilesEnabled &&
                            outputProfilesAutoSave
                    ) {
                        activeOutputDevice?.let(::saveProfileFor)
                    }
                }
            }

            launch {
                trackMediaRepository.outputDevices().distinctUntilChanged().collect { device ->
                    handleOutputDeviceChange(activePlayer, device)
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun attachPlayerListeners(player: ExoPlayer) {
        val stats = playStatsListener()
        val decoder = activeDecoderListener()
        val listener = sessionListener(player)
        playerStatsListener = stats
        playerDecoderListener = decoder
        playerListener = listener
        player.addAnalyticsListener(stats)
        player.addAnalyticsListener(decoder)
        player.addListener(listener)
    }

    @OptIn(UnstableApi::class)
    private fun detachPlayerListeners(player: ExoPlayer) {
        playerStatsListener?.let(player::removeAnalyticsListener)
        playerDecoderListener?.let(player::removeAnalyticsListener)
        playerListener?.let(player::removeListener)
        playerStatsListener = null
        playerDecoderListener = null
        playerListener = null
    }

    @OptIn(UnstableApi::class)
    private fun swapPlayer(newPreference: AudioDecoderPreference) {
        if (newPreference == activeDecoderPreference) return
        val oldPlayer = activePlayer
        val items = (0 until oldPlayer.mediaItemCount).map(oldPlayer::getMediaItemAt)
        val currentIndex = oldPlayer.currentMediaItemIndex
        val currentPositionMs = oldPlayer.currentPosition.coerceAtLeast(0L)
        val playWhenReady = oldPlayer.playWhenReady
        val repeatMode = oldPlayer.repeatMode
        val shuffleEnabled = oldPlayer.shuffleModeEnabled
        val playbackParams = oldPlayer.playbackParameters
        val volume = oldPlayer.volume
        val oldSessionId = oldPlayer.audioSessionId

        detachPlayerListeners(oldPlayer)
        oldPlayer.stop()
        trackMediaRepository.reportActiveDecoder(null)

        val newPlayer = buildMusicPlayer(dataSourceFactory, newPreference)
        attachPlayerListeners(newPlayer)
        newPlayer.repeatMode = repeatMode
        newPlayer.shuffleModeEnabled = shuffleEnabled
        newPlayer.playbackParameters = playbackParams
        newPlayer.volume = volume
        if (items.isNotEmpty()) {
            val safeIndex = currentIndex.coerceIn(0, items.lastIndex)
            newPlayer.setMediaItems(items, safeIndex, currentPositionMs)
            if (shuffleEnabled) {
                shufflePlan?.takeIf { it.count == items.size }?.let { newPlayer.shuffleOrder = it.order() }
            }
            newPlayer.playWhenReady = playWhenReady
            newPlayer.prepare()
        }

        activePlayer = newPlayer
        activeDecoderPreference = newPreference
        sleepTimer.attachPlayer(newPlayer)
        abLoopController.attachPlayer(newPlayer)
        mediaSession?.player = newPlayer

        if (oldSessionId != C.AUDIO_SESSION_ID_UNSET) {
            broadcastEffectSession(
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION,
                oldSessionId,
            )
        }
        if (newPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            broadcastEffectSession(
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION,
                newPlayer.audioSessionId,
            )
        }
        oldPlayer.release()
        publishButtons()
    }

    /** Reports which audio decoder (or hardware offload) ExoPlayer actually initialized. */
    @OptIn(UnstableApi::class)
    private fun activeDecoderListener(): AnalyticsListener = object : AnalyticsListener {
        private var currentDecoderName: String? = null

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            currentDecoderName = decoderName
            trackMediaRepository.reportActiveDecoder(ActiveAudioDecoder(name = decoderName))
            activeTrackId?.let { id ->
                updatePlaybackMeta(id) { it.copy(decoderName = decoderName) }
            }
        }

        override fun onAudioDecoderReleased(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
        ) {
            if (currentDecoderName == decoderName) {
                currentDecoderName = null
                if (trackMediaRepository.activeDecoder.value?.offload != true) {
                    trackMediaRepository.reportActiveDecoder(null)
                }
            }
        }

        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig,
        ) {
            trackMediaRepository.notifyOutputRouteChanged()
            if (audioTrackConfig.offload) {
                trackMediaRepository.reportActiveDecoder(ActiveAudioDecoder(offload = true))
            } else if (trackMediaRepository.activeDecoder.value?.offload == true) {
                trackMediaRepository.reportActiveDecoder(
                    currentDecoderName?.let { ActiveAudioDecoder(name = it) },
                )
            }
        }

        override fun onAudioDisabled(
            eventTime: AnalyticsListener.EventTime,
            decoderCounters: DecoderCounters,
        ) {
            currentDecoderName = null
            trackMediaRepository.reportActiveDecoder(null)
        }
    }

    /** Records each play longer than [MIN_COUNTED_PLAY_MS] in the listening stats. */
    @OptIn(UnstableApi::class)
    private fun playStatsListener(): PlaybackStatsListener {
        val keepHistory = false
        return PlaybackStatsListener(keepHistory) { eventTime, playbackStats ->
            val playedMs = playbackStats.totalPlayTimeMs
            if (playedMs < MIN_COUNTED_PLAY_MS || eventTime.timeline.isEmpty) {
                return@PlaybackStatsListener
            }
            val mediaId = runCatching {
                eventTime.timeline
                    .getWindow(eventTime.windowIndex, Timeline.Window())
                    .mediaItem
                    .mediaId
                    .toLongOrNull()
            }
                .getOrNull()
            scope.launch {
                preferencesRepository.recordPlayback(playedMs, mediaId)
                if (mediaId != null) {
                    val track = libraryRepository.library.value.track(mediaId) ?: library().track(mediaId)
                    if (track != null) {
                        val meta = playbackMetaByTrackId[mediaId]
                        val tier =
                            classifyQualityTier(
                                mime = track.mime,
                                codecs = meta?.codecs.orEmpty(),
                                decoderName =
                                    meta?.decoderName ?: trackMediaRepository.activeDecoder.value?.name,
                                sampleRateHz = meta?.sampleRateHz ?: track.sampleRateHz,
                            )
                        val device =
                            meta?.outputDevice
                                ?: activeOutputDevice
                                ?: trackMediaRepository.currentOutputDevice()
                        val nowMs = System.currentTimeMillis()
                        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                        playHistoryRepository.record(
                            PlayHistoryEntry(
                                playedAtMs = nowMs,
                                hourOfDay = hour,
                                trackKey = trackMemoryKey(track),
                                trackTitle = track.title,
                                artistName = track.artist,
                                albumName = track.album,
                                genre = track.genre.orEmpty(),
                                listenedMs = playedMs,
                                trackDurationMs = track.durationMs,
                                completed = isPlayCompleted(playedMs, track.durationMs),
                                qualityTier = tier,
                                outputDeviceId = device.id,
                                outputDeviceName = device.name,
                                outputDeviceKind = device.kind,
                            ),
                        )
                    }
                }
            }
        }
    }

    /** Keeps the shuffle order, saved session, buttons, gain and effect session in step. */
    @OptIn(UnstableApi::class)
    private fun sessionListener(player: ExoPlayer) = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (timeline.windowCount == 0) return
            val replaced =
                queueReplaced && reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED
            if (replaced) queueReplaced = false
            val saved = pendingShuffle
            pendingShuffle = null
            val restored = saved?.shufflePlan
            when {
                restored != null && restored.count == timeline.windowCount -> {
                    shufflePlan = restored
                    player.shuffleOrder = restored.order()
                }

                // A fresh queue would otherwise play in order while shuffle is on.
                replaced && player.shuffleModeEnabled -> reshuffle(player)
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (shuffleModeEnabled && albumMode) {
                player.shuffleModeEnabled = false
                publishButtons()
                return
            }
            if (shuffleModeEnabled) reshuffle(player)
            publishButtons()
        }

        override fun onRepeatModeChanged(repeatMode: Int) = publishButtons()

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && activeTrackId == null) {
                activeTrackId = player.currentMediaItem?.mediaId?.toLongOrNull()
                trackAlbumEntered(activeTrackId, reset = false)
            }
            if (!isPlaying) saveSession()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) saveSession()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            saveSession()
            applyReplayGain(mediaItem)
            val prevId = activeTrackId
            val nextId = mediaItem?.mediaId?.toLongOrNull()
            activeTrackId = nextId
            if (prevId != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                trackAlbumNaturalEnd(prevId, nextId)
            } else if (nextId != null) {
                trackAlbumEntered(
                    nextId,
                    reset = reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                activeTrackId?.let { trackAlbumNaturalEnd(it, nextTrackId = null) }
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            val stepped = steppedSpeed(playbackParameters.speed)
            if (stepped != lastObservedSpeed) {
                lastObservedSpeed = stepped
                if (
                    settingsReady &&
                        !applyingOutputProfile &&
                        outputProfilesEnabled &&
                        outputProfilesAutoSave
                ) {
                    activeOutputDevice?.let(::saveProfileFor)
                }
            }
        }

        /** Pauses on a track that holds no audio this device can play. */
        override fun onTracksChanged(tracks: Tracks) {
            val played = tracks.playedAudioFormat()
            activeTrackId?.let { id ->
                updatePlaybackMeta(id) { old ->
                    old.copy(
                        codecs = listOfNotNull(played?.sampleMimeType, played?.codecs).joinToString(" "),
                        sampleRateHz = played?.sampleRate?.takeIf { it > 0 } ?: old.sampleRateHz,
                        outputDevice = activeOutputDevice ?: old.outputDevice,
                    )
                }
            }
            if (tracks.groups.isNotEmpty() && !tracks.isTypeSupported(C.TRACK_TYPE_AUDIO)) {
                player.pause()
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            broadcastEffectSession(
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION,
                audioSessionId,
            )
        }
    }

    private fun updatePlaybackMeta(
        trackId: Long,
        transform: (TrackPlaybackSnapshot) -> TrackPlaybackSnapshot,
    ) {
        val updated = transform(playbackMetaByTrackId[trackId] ?: TrackPlaybackSnapshot())
        playbackMetaByTrackId.remove(trackId)
        playbackMetaByTrackId[trackId] = updated
        while (playbackMetaByTrackId.size > 8) {
            val eldest = playbackMetaByTrackId.keys.firstOrNull() ?: break
            playbackMetaByTrackId.remove(eldest)
        }
    }

    private fun publishSessionExtras() {
        val bundle =
            Bundle().apply {
                putAll(sleepTimer.extras())
                putAll(abLoopController.extras())
            }
        mediaSession?.setSessionExtras(bundle)
    }

    private fun applyPlaybackParameters(player: ExoPlayer, speed: Float, keepPitch: Boolean) {
        val stepped = steppedSpeed(speed)
        val target = androidx.media3.common.PlaybackParameters(stepped, if (keepPitch) 1f else stepped)
        if (player.playbackParameters != target) {
            player.playbackParameters = target
        }
    }

    private fun saveProfileFor(device: AudioOutputDevice) {
        val snapshot = OutputAudioPrefs(normalizeVolume, lastObservedSpeed, keepPitch)
        scope.launch {
            val current = preferencesRepository.readOutputProfiles()
            preferencesRepository.saveOutputProfiles(
                upsertOutputProfile(current, device, snapshot, System.currentTimeMillis()),
            )
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun handleOutputDeviceChange(player: ExoPlayer, device: AudioOutputDevice) {
        val prev = activeOutputDevice
        activeOutputDevice = device
        activeTrackId?.let { id -> updatePlaybackMeta(id) { it.copy(outputDevice = device) } }
        if (!outputProfilesEnabled) return

        val savedProfiles = preferencesRepository.readOutputProfiles()
        if (prev == null) {
            val saved = savedProfiles[device.id] ?: return
            val target = OutputAudioPrefs(saved.normalizeVolume, steppedSpeed(saved.speed), saved.keepPitch)
            val current = OutputAudioPrefs(normalizeVolume, lastObservedSpeed, keepPitch)
            if (target != current) {
                applyResolvedOutputPrefs(player, target)
            }
            return
        }
        if (prev.id == device.id) return

        val current = OutputAudioPrefs(normalizeVolume, lastObservedSpeed, keepPitch)
        val result =
            resolveProfileSwitch(
                previousDevice = prev,
                newDevice = device,
                currentPrefs = current,
                savedProfiles = savedProfiles,
                nowMs = System.currentTimeMillis(),
                snapshotPrevious = outputProfilesAutoSave,
            )
        if (result.updatedProfiles != savedProfiles) {
            preferencesRepository.saveOutputProfiles(result.updatedProfiles)
        }
        if (result.prefsChanged) {
            applyResolvedOutputPrefs(player, result.targetPrefs)
        }
        if (result.appliedSavedProfile != null || result.prefsChanged) {
            notices.notify(buildOutputProfileNotice(device, result.targetPrefs))
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun applyResolvedOutputPrefs(player: ExoPlayer, prefs: OutputAudioPrefs) {
        applyingOutputProfile = true
        try {
            val normChanged = normalizeVolume != prefs.normalizeVolume
            normalizeVolume = prefs.normalizeVolume
            keepPitch = prefs.keepPitch
            lastObservedSpeed = steppedSpeed(prefs.speed)
            applyPlaybackParameters(player, lastObservedSpeed, keepPitch)
            if (normChanged) {
                applyReplayGain(player.currentMediaItem)
            }
            preferencesRepository.applyOutputPrefs(prefs)
        } finally {
            applyingOutputProfile = false
        }
    }

    private fun buildOutputProfileNotice(device: AudioOutputDevice, prefs: OutputAudioPrefs): UiText {
        val deviceArg: Any = device.name.ifBlank { UiText(device.kind.fallbackLabelRes()) }
        val speedLabel =
            steppedSpeed(prefs.speed).toBigDecimal().stripTrailingZeros().toPlainString() + "×"
        return if (prefs.normalizeVolume) {
            UiText(R.string.output_profile_notice_with_gain, deviceArg, speedLabel)
        } else {
            UiText(R.string.output_profile_notice, deviceArg, speedLabel)
        }
    }

    private fun applyAlbumMode(player: ExoPlayer, enabled: Boolean) {
        albumMode = enabled
        if (enabled) {
            if (player.shuffleModeEnabled) player.shuffleModeEnabled = false
            if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                player.repeatMode = Player.REPEAT_MODE_OFF
            }
        }
        publishButtons()
    }

    private fun trackAlbumEntered(trackId: Long?, reset: Boolean) {
        val snapshot = libraryRepository.library.value
        val album = trackId?.let(snapshot::track)?.let(snapshot::albumOf)
        albumRunTracker.onTrackStarted(album, reset = reset)
    }

    private fun trackAlbumNaturalEnd(finishedTrackId: Long, nextTrackId: Long?) {
        val snapshot = libraryRepository.library.value
        val finishedAlbum = snapshot.track(finishedTrackId)?.let(snapshot::albumOf)
        val nextAlbum = nextTrackId?.let(snapshot::track)?.let(snapshot::albumOf)
        val completed = albumRunTracker.onTrackFinishedNaturally(finishedTrackId, finishedAlbum, nextAlbum)
        if (completed != null) {
            scope.launch {
                preferencesRepository.recordAlbumCompleted(
                    albumId = completed.albumId,
                    albumName = completed.albumName,
                    artistName = completed.artistName,
                )
                notices.notify(UiText(R.string.album_mode_completed_notice, completed.albumName))
            }
        }
    }

    private fun applyVolume() {
        mediaSession?.player?.volume = trackVolume * fadeLevel
    }

    /** Shuffles the queue with the playing item first. */
    @OptIn(UnstableApi::class)
    private fun reshuffle(player: ExoPlayer) {
        val plan =
            ShufflePlan(
                seed = Random.nextLong(),
                head = player.currentMediaItemIndex,
                count = player.mediaItemCount,
            )
        shufflePlan = plan
        player.shuffleOrder = plan.order()
    }

    /** Sets [trackVolume] from the ReplayGain tag of [mediaItem] when normalizing. */
    private fun applyReplayGain(mediaItem: MediaItem?) {
        val id = mediaItem?.mediaId?.toLongOrNull()
        if (!normalizeVolume || id == null) {
            trackVolume = 1f
            applyVolume()
            return
        }
        scope.launch {
            val volume =
                gainCache.get(id)
                    ?: run {
                        val path = library().track(id)?.path?.takeIf { it.isNotEmpty() }
                        val gainDb = path?.let { withContext(Dispatchers.IO) { trackGainDb(it) } }
                        (gainDb?.let(::volumeForGain) ?: 1f).also { gainCache.put(id, it) }
                    }
            if (mediaSession?.player?.currentMediaItem?.mediaId == mediaItem.mediaId) {
                trackVolume = volume
                applyVolume()
            }
        }
    }

    /** The shuffle and repeat buttons for the notification and Android Auto. */
    @OptIn(UnstableApi::class)
    private fun sessionButtons(player: Player): List<CommandButton> {
        val shuffleIcon =
            if (player.shuffleModeEnabled) {
                CommandButton.ICON_SHUFFLE_ON
            } else {
                CommandButton.ICON_SHUFFLE_OFF
            }
        val repeatIcon =
            when (player.repeatMode) {
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                else -> CommandButton.ICON_REPEAT_OFF
            }
        val nextRepeat =
            when (player.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        return listOf(
            CommandButton.Builder(shuffleIcon)
                .setDisplayName(getString(R.string.auto_shuffle))
                .setPlayerCommand(Player.COMMAND_SET_SHUFFLE_MODE)
                .build(),
            CommandButton.Builder(repeatIcon)
                .setDisplayName(getString(R.string.auto_repeat))
                .setPlayerCommand(Player.COMMAND_SET_REPEAT_MODE, nextRepeat)
                .build(),
        )
    }

    @OptIn(UnstableApi::class)
    private fun publishButtons() {
        val session = mediaSession ?: return
        session.setMediaButtonPreferences(sessionButtons(session.player))
    }

    private suspend fun library(): LibrarySnapshot = withContext(Dispatchers.IO) {
        scanLibrary.current()
    }

    /** Saves the queue and position for resuming later. */
    private fun saveSession() {
        val player = mediaSession?.player ?: return
        if (player.mediaItemCount == 0) return
        val ids =
            (0 until player.mediaItemCount).mapNotNull {
                player.getMediaItemAt(it).mediaId.toLongOrNull()
            }
        val session =
            LastSession(
                queueIds = ids,
                index = player.currentMediaItemIndex,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                shuffle = player.shuffleModeEnabled,
                shufflePlan = shufflePlan,
            )
        scope.launch { preferencesRepository.saveSession(session) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    /** Keeps playing after the app is swiped away, unless paused or set to stop. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        saveSession()
        val player = mediaSession?.player
        val keepPlaying =
            player != null && !stopOnDismiss && player.playWhenReady && player.mediaItemCount > 0
        if (!keepPlaying) {
            player?.pause()
            stopSelf()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onDestroy() {
        clearListener()
        abLoopController.clear()
        (mediaSession?.player as? ExoPlayer)?.let {
            broadcastEffectSession(
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION,
                it.audioSessionId,
            )
        }
        scope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        trackMediaRepository.reportActiveDecoder(null)
        super.onDestroy()
    }

    private fun sessionActivity(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE,
    )

    /** Asks the user to open the app when the system blocked resuming from the background. */
    private fun notifyResumeBlocked() {
        val permission = notificationPermission
        if (
            permission != null &&
            ContextCompat.checkSelfPermission(this, permission) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return

        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(
                RESUME_CHANNEL_ID,
                NotificationManagerCompat.IMPORTANCE_DEFAULT,
            )
                .setName(getString(R.string.notification_channel_playback))
                .build(),
        )
        manager.notify(
            RESUME_NOTIFICATION_ID,
            NotificationCompat.Builder(this, RESUME_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dmt)
                .setContentTitle(getString(R.string.notification_resume_title))
                .setContentText(getString(R.string.notification_resume_text))
                .setContentIntent(sessionActivity())
                .setAutoCancel(true)
                .build(),
        )
    }

    /** Tells equalizer apps that the audio session opened or closed. */
    private fun broadcastEffectSession(action: String, sessionId: Int) {
        sendBroadcast(
            Intent(action).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }
}
