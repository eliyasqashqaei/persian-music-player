package com.eliyasqashqaei.persianmusicplayer

import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import java.util.Locale

private data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val uri: Uri,
    val folder: String
)

class MainActivity : AppCompatActivity() {
    private lateinit var list: LinearLayout
    private lateinit var miniTitle: TextView
    private lateinit var playPause: TextView
    private lateinit var seek: SeekBar
    private lateinit var clock: TextView
    private lateinit var search: EditText
    private val songs = mutableListOf<Track>()
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var section = "آهنگ‌ها"
    private val handler = Handler(Looper.getMainLooper())
    private val bg = Color.rgb(16, 16, 20)
    private val panel = Color.rgb(27, 27, 35)
    private val accent = Color.rgb(139, 92, 246)
    private val muted = Color.rgb(165, 165, 179)

    private val progressTask = object : Runnable {
        override fun run() {
            val p = controller
            if (p != null && p.mediaItemCount > 0) {
                val duration = p.duration.takeIf { it > 0 } ?: 0L
                val position = p.currentPosition.coerceAtLeast(0)
                if (!seek.isPressed && duration > 0) seek.progress = ((position * 1000) / duration).toInt().coerceIn(0, 1000)
                if (!seek.isPressed) clock.text = time(position) + " / " + time(duration)
            }
            handler.postDelayed(this, 500)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playPause.text = if (isPlaying) "مکث" else "پخش"
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val p = controller ?: return
            val index = p.currentMediaItemIndex
            if (index in songs.indices) {
                val track = songs[index]
                miniTitle.text = track.title + " — " + track.artist
                clock.text = "00:00 / " + time(track.duration)
                render()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) playPause.text = "پخش"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        makeUi()
        connectPlaybackService()
        if (hasAudioPermission()) scanAudio() else askAudioPermission()
    }

    private fun connectPlaybackService() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture?.addListener({
            try {
                controller = controllerFuture?.get()
                controller?.addListener(playerListener)
                syncPlayerUi()
            } catch (_: Exception) {
                Toast.makeText(this, "اتصال به سرویس پخش انجام نشد.", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun syncPlayerUi() {
        val p = controller ?: return
        val index = p.currentMediaItemIndex
        if (index in songs.indices) {
            miniTitle.text = songs[index].title + " — " + songs[index].artist
        }
        playPause.text = if (p.isPlaying) "مکث" else "پخش"
    }

    private fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun askAudioPermission() {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        ActivityCompat.requestPermissions(this, arrayOf(permission), 7)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 7 && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) scanAudio()
        else if (requestCode == 7) Toast.makeText(this, "برای پیدا کردن آهنگ‌ها اجازه دسترسی به فایل‌های صوتی لازم است.", Toast.LENGTH_LONG).show()
    }

    private fun makeUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(10))
            setBackgroundColor(bg)
        }
        root.addView(label("موسیقی من", 25f, Color.WHITE).apply {
            setTypeface(null, android.graphics.Typeface.BOLD)
        }, full())

        search = EditText(this).apply {
            hint = "جست‌وجوی آهنگ یا خواننده"
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setPadding(dp(12), 0, dp(12), 0)
            setBackgroundColor(panel)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) })

        val navScroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("اخیراً پخش‌شده", "آهنگ‌ها", "خواننده‌ها", "آلبوم‌ها", "پلی‌لیست‌ها", "پوشه‌ها").forEach { name ->
            nav.addView(label(name, 12f, Color.WHITE).apply {
                setPadding(dp(12), dp(11), dp(12), dp(11))
                setBackgroundColor(if (name == section) accent else panel)
                setOnClickListener { section = name; render() }
            }, LinearLayout.LayoutParams(-2, dp(42)).apply { marginEnd = dp(7) })
        }
        navScroll.addView(nav)
        root.addView(navScroll, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) })

        val scroller = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(10)) }
        scroller.addView(list)
        root.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))

        val playerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(panel)
        }
        miniTitle = label("هنوز آهنگی پخش نشده", 13f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            setOnClickListener { openNowPlaying() }
        }
        playerPanel.addView(miniTitle, full())
        seek = SeekBar(this).apply {
            max = 1000
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            thumbTintList = android.content.res.ColorStateList.valueOf(accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val duration = controller?.duration ?: 0L
                    if (fromUser && duration > 0) clock.text = time(duration * progress / 1000) + " / " + time(duration)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {
                    val p = controller ?: return
                    if (p.duration > 0) p.seekTo(p.duration * (bar?.progress ?: 0) / 1000)
                }
            })
        }
        playerPanel.addView(seek, full())
        val buttons = LinearLayout(this).apply { gravity = Gravity.CENTER }
        buttons.addView(action("قبلی") { controller?.seekToPreviousMediaItem() }, weighted())
        playPause = action("پخش") { togglePlayback() }
        buttons.addView(playPause, weighted())
        buttons.addView(action("بعدی") { controller?.seekToNextMediaItem() }, weighted())
        playerPanel.addView(buttons, full())
        clock = label("00:00 / 00:00", 11f, muted).apply { gravity = Gravity.CENTER }
        playerPanel.addView(clock, full())
        root.addView(playerPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        setContentView(root)
    }

    private fun scanAudio() {
        songs.clear()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATA
        )
        contentResolver.query(
            collection, columns, MediaStore.Audio.Media.IS_MUSIC + " != 0",
            null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            while (cursor.moveToNext()) {
                val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                if (isExcludedPath(path)) continue
                val id = cursor.getLong(idCol)
                songs.add(Track(
                    id,
                    cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "بدون نام",
                    cursor.getString(artistCol)?.takeIf { it.isNotBlank() } ?: "خواننده نامشخص",
                    cursor.getString(albumCol).orEmpty(),
                    cursor.getLong(durationCol),
                    ContentUris.withAppendedId(collection, id),
                    path.substringBeforeLast("/", "موسیقی")
                ))
            }
        }
        render()
    }

    private fun isExcludedPath(path: String): Boolean {
        val normalized = path.lowercase(Locale.ROOT).replace('\\', '/')
        return listOf("/android/", "/telegram/", "/whatsapp/", "/messenger/", "/instagram/", "/snapchat/")
            .any { normalized.contains(it) }
    }

    private fun render() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val query = search.text.toString().trim()
        val matches = songs.filter {
            it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
        }
        val display = when (section) {
            "خواننده‌ها" -> matches.distinctBy { it.artist }.map { it.copy(title = it.artist, artist = "خواننده") }
            "آلبوم‌ها" -> matches.filter { it.album.isNotBlank() }.distinctBy { it.album }.map { it.copy(title = it.album) }
            "پوشه‌ها" -> matches.distinctBy { it.folder }.map { it.copy(title = it.folder.substringAfterLast('/'), artist = "پوشه موسیقی") }
            "اخیراً پخش‌شده" -> {
                val currentId = controller?.currentMediaItem?.mediaId?.toLongOrNull()
                matches.filter { it.id == currentId }
            }
            else -> matches
        }
        if (songs.isEmpty()) { showMessage("هنوز موسیقی‌ای در حافظه گوشی پیدا نشده است."); return }
        if (display.isEmpty()) { showMessage("موردی برای نمایش وجود ندارد."); return }
        display.forEach { track ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(13), dp(12), dp(13), dp(12))
                setBackgroundColor(panel)
                setOnClickListener {
                    val index = songs.indexOfFirst { it.id == track.id }
                    if (index >= 0) playQueue(index)
                }
                setOnLongClickListener { showTrackMenu(it); true }
            }
            row.addView(label(track.title, 15f, Color.WHITE), full())
            row.addView(label(track.artist + "  •  " + time(track.duration), 12f, muted), full())
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
        }
    }

    private fun playQueue(index: Int) {
        val p = controller
        if (p == null) {
            Toast.makeText(this, "سرویس پخش هنوز آماده نیست؛ دوباره امتحان کن.", Toast.LENGTH_SHORT).show()
            return
        }
        val items = songs.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(track.uri)
                .setMediaMetadata(MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .build())
                .build()
        }
        p.setMediaItems(items, index, 0L)
        p.prepare()
        p.play()
        syncPlayerUi()
    }

    private fun togglePlayback() {
        val p = controller ?: return
        if (p.mediaItemCount == 0) {
            if (songs.isNotEmpty()) playQueue(0)
        } else if (p.isPlaying) p.pause() else p.play()
    }

    private fun showTrackMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("افزودن به پلی‌لیست")
            setOnMenuItemClickListener {
                Toast.makeText(this@MainActivity, "ساخت و مدیریت پلی‌لیست در مرحله بعد اضافه می‌شود.", Toast.LENGTH_SHORT).show()
                true
            }
            show()
        }
    }

    private fun openNowPlaying() {
        val p = controller ?: return
        if (p.currentMediaItem == null) return
        val track = songs.getOrNull(p.currentMediaItemIndex) ?: return
        val dialog = android.app.Dialog(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(30), dp(24), dp(24))
            setBackgroundColor(bg)
        }
        val artwork = TextView(this).apply {
            text = "♫"
            textSize = 84f
            gravity = Gravity.CENTER
            setTextColor(accent)
            setBackgroundColor(panel)
        }
        box.addView(artwork, LinearLayout.LayoutParams(-1, dp(250)))
        box.addView(label(track.title, 21f, Color.WHITE).apply { gravity = Gravity.CENTER; setPadding(0, dp(22), 0, dp(5)) }, full())
        box.addView(label(track.artist, 14f, muted).apply { gravity = Gravity.CENTER }, full())
        box.addView(label("متن ترانه موجود نیست", 14f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(28), 0, dp(24))
        }, full())
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
        controls.addView(action("قبلی") { p.seekToPreviousMediaItem() }, weighted())
        controls.addView(action(if (p.isPlaying) "مکث" else "پخش") {
            if (p.isPlaying) p.pause() else p.play()
            dialog.dismiss()
        }, weighted())
        controls.addView(action("بعدی") { p.seekToNextMediaItem() }, weighted())
        box.addView(controls, full())
        dialog.setContentView(box)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setLayout(
            android.view.WindowManager.LayoutParams.MATCH_PARENT,
            android.view.WindowManager.LayoutParams.MATCH_PARENT
        )
    }

    private fun showMessage(message: String) {
        list.addView(label(message, 14f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(40), dp(16), dp(40))
        }, full())
    }

    private fun time(ms: Long): String {
        val seconds = ms.coerceAtLeast(0) / 1000
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        gravity = Gravity.RIGHT
    }

    private fun action(value: String, click: () -> Unit) = label(value, 14f, Color.WHITE).apply {
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(10), dp(12), dp(10))
        setOnClickListener { click() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun full() = LinearLayout.LayoutParams(-1, -2)
    private fun weighted() = LinearLayout.LayoutParams(0, -2, 1f)

    override fun onStart() {
        super.onStart()
        handler.post(progressTask)
    }

    override fun onStop() {
        handler.removeCallbacks(progressTask)
        super.onStop()
    }

    override fun onDestroy() {
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onDestroy()
    }
}
