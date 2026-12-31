package com.example.boogleapp

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.AbsListView
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var gridView: GridView
    private lateinit var listView: ListView
    private lateinit var timerText: TextView
    private lateinit var solveButton: Button

    /** Settings currently applied to the board/timer; compared with the stored ones in onResume. */
    private lateinit var settings: GameSettings

    /** Size of the board currently displayed (differs from settings until onResume applies them). */
    private var gridSize = 4
    /** gridSize × gridSize letters, row by row. */
    private var gridLetters = arrayOf<String>()

    private var solveJob: Job? = null
    private var wordsFound = arrayOf<String>()
    private var solved = false

    private var countDown: CountDownTimer? = null
    /** elapsedRealtime() at which the running timer ends; 0 when the timer is idle. */
    private var timerEndAt = 0L
    private var timerFinished = false

    // ---- Lifecycle ----

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        applySystemBarInsets(toolbar)
        setSupportActionBar(toolbar)

        gridView = findViewById(R.id.letterGrid)
        listView = findViewById(R.id.listWords)
        timerText = findViewById(R.id.timerText)
        solveButton = findViewById(R.id.button2)

        // The grid's size settles after the first layout (system bar insets, rotation): resize the cells.
        gridView.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) gridView.post { refreshGridCells() }
        }

        // Start loading the dictionary now (once per process) so that "Solve" is instant.
        lifecycleScope.launch(Dispatchers.IO) { Dictionary.get(applicationContext) }

        settings = GameSettings.load(this)

        val letters = savedInstanceState?.getStringArray(STATE_GRID_LETTERS)
        if (savedInstanceState != null && letters != null) {
            gridSize = savedInstanceState.getInt(STATE_GRID_SIZE, settings.boardSize)
            gridLetters = letters
            wordsFound = savedInstanceState.getStringArray(STATE_WORDS_FOUND) ?: arrayOf()
            solved = savedInstanceState.getBoolean(STATE_SOLVED)
            showGrid()
            showSolutions()
            timerEndAt = savedInstanceState.getLong(STATE_TIMER_END_AT)
            timerFinished = savedInstanceState.getBoolean(STATE_TIMER_FINISHED)
            restoreTimer()
        } else {
            gridSize = settings.boardSize
            newGrid()
            resetTimer()
        }
    }

    override fun onResume() {
        super.onResume()
        // Apply changes made in the settings screen.
        val old = settings
        settings = GameSettings.load(this)
        if (settings.boardSize != gridSize) {
            gridSize = settings.boardSize
            newGrid()
        } else if (solved && (settings.minWordLength != old.minWordLength ||
                    settings.returnLetters != old.returnLetters ||
                    settings.goThroughEdges != old.goThroughEdges)
        ) {
            solveGrid()
        }
        if (settings.timerSeconds != old.timerSeconds && timerEndAt == 0L && !timerFinished) {
            resetTimer()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_GRID_SIZE, gridSize)
        outState.putStringArray(STATE_GRID_LETTERS, gridLetters)
        outState.putStringArray(STATE_WORDS_FOUND, wordsFound)
        outState.putBoolean(STATE_SOLVED, solved)
        outState.putLong(STATE_TIMER_END_AT, timerEndAt)
        outState.putBoolean(STATE_TIMER_FINISHED, timerFinished)
    }

    override fun onDestroy() {
        countDown?.cancel()
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menubar, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_settings) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    // ---- Buttons (android:onClick in the layouts) ----

    fun onClickGenerate(view: View) = newGrid()

    fun onClickSolve(view: View) = solveGrid()

    fun onClickTimer(view: View) {
        if (timerEndAt != 0L || timerFinished) {
            resetTimer()
        } else {
            timerEndAt = SystemClock.elapsedRealtime() + settings.timerSeconds * 1000
            restoreTimer()
        }
    }

    // ---- Grid ----

    private fun newGrid() {
        solveJob?.cancel()
        gridLetters = rollDice(gridSize)
        showGrid()
        clearSolutions()
    }

    private fun showGrid() {
        gridView.numColumns = gridSize
        refreshGridCells()
    }

    /** (Re)creates the grid cells; their size depends on the grid's measured size. */
    private fun refreshGridCells() {
        if (gridView.width > 0 && gridView.height > 0) {
            gridView.adapter = LetterGridAdapter(this, gridLetters)
        }
    }

    /** Grid cells: square, sized from the space the grid has, letter scaled to the cell. */
    private inner class LetterGridAdapter(
        private val context: Context,
        private val letters: Array<String>,
    ) : BaseAdapter() {
        private val cellSize = (minOf(gridView.width, gridView.height) / gridSize).coerceAtLeast(1)

        override fun getCount(): Int = letters.size
        override fun getItem(position: Int): Any = letters[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView
                ?: LayoutInflater.from(context).inflate(R.layout.mytextview, parent, false)
            view.layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cellSize)
            val letter = view.findViewById<TextView>(R.id.letter)
            letter.text = letters[position]
            letter.setTextSize(TypedValue.COMPLEX_UNIT_PX, cellSize * 0.6f)
            return view
        }
    }

    // ---- Solver ----

    private fun solveGrid() {
        solveJob?.cancel()
        val grid = gridLetters.clone()
        val size = gridSize
        val rules = settings
        solveButton.isEnabled = false
        solveJob = lifecycleScope.launch {
            try {
                val words = withContext(Dispatchers.Default) {
                    val dictionary = Dictionary.get(applicationContext)
                    Solver(
                        dictionary, grid, size, rules.minWordLength,
                        rules.returnLetters, rules.goThroughEdges
                    ).solve()
                }
                wordsFound = words.toTypedArray()
                solved = true
                showSolutions()
            } finally {
                solveButton.isEnabled = true
            }
        }
    }

    private fun showSolutions() {
        listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, wordsFound)
        supportActionBar?.subtitle =
            if (solved) resources.getQuantityString(R.plurals.words_found, wordsFound.size, wordsFound.size)
            else null
    }

    private fun clearSolutions() {
        wordsFound = arrayOf()
        solved = false
        showSolutions()
    }

    // ---- Timer ----

    /** Stops the timer and shows the full configured time. */
    private fun resetTimer() {
        countDown?.cancel()
        countDown = null
        timerEndAt = 0L
        timerFinished = false
        showTime(settings.timerSeconds * 1000)
        updateKeepScreenOn()
    }

    /** Displays the timer state from timerEndAt / timerFinished, (re)starting the countdown if running. */
    private fun restoreTimer() {
        countDown?.cancel()
        countDown = null
        val remaining = timerEndAt - SystemClock.elapsedRealtime()
        when {
            timerFinished -> timerText.setText(R.string.timer_stop)
            timerEndAt == 0L -> showTime(settings.timerSeconds * 1000)
            // Ended while the activity was being recreated: no late vibration.
            remaining <= 0 -> onTimerFinished(vibrate = false)
            else -> {
                showTime(remaining)
                countDown = object : CountDownTimer(remaining, 250) {
                    override fun onTick(millisUntilFinished: Long) = showTime(millisUntilFinished)
                    override fun onFinish() = onTimerFinished(vibrate = true)
                }.start()
            }
        }
        updateKeepScreenOn()
    }

    private fun onTimerFinished(vibrate: Boolean) {
        countDown = null
        timerEndAt = 0L
        timerFinished = true
        timerText.setText(R.string.timer_stop)
        updateKeepScreenOn()
        if (vibrate) vibrate()
    }

    private fun showTime(millis: Long) {
        val totalSeconds = (millis + 999) / 1000 // round up, so the display reaches 0:00 only at the end
        timerText.text = String.format(Locale.ROOT, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
    }

    /** Keeps the screen on while the timer runs. */
    private fun updateKeepScreenOn() {
        if (timerEndAt != 0L) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (!vibrator.hasVibrator()) return
        // Mark it as an alarm: vibrations without a usage count as touch feedback and are
        // dropped when the user turned touch vibration off (seen on a Xiaomi, Android 16).
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            VibrationEffect.createWaveform(VIBRATION_PATTERN, -1)
        } else null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect!!, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audio = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, audio)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(VIBRATION_PATTERN, -1)
        }
    }

    companion object {
        private const val STATE_GRID_SIZE = "gridSize"
        private const val STATE_GRID_LETTERS = "gridLetters"
        private const val STATE_WORDS_FOUND = "wordsFound"
        private const val STATE_SOLVED = "solved"
        private const val STATE_TIMER_END_AT = "timerEndAt"
        private const val STATE_TIMER_FINISHED = "timerFinished"

        /** Off/on durations in ms: two buzzes. */
        private val VIBRATION_PATTERN = longArrayOf(0, 400, 200, 400)

        /** 16 dice for a 4×4 board. */
        private val DICE_4 = listOf(
            "AAEIOT", "ABILRT", "ABJMOQ", "ACDEMP", "ACELRS", "ADENVZ", "AFIORX", "AIMORS",
            "DENOST", "EEFHIS", "EGINTV", "EGLNUY", "EHINRS", "EILRUW", "EKNOTU", "ELPSTU",
        )

        /** 25 dice for a 5×5 board. */
        private val DICE_5 = listOf(
            "MDNSNH", "GFSTEY", "LMTRXS", "TTRSCH", "BMLNDL", "TMRDBT", "EIUEAO", "RLXSSB",
            "NAATEQ", "TCJFSH", "IEEAOA", "NDHSNM", "IAAIEO", "OEUEIA", "LCPRJS", "DSTLSM",
            "NKLPFN", "DWRNLP", "RZNNTQ", "RGLRVF", "RVCGRT", "IIOEAE", "EUIAEO", "UIAEOA",
            "NSEVAE",
        )

        /**
         * Rolls a size × size board. 4×4 and 5×5 use their dice set, each die once, in random
         * positions; other sizes roll random dice from the 4×4 set.
         */
        fun rollDice(size: Int): Array<String> {
            val dice = when (size) {
                4 -> DICE_4.shuffled()
                5 -> DICE_5.shuffled()
                else -> List(size * size) { DICE_4.random() }
            }
            return Array(size * size) { dice[it].random().toString() }
        }
    }
}
