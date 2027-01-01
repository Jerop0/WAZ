package com.wadhakkir.feature.quran.voice

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.wadhakkir.feature.quran.mushaf.MushafBook
import java.io.File
import com.wadhakkir.core.notifications.failed
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VoiceState(
    val reciter: Reciter? = null,
    /** What is heard, or was when it was paused. Null: the player is closed. */
    val now: Heard? = null,
    /** The word that is recited; null when this file has no times for it. */
    val word: Int? = null,
    val playing: Boolean = false,
    val loading: Boolean = false,
    /** The source did not answer. The place stays, and «حاول مرة أخرى» goes on from it. */
    val failed: Boolean = false,
    val speed: Speed = Speed.NORMAL,
    val stop: StopAfter = StopAfter.END,
    val repeat: Repeat = Repeat(),
)

/**
 * The one player of the Quran, for the page and for the lock screen. The sound comes live from the internet; at most 50 MB of what
 * was just heard is kept and cleared by itself. Whatever takes the sound away (a call, the Adhan, a headset that is pulled out)
 * stops it, and only the person starts it again. All of it runs on the main thread.
 */
@OptIn(UnstableApi::class)
class QuranVoice private constructor(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, e -> fell(e) },
    )
    private val clock = Handler(Looper.getMainLooper())
    private val own = app.getSharedPreferences("quran_voice", Context.MODE_PRIVATE)
    val store = VoiceStore(app)

    private val _state = MutableStateFlow(
        VoiceState(speed = Speed.entries.firstOrNull { it.name == own.getString(SPEED, null) } ?: Speed.NORMAL),
    )
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var book: MushafBook? = null
    private var queue: List<Heard> = emptyList()
    /** Where each part of the queue begins inside its file. */
    private var starts: LongArray = LongArray(0)
    private var times: WordTimes? = null
    private var wholeLeft = 0
    private var starting: Job? = null

    /** The session of the lock screen, made with the first sound. */
    fun session(): MediaSession? = session

    // ---- what the page asks for ----------------------------------------------------------------------------------

    suspend fun reciter(): Reciter {
        _state.value.reciter?.let { return it }
        val id = own.getString(RECITER, null)
        val more = own.getString(RECITER_AUDIO, null)
        val chosen = if (id != null && more != null) {
            Reciter(id, own.getString(RECITER_NAME, null).orEmpty(), "", more, false)
        } else {
            store.reciters().let { all -> all.firstOrNull { it.id == id } ?: all.first { it.id == Reciters.FIRST } }
        }
        _state.update { it.copy(reciter = it.reciter ?: chosen) }
        return _state.value.reciter ?: chosen
    }

    fun choose(reciter: Reciter) {
        own.edit().putString(RECITER, reciter.id).apply {
            if (reciter.wordByWord) remove(RECITER_AUDIO).remove(RECITER_NAME) else putString(RECITER_AUDIO, reciter.audio).putString(RECITER_NAME, reciter.name)
        }.apply()
        val s = _state.value
        _state.update { it.copy(reciter = reciter) }
        // The same place goes on in the new voice.
        val here = player?.currentMediaItemIndex ?: return
        if (s.now != null && queue.isNotEmpty()) start(queue, here, s.playing)
    }

    fun play(from: Heard, to: Heard, repeat: Repeat = Repeat()) = launchStart {
        val counts = it.index.suraAyahCounts
        _state.update { s -> s.copy(repeat = repeat) }
        wholeLeft = repeat.whole.coerceAtLeast(1) - 1
        start(VoiceQueue.of(from, to, counts, repeat), 0, true)
    }

    fun ayah(surah: Int, ayah: Int) = play(Heard(surah, ayah), Heard(surah, ayah))
    fun page(page: Int) = launchStart { b -> VoiceQueue.page(page, b.index).let { (from, to) -> play(from, to) } }
    fun surah(surah: Int) = launchStart { b -> play(Heard(surah, 1), Heard(surah, b.index.suraAyahCounts[surah - 1])) }

    /** From this ayah to the end of its surah. */
    fun from(surah: Int, ayah: Int) = launchStart { b -> play(Heard(surah, ayah), Heard(surah, b.index.suraAyahCounts[surah - 1])) }

    /** One word, cut out of its ayah. [slowly]: from the teaching recitation. [onNone]: this recitation has no time for it. */
    fun word(surah: Int, ayah: Int, word: Int, slowly: Boolean, onNone: () -> Unit) = launchStart { b ->
        val voice = if (slowly) store.reciters().first { it.id == Reciters.TEACHER } else reciter()
        val at = store.wordTimes(voice)?.of(surah, ayah)?.takeIf { it.words == b.layout.wordCount(surah, ayah) && it.canPlay(word) }
        if (at == null) { onNone(); return@launchStart }
        wholeLeft = 0
        times = null
        queue = listOf(Heard(surah, ayah, word))
        starts = longArrayOf(at.start(word).toLong())
        val item = item(voice, b, queue[0], at.start(word).toLong(), at.end(word).toLong())
        run(listOf(item), 0, true)
    }

    fun toggle() {
        val p = player ?: return
        when {
            _state.value.failed -> { _state.update { it.copy(failed = false) }; p.prepare(); p.play() }
            waiting -> { clock.removeCallbacks(goOn); waiting = false; _state.update { it.copy(playing = false) } }
            p.playWhenReady -> p.pause()
            // It stopped at the end of an ayah: the next one goes on.
            p.duration != C.TIME_UNSET && p.currentPosition >= p.duration - 30 && p.hasNextMediaItem() -> { p.seekToNextMediaItem(); p.play() }
            p.playbackState == Player.STATE_ENDED -> { p.seekTo(0, 0); p.play() }
            else -> p.play()
        }
    }

    fun next() = move(1)
    fun previous() = move(-1)

    /** To the next ayah, past its repetitions. */
    private fun move(step: Int) {
        val p = player ?: return
        val here = queue.getOrNull(p.currentMediaItemIndex) ?: return
        var i = p.currentMediaItemIndex
        while (i in queue.indices && queue[i] == here) i += step
        if (i !in queue.indices) return
        if (step < 0) while (i > 0 && queue[i - 1] == queue[i]) i--
        clock.removeCallbacks(goOn)
        val go = p.playWhenReady || waiting
        waiting = false
        p.seekTo(i, 0)
        if (go) p.play()
    }

    fun setSpeed(speed: Speed) {
        own.edit().putString(SPEED, speed.name).apply()
        _state.update { it.copy(speed = speed) }
        player?.setPlaybackSpeed(speed.factor)
    }

    fun setStop(stop: StopAfter) {
        _state.update { it.copy(stop = stop) }
        clock.removeCallbacks(timeUp)
        stop.minutes?.let { clock.postDelayed(timeUp, it * 60_000L) }
        ends()
    }

    fun close() {
        starting?.cancel()
        clock.removeCallbacksAndMessages(null)
        waiting = false
        queue = emptyList()
        player?.run { stop(); clearMediaItems() }
        _state.update { it.copy(now = null, word = null, playing = false, loading = false, failed = false, stop = StopAfter.END, repeat = Repeat()) }
        app.stopService(Intent(app, QuranVoiceService::class.java))
    }

    // ---- the player ----------------------------------------------------------------------------------------------

    /** Nothing that fails here closes the app: the bar says «حاول مرة أخرى». */
    private fun fell(e: Throwable) {
        failed("WaVoice", "the recitation", e)
        _state.update { it.copy(loading = false, failed = true, playing = false) }
    }

    private fun launchStart(block: suspend (MushafBook) -> Unit) {
        starting?.cancel()
        starting = scope.launch { block(book ?: MushafBook.open(app).also { book = it }) }
    }

    private fun start(list: List<Heard>, at: Int, play: Boolean) {
        starting?.cancel()
        starting = scope.launch {
            val b = book ?: MushafBook.open(app).also { book = it }
            val voice = reciter()
            _state.update { it.copy(now = list.getOrNull(at), word = null, loading = true, failed = false) }
            times = store.wordTimes(voice)
            val whole: Map<Int, Map<Int, LongRange>?> = if (voice.wordByWord) emptyMap() else list.map { it.surah }.distinct().associateWith { store.surahTimes(voice, it) }
            if (whole.values.any { it == null }) {
                _state.update { it.copy(loading = false, failed = true) }
                retryStart = { start(list, at, play) }
                return@launch
            }
            val items = ArrayList<MediaItem>(list.size)
            val kept = ArrayList<Heard>(list.size)
            val begins = ArrayList<Long>(list.size)
            list.forEach { h ->
                if (voice.wordByWord) {
                    items += item(voice, b, h, 0, null); kept += h; begins += 0L
                } else {
                    // A basmala that this recitation does not have alone is left out.
                    val span = whole[h.surah]?.get(h.ayah) ?: return@forEach
                    items += item(voice, b, h, span.first, span.last); kept += h; begins += span.first
                }
            }
            val place = kept.indexOf(list.getOrNull(at)).coerceAtLeast(0)
            queue = kept
            starts = begins.toLongArray()
            run(items, if (kept.size == list.size) at else place, play)
        }
    }

    /** What «حاول مرة أخرى» does when not even the list could be made. */
    private var retryStart: (() -> Unit)? = null

    fun again() {
        val start = retryStart
        if (start != null) { retryStart = null; start() } else toggle()
    }

    private fun run(items: List<MediaItem>, at: Int, play: Boolean) {
        if (items.isEmpty()) return
        retryStart = null
        val p = player ?: build().also { player = it }
        clock.removeCallbacks(goOn)
        waiting = false
        p.setMediaItems(items, at, 0)
        p.setPlaybackSpeed(_state.value.speed.factor)
        p.prepare()
        p.playWhenReady = play
        ends()
        // The person is on the page, so the service may start; it then keeps the sound alive with the screen off.
        if (play) try {
            app.startService(Intent(app, QuranVoiceService::class.java))
        } catch (e: IllegalStateException) {
            // The person left the app while the sound was on its way: Android allows no service then, and nothing starts behind their back.
            failed("WaVoice", "the service of the recitation", e)
            p.playWhenReady = false
        }
    }

    private fun item(voice: Reciter, book: MushafBook, h: Heard, from: Long, to: Long?): MediaItem {
        // The basmala before a surah is the first ayah of al-Fatiha, in the same voice.
        val source = if (h.isBasmala && voice.wordByWord) store.source(voice, 1, 1) else store.source(voice, h.surah, h.ayah)
        val name = "سورة ${book.name(h.surah)}"
        val about = if (h.isBasmala) name else "$name، الآية ${com.wadhakkir.core.time.WaDates.formatNumber(h.ayah.toLong())}"
        return MediaItem.Builder().setUri(Uri.parse(source)).setMediaId("${h.surah}:${h.ayah}")
            .setMediaMetadata(MediaMetadata.Builder().setTitle(about).setArtist(voice.name).build())
            .apply { if (from > 0 || to != null) setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(from).apply { if (to != null) setEndPositionMs(to) }.build()) }
            .build()
    }

    private fun build(): ExoPlayer {
        val live = DefaultDataSource.Factory(app, DefaultHttpDataSource.Factory().setUserAgent("wadhakkir").setConnectTimeoutMs(15_000).setReadTimeoutMs(20_000))
        val cached = CacheDataSource.Factory().setCache(cacheOf(app)).setUpstreamDataSourceFactory(live).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val p = ExoPlayer.Builder(app).setMediaSourceFactory(DefaultMediaSourceFactory(app).setDataSourceFactory(cached)).build()
        // As «music» a short sound of the phone only lowers it; as speech every message would stop the recitation.
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        p.setHandleAudioBecomingNoisy(true)
        p.setWakeMode(C.WAKE_MODE_NETWORK)
        p.addListener(listener)
        val open = app.packageManager.getLaunchIntentForPackage(app.packageName)
        session = MediaSession.Builder(app, p).setId("quran").apply {
            if (open != null) setSessionActivity(PendingIntent.getActivity(app, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }.build()
        return p
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            // A call or the Adhan: the player would go on by itself afterwards, and it must not.
            if (reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) player?.pause()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(playing = isPlaying || waiting) }
            clock.removeCallbacks(follow)
            if (isPlaying) clock.post(follow)
        }

        override fun onPlaybackStateChanged(state: Int) {
            _state.update { it.copy(loading = state == Player.STATE_BUFFERING) }
            if (state == Player.STATE_ENDED) ended()
        }

        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            _state.update { it.copy(now = queue.getOrNull(player?.currentMediaItemIndex ?: 0) ?: it.now, word = null) }
            ends()
        }

        override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) {
            if (!ready && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) atEndOfAyah()
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(failed = true, loading = false, playing = false) }
        }
    }

    private var waiting = false

    /** Whether the player holds at the end of this ayah: for the silence of «كرّر», or because it stops there. */
    private fun ends() {
        val p = player ?: return
        p.pauseAtEndOfMediaItems = _state.value.repeat.pause || stopsHere()
    }

    private fun stopsHere(): Boolean {
        val i = player?.currentMediaItemIndex ?: return false
        val b = book ?: return false
        return VoiceQueue.lastBeforeStop(queue, i, _state.value.stop) { b.pageOf(it.surah, it.ayah.coerceAtLeast(1)) } == i
    }

    private fun atEndOfAyah() {
        val p = player ?: return
        if (stopsHere()) { _state.update { it.copy(stop = StopAfter.END) }; return }
        if (!_state.value.repeat.pause) return
        waiting = true
        _state.update { it.copy(playing = true) }
        clock.postDelayed(goOn, (p.duration.coerceIn(500, 120_000) / _state.value.speed.factor).toLong())
    }

    private val goOn = Runnable {
        waiting = false
        val p = player ?: return@Runnable
        if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.play() } else ended()
    }

    private fun ended() {
        val p = player ?: return
        if (wholeLeft > 0) {
            wholeLeft--
            p.seekTo(0, 0)
            p.play()
        } else {
            _state.update { it.copy(playing = false, word = null) }
        }
    }

    private val timeUp = Runnable {
        clock.removeCallbacks(goOn)
        waiting = false
        player?.pause()
        _state.update { it.copy(stop = StopAfter.END, playing = false) }
    }

    /** The word that is heard now, while it plays. */
    private val follow = object : Runnable {
        override fun run() {
            val p = player ?: return
            val h = queue.getOrNull(p.currentMediaItemIndex)
            val word = when {
                h == null || h.isBasmala -> null
                h.word != null -> h.word
                else -> times?.of(h.surah, h.ayah)
                    ?.takeIf { p.duration != C.TIME_UNSET && it.fits(p.duration, book?.layout?.wordCount(h.surah, h.ayah) ?: 0) }?.wordAt(p.currentPosition)
            }
            if (word != _state.value.word) _state.update { it.copy(word = word) }
            if (p.isPlaying) clock.postDelayed(this, TICK)
        }
    }

    companion object {
        private const val RECITER = "reciter"
        private const val RECITER_AUDIO = "reciter_audio"
        private const val RECITER_NAME = "reciter_name"
        private const val SPEED = "speed"
        private const val TICK = 50L
        private const val MOST = 50L * 1024 * 1024

        @Volatile private var one: QuranVoice? = null
        private var cache: SimpleCache? = null

        @MainThread
        fun of(context: Context): QuranVoice = one ?: QuranVoice(context).also { one = it }

        /** The player when there is one; the service never makes it. */
        fun running(): QuranVoice? = one

        private fun cacheOf(app: Context): SimpleCache =
            cache ?: SimpleCache(File(app.cacheDir, "quran_voice"), LeastRecentlyUsedCacheEvictor(MOST), StandaloneDatabaseProvider(app)).also { cache = it }
    }
}
