package com.djape1.player

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var status: TextView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var album: TextView
    private lateinit var genre: TextView
    private lateinit var key: TextView
    private lateinit var air: TextView
    private lateinit var zone: TextView
    private lateinit var cover: ImageView
    private lateinit var coverBox: View
    private lateinit var play: Button
    private lateinit var volume: SeekBar
    private lateinit var invBox: View
    private lateinit var invInput: EditText
    private lateinit var audio: AudioManager

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var started = false
    private var lastCoverId: String? = null
    private var pendingPlay = false

    private val hubListener: () -> Unit = { renderPlayState() }

    private val pollTask = object : Runnable {
        override fun run() {
            val inv = Prefs.invite(this@MainActivity)
            if (inv != null) io.execute {
                try {
                    val info = Api.fetchNow(inv)
                    main.post { renderNow(info, inv) }
                } catch (e: ApiException) {
                    if (e.code == 403 || e.code == 404) main.post { renderInvalid() }
                } catch (e: Exception) {
                    // χωρίς δίκτυο: κρατάμε ό,τι δείχνει η οθόνη
                }
            }
            if (started) main.postDelayed(this, 4000)
        }
    }

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Η αναπαραγωγή δουλεύει και χωρίς άδεια ειδοποιήσεων· απλώς δεν θα φαίνεται η ειδοποίηση
            if (pendingPlay) { pendingPlay = false; startPlayback() }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        volumeControlStream = AudioManager.STREAM_MUSIC
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        status = findViewById(R.id.status)
        title = findViewById(R.id.title)
        artist = findViewById(R.id.artist)
        album = findViewById(R.id.album)
        genre = findViewById(R.id.genre)
        key = findViewById(R.id.key)
        air = findViewById(R.id.air)
        zone = findViewById(R.id.zone)
        cover = findViewById(R.id.cover)
        coverBox = findViewById(R.id.coverBox)
        play = findViewById(R.id.play)
        volume = findViewById(R.id.volume)
        invBox = findViewById(R.id.invBox)
        invInput = findViewById(R.id.invInput)

        findViewById<View>(R.id.theme).setOnClickListener {
            val dark = !Prefs.dark(this)
            Prefs.setDark(this, dark)
            AppCompatDelegate.setDefaultNightMode(
                if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
        play.setOnClickListener { onPlayClicked() }
        findViewById<View>(R.id.changeInv).setOnClickListener {
            invBox.visibility = if (invBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        findViewById<View>(R.id.saveInv).setOnClickListener { saveInvite() }

        volume.max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        volume.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        volume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) audio.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        handleIntent(intent)
        if (Prefs.invite(this) == null) invBox.visibility = View.VISIBLE
        renderPlayState()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** Άνοιγμα από σύνδεσμο πρόσκλησης (https://…/l/…): τον αποθηκεύουμε και είμαστε έτοιμοι. */
    private fun handleIntent(i: Intent?) {
        val data = i?.data?.toString() ?: return
        val inv = LinkParser.parse(data) ?: return
        Prefs.saveInvite(this, inv)
        invBox.visibility = View.GONE
        Toast.makeText(this, "Η πρόσκληση αποθηκεύτηκε", Toast.LENGTH_SHORT).show()
    }

    private fun saveInvite() {
        val inv = LinkParser.parse(invInput.text?.toString())
        if (inv == null) {
            Toast.makeText(this, "Ο σύνδεσμος δεν φαίνεται σωστός. Επικόλλησε ολόκληρο τον σύνδεσμο πρόσκλησης.", Toast.LENGTH_LONG).show()
            return
        }
        val changed = Prefs.invite(this) != inv
        Prefs.saveInvite(this, inv)
        if (changed && Hub.playing) stopService(Intent(this, PlayerService::class.java))
        invInput.setText("")
        invBox.visibility = View.GONE
        lastCoverId = null
        Toast.makeText(this, "Η πρόσκληση αποθηκεύτηκε", Toast.LENGTH_SHORT).show()
        main.removeCallbacks(pollTask); main.post(pollTask)
    }

    private fun onPlayClicked() {
        if (Hub.playing) {
            stopService(Intent(this, PlayerService::class.java))
            Hub.update(false, "Έτοιμο")
            return
        }
        if (Prefs.invite(this) == null) {
            invBox.visibility = View.VISIBLE
            Toast.makeText(this, "Πρόσθεσε πρώτα τον σύνδεσμο πρόσκλησης", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingPlay = true
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startPlayback()
    }

    private fun startPlayback() {
        Hub.update(true, "Σύνδεση…")
        ContextCompat.startForegroundService(this, Intent(this, PlayerService::class.java))
    }

    private fun renderPlayState() {
        play.text = if (Hub.playing) "❚❚  Στοπ" else "▶  Άκου τώρα"
        status.text = Hub.status
        status.setTextColor(ContextCompat.getColor(this, if (Hub.bad) R.color.warn else R.color.link))
    }

    private fun show(v: TextView, text: String?) {
        if (text.isNullOrBlank()) v.visibility = View.GONE else { v.text = text; v.visibility = View.VISIBLE }
    }

    private fun renderInvalid() {
        title.visibility = View.VISIBLE
        title.text = "Η πρόσκληση δεν ισχύει."
        listOf(artist, album, genre, key, air).forEach { it.visibility = View.GONE }
        coverBox.visibility = View.GONE
        Hub.update(false, "Η πρόσκληση δεν ισχύει", true)
    }

    private fun renderNow(info: NowInfo, inv: Invite) {
        air.visibility = if (info.onAir) View.VISIBLE else View.GONE
        if (!info.onAir) {
            title.visibility = View.VISIBLE
            title.text = "Ο σταθμός δεν εκπέμπει αυτή τη στιγμή"
            listOf(artist, album, genre, key).forEach { it.visibility = View.GONE }
            coverBox.visibility = View.GONE
            zone.text = ""
            return
        }
        val jingle = info.genre == "Jingle"
        if (info.title == null) title.visibility = View.GONE else { title.visibility = View.VISIBLE; title.text = info.title.ifBlank { "—" } }
        show(artist, if (jingle) null else info.artist)
        show(album, if (jingle) null else info.album)
        show(genre, info.genre)
        if (info.keyText != null) {
            key.text = info.keyText
            val bg = GradientDrawable()
            bg.cornerRadius = 999f
            bg.setColor(ColorUtils.HSLToColor(floatArrayOf(info.keyHue, 0.55f, 0.38f)))
            key.background = bg
            key.visibility = View.VISIBLE
        } else key.visibility = View.GONE
        zone.text = info.zone ?: ""
        if (info.hasCover) {
            if (lastCoverId != info.id) {
                lastCoverId = info.id
                io.execute {
                    val b: Bitmap? = try { Api.fetchCover(inv, info.id) } catch (e: Exception) { null }
                    main.post {
                        if (lastCoverId == info.id) {
                            if (b != null) { cover.setImageBitmap(b); coverBox.visibility = View.VISIBLE }
                            else coverBox.visibility = View.GONE
                        }
                    }
                }
            }
        } else {
            lastCoverId = null
            coverBox.visibility = View.GONE
        }
    }

    override fun onStart() {
        super.onStart()
        started = true
        Hub.listeners.add(hubListener)
        renderPlayState()
        volume.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        main.removeCallbacks(pollTask)
        main.post(pollTask)
    }

    override fun onStop() {
        started = false
        Hub.listeners.remove(hubListener)
        main.removeCallbacks(pollTask)
        super.onStop()
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }
}
