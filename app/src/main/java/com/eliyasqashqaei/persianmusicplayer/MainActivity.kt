package com.eliyasqashqaei.persianmusicplayer

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
import androidx.media3.exoplayer.ExoPlayer
import java.util.Locale

private data class Track(
    val id: Long, val title: String, val artist: String, val album: String,
    val duration: Long, val uri: Uri, val folder: String
)

class MainActivity : AppCompatActivity() {
    private lateinit var player: ExoPlayer
    private lateinit var list: LinearLayout
    private lateinit var miniTitle: TextView
    private lateinit var playPause: TextView
    private lateinit var seek: SeekBar
    private lateinit var clock: TextView
    private lateinit var search: EditText
    private val songs = mutableListOf<Track>()
    private var activeIndex = -1
    private var section = "آهنگ‌ها"
    private val bg = Color.rgb(16, 16, 20)
    private val panel = Color.rgb(27, 27, 35)
    private val accent = Color.rgb(139, 92, 246)
    private val muted = Color.rgb(165, 165, 179)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        makeUi()
        if (hasPermission()) scanAudio() else askPermission()
    }

    private fun hasPermission(): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    }

    private fun askPermission() {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        ActivityCompat.requestPermissions(this, arrayOf(p), 7)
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
        val heading = TextView(this).apply {
            text = "موسیقی من"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.RIGHT
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        root.addView(heading, full())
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

        val navScroll = HorizontalScrollViewCompat(this)
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("اخیراً پخش‌شده", "آهنگ‌ها", "خواننده‌ها", "آلبوم‌ها", "پلی‌لیست‌ها", "پوشه‌ها").forEach { name ->
            val tab = TextView(this).apply {
                text = name
                textSize = 12f
                setTextColor(Color.WHITE)
                setPadding(dp(12), dp(11), dp(12), dp(11))
                setBackgroundColor(if (name == section) accent else panel)
                setOnClickListener { section = name; render() }
            }
            nav.addView(tab, LinearLayout.LayoutParams(-2, dp(42)).apply { marginEnd = dp(7) })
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
        miniTitle = label("هنوز آهنگی پخش نشده", 13f, Color.WHITE)
        miniTitle.gravity = Gravity.CENTER
        playerPanel.addView(miniTitle, full())
        seek = SeekBar(this).apply {
            max = 1000
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            thumbTintList = android.content.res.ColorStateList.valueOf(accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser && player.duration > 0) clock.text = time(player.duration * p / 1000) + " / " + time(player.duration)
                }
                override fun onStartTrackingTouch(b: SeekBar?) {}
                override fun onStopTrackingTouch(b: SeekBar?) { if (player.duration > 0) player.seekTo(player.duration * (b?.progress ?: 0) / 1000) }
            })
        }
        playerPanel.addView(seek, full())
        val buttons = LinearLayout(this).apply { gravity = Gravity.CENTER }
        buttons.addView(action("قبلی") { skip(-1) }, weighted())
        playPause = action("پخش") { toggle() }
        buttons.addView(playPause, weighted())
        buttons.addView(action("بعدی") { skip(1) }, weighted())
        playerPanel.addView(buttons, full())
        clock = label("00:00 / 00:00", 11f, muted).apply { gravity = Gravity.CENTER }
        playerPanel.addView(clock, full())
        root.addView(playerPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        setContentView(root)
    }

    private fun scanAudio() {
        songs.clear()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATA)
        contentResolver.query(collection, columns, MediaStore.Audio.Media.IS_MUSIC + " != 0", null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val duration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val data = c.getColumnIndex(MediaStore.Audio.Media.DATA)
            while (c.moveToNext()) {
                val path = if (data >= 0) c.getString(data).orEmpty() else ""
                if (excluded(path)) continue
                val songId = c.getLong(id)
                songs.add(Track(songId, c.getString(title) ?: "بدون نام", c.getString(artist) ?: "خواننده نامشخص",
                    c.getString(album) ?: "", c.getLong(duration), ContentUris.withAppendedId(collection, songId),
                    path.substringBeforeLast("/", "موسیقی")))
            }
        }
        render()
    }

    private fun excluded(path: String): Boolean {
        val p = path.lowercase(Locale.ROOT).replace('\\', '/')
        return listOf("/android/", "/telegram/", "/whatsapp/", "/messenger/", "/instagram/", "/snapchat/").any { p.contains(it) }
    }

    private fun render() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val q = if (::search.isInitialized) search.text.toString().trim() else ""
        val matches = songs.filter { it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) }
        val display = when (section) {
            "خواننده‌ها" -> matches.distinctBy { it.artist }.map { it.copy(title = it.artist, artist = "خواننده") }
            "آلبوم‌ها" -> matches.filter { it.album.isNotBlank() }.distinctBy { it.album }.map { it.copy(title = it.album) }
            "پوشه‌ها" -> matches.distinctBy { it.folder }.map { it.copy(title = it.folder.substringAfterLast('/'), artist = "پوشه موسیقی") }
            "اخیراً پخش‌شده" -> matches.filter { it.id == player.currentMediaItem?.mediaId?.toLongOrNull() }
            else -> matches
        }
        if (songs.isEmpty()) { message("هنوز موسیقی‌ای در حافظه گوشی پیدا نشده است."); return }
        if (display.isEmpty()) { message("موردی برای نمایش وجود ندارد."); return }
        display.forEach { song ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(13), dp(12), dp(13), dp(12))
                setBackgroundColor(panel)
                setOnClickListener {
                    val index = songs.indexOfFirst { it.id == song.id }
                    if (index >= 0) play(index)
                }
                setOnLongClickListener { showMenu(it); true }
            }
            row.addView(label(song.title, 15f, Color.WHITE), full())
            row.addView(label(song.artist + "  •  " + time(song.duration), 12f, muted), full())
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
        }
    }

    private fun showMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("افزودن به پلی‌لیست")
            setOnMenuItemClickListener {
                Toast.makeText(this@MainActivity, "قابلیت پلی‌لیست در مرحله بعد اضافه می‌شود.", Toast.LENGTH_SHORT).show()
                true
            }
            show()
        }
    }

    private fun play(index: Int) {
        if (index !in songs.indices) return
        activeIndex = index
        val song = songs[index]
        player.setMediaItem(MediaItem.Builder().setUri(song.uri).setMediaId(song.id.toString()).build())
        player.prepare()
        player.play()
        miniTitle.text = song.title + " — " + song.artist
        playPause.text = "مکث"
        clock.text = "00:00 / " + time(song.duration)
        render()
    }

    private fun toggle() {
        if (player.mediaItemCount == 0) { if (songs.isNotEmpty()) play(0); return }
        if (player.isPlaying) { player.pause(); playPause.text = "پخش" }
        else { player.play(); playPause.text = "مکث" }
    }

    private fun skip(delta: Int) {
        if (songs.isEmpty()) return
        val next = if (activeIndex < 0) 0 else (activeIndex + delta + songs.size) % songs.size
        play(next)
    }

    private fun time(ms: Long): String {
        val sec = ms.coerceAtLeast(0) / 1000
        return String.format(Locale.ROOT, "%02d:%02d", sec / 60, sec % 60)
    }

    private fun message(value: String) {
        list.addView(label(value, 14f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(40), dp(16), dp(40))
        }, full())
    }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); gravity = Gravity.RIGHT
    }

    private fun action(value: String, click: () -> Unit) = label(value, 14f, Color.WHITE).apply {
        gravity = Gravity.CENTER; setPadding(dp(12), dp(10), dp(12), dp(10)); setOnClickListener { click() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun full() = LinearLayout.LayoutParams(-1, -2)
    private fun weighted() = LinearLayout.LayoutParams(0, -2, 1f)

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}

private class HorizontalScrollViewCompat(context: android.content.Context) : android.widget.HorizontalScrollView(context) {
    init { isHorizontalScrollBarEnabled = false }
}
