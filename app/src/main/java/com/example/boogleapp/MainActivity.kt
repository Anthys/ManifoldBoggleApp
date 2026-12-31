package com.example.boogleapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.util.TypedValue
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale


class MainActivity : AppCompatActivity() {

    lateinit var gridView: GridView;
    lateinit var listView: ListView;
    lateinit var toolbar: Toolbar;
    lateinit var timerText: TextView;

    val diceSet = arrayOf(
        "AAEIOT",
        "ABILRT",
        "ABJMOQ",
        "ACDEMP",
        "ACELRS",
        "ADENVZ",
        "AFIORX",
        "AIMORS",
        "DENOST",
        "EEFHIS",
        "EGINTV",
        "EGLNUY",
        "EHINRS",
        "EILRUW",
        "EKNOTU",
        "ELPSTU"
    )

    val diceSet5 = arrayOf(
        "MDNSNH",
        "GFSTEY",
        "LMTRXS",
        "TTRSCH",
        "BMLNDL",
        "TMRDBT",
        "EIUEAO",
        "RLXSSB",
        "NAATEQ",
        "TCJFSH",
        "IEEAOA",
        "NDHSNM",
        "IAAIEO",
        "OEUEIA",
        "LCPRJS",
        "DSTLSM",
        "NKLPFN",
        "DWRNLP",
        "RZNNTQ",
        "RGLRVF",
        "RVCGRT",
        "IIOEAE",
        "EUIAEO",
        "UIAEOA",
        "NSEVAE"
    )

    private var letterGridValues = arrayOf(
        "A", "B", "C", "D",
        "A", "B", "C", "D",
        "A", "B", "C", "D",
        "A", "B", "C", "D",
    )

    private var testGrid = arrayOf(
        "N", "L", "Y", "A",
        "F", "O", "U", "H",
        "I", "O", "N", "D",
        "A", "Q", "V", "T"
    )

    private lateinit var solveButton: Button
    private var solveJob: Job? = null
    private var wordsFound = arrayOf<String>()
    private var solved = false

    /** Settings currently applied to the board/timer; compared with stored ones in onResume. */
    private lateinit var settings: GameSettings
    /** Size of the board currently displayed (may differ from settings until onResume applies them). */
    private var gridSize = 4

    private var countDown: CountDownTimer? = null
    /** elapsedRealtime() at which the running timer ends; 0 when the timer is idle. */
    private var timerEndAt = 0L
    private var timerFinished = false

    /** Grid cells: square, sized from the space the grid has, letter scaled to the cell. */
    inner class MyAdapter(private val context: Context, private val letters: Array<String>) : BaseAdapter() {
        private val cellSize = (minOf(gridView.width, gridView.height) / gridSize).coerceAtLeast(1)

        override fun getCount(): Int = letters.size
        override fun getItem(position: Int): Any = letters[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context).inflate(R.layout.mytextview, parent, false)
            view.layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cellSize)
            val letter = view.findViewById<TextView>(R.id.letter)
            letter.text = letters[position]
            letter.setTextSize(TypedValue.COMPLEX_UNIT_PX, cellSize * 0.6f)
            return view
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("gridSize", gridSize)
        outState.putStringArray("gridLetters", letterGridValues)
        outState.putStringArray("wordsFound", wordsFound)
        outState.putBoolean("solved", solved)
        outState.putLong("timerEndAt", timerEndAt)
        outState.putBoolean("timerFinished", timerFinished)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applySystemBarInsets(findViewById(R.id.toolbar))

        settings = GameSettings.load(this)
        setupAll()

        val letters = savedInstanceState?.getStringArray("gridLetters")
        if (savedInstanceState != null && letters != null) {
            gridSize = savedInstanceState.getInt("gridSize", settings.boardSize)
            letterGridValues = letters
            wordsFound = savedInstanceState.getStringArray("wordsFound") ?: arrayOf()
            solved = savedInstanceState.getBoolean("solved")
            show_grid()
            show_solutions()
            timerEndAt = savedInstanceState.getLong("timerEndAt")
            timerFinished = savedInstanceState.getBoolean("timerFinished")
            restoreTimer()
        } else {
            gridSize = settings.boardSize
            reset_grid()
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
            reset_grid()
        } else if (solved && (settings.minWordLength != old.minWordLength ||
                    settings.returnLetters != old.returnLetters ||
                    settings.goThroughEdges != old.goThroughEdges)) {
            solve_grid()
        }
        if (settings.timerSeconds != old.timerSeconds && timerEndAt == 0L && !timerFinished) {
            resetTimer()
        }
    }

    override fun onDestroy() {
        countDown?.cancel()
        super.onDestroy()
    }

    fun setupAll(){
        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        gridView = findViewById(R.id.letterGrid);
        listView = findViewById(R.id.listWords);
        timerText = findViewById(R.id.timerText)

        solveButton = findViewById(R.id.button2)
        // The grid's size settles after the first layout (system bar insets, rotation): resize the cells.
        gridView.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) gridView.post { refreshGridCells() }
        }

        // Start loading the dictionary now (once per process) so that "Solve" is instant.
        lifecycleScope.launch(Dispatchers.IO) { Dictionary.get(applicationContext) }
    }

    fun reset_grid(){
        solveJob?.cancel()
        generate_grid()
        show_grid()
        clear_list_view()
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menubar,menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_settings) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    fun generate_grid(){
        diceSet.shuffle()
        letterGridValues = Array(gridSize*gridSize){"0"}
        if (gridSize == 4){
            for (i in letterGridValues.indices){
                letterGridValues[i] = diceSet[i].random().toString()
            }
        }else if (gridSize==5){
            diceSet5.shuffle()
            for (i in letterGridValues.indices){
                letterGridValues[i] = diceSet5[i].random().toString()
            }
        }else{
            for (i in letterGridValues.indices){
                letterGridValues[i] = diceSet.random().random().toString()
            }
        }
    }

    fun show_grid(){
        gridView.numColumns = gridSize
        refreshGridCells()
    }

    /** (Re)creates the grid cells; their size depends on the grid's measured size. */
    private fun refreshGridCells() {
        if (gridView.width > 0 && gridView.height > 0) {
            gridView.adapter = MyAdapter(this, letterGridValues)
        }
    }

    fun onClickGenerate(view: View){
        reset_grid()
    }

    fun onClickSolve(view: View){
        solve_grid()
    }

    // ---- Timer ----

    fun onClickTimer(view: View) {
        if (timerEndAt != 0L || timerFinished) {
            resetTimer()
        } else {
            timerEndAt = SystemClock.elapsedRealtime() + settings.timerSeconds * 1000
            restoreTimer()
        }
    }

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
            remaining <= 0 -> onTimerFinished()
            else -> {
                showTime(remaining)
                countDown = object : CountDownTimer(remaining, 250) {
                    override fun onTick(millisUntilFinished: Long) = showTime(millisUntilFinished)
                    override fun onFinish() = onTimerFinished()
                }.start()
            }
        }
        updateKeepScreenOn()
    }

    private fun onTimerFinished() {
        countDown = null
        timerEndAt = 0L
        timerFinished = true
        timerText.setText(R.string.timer_stop)
        updateKeepScreenOn()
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

    // ---- Solver ----

    fun solve_grid() {
        solveJob?.cancel()
        val grid = letterGridValues.clone()
        val size = gridSize
        val rules = settings
        solveButton.isEnabled = false
        solveJob = lifecycleScope.launch {
            try {
                val words = withContext(Dispatchers.Default) {
                    val dictionary = Dictionary.get(applicationContext)
                    Solver(dictionary, grid, size, rules.minWordLength,
                        rules.returnLetters, rules.goThroughEdges).solve()
                }
                wordsFound = words.toTypedArray()
                solved = true
                show_solutions()
            } finally {
                solveButton.isEnabled = true
            }
        }
    }

    fun show_solutions(){
        listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, wordsFound)
        supportActionBar?.subtitle =
            if (solved) resources.getQuantityString(R.plurals.words_found, wordsFound.size, wordsFound.size)
            else null

    }

    fun clear_list_view(){
        var blank_list = arrayOf<String>()

        var arrAdapt = ArrayAdapter(this, android.R.layout.simple_list_item_1 , blank_list )

        listView.setAdapter(arrAdapt);
        wordsFound = arrayOf<String>()
        solved = false
        supportActionBar?.subtitle = null
    }
}