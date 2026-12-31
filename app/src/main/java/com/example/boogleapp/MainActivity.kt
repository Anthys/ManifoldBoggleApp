package com.example.boogleapp

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.util.TypedValue
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import java.lang.Math.max
import java.lang.Math.min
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

    private val sizesHashMap:HashMap<Int, Float> = HashMap<Int, Float>()

    private var wordsHashMap:HashMap<String,Int> = HashMap<String,Int>()
    private var prefixHashMap:HashMap<String,Int> = HashMap<String,Int>()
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

    inner class MyAdapter(private val context: Context, private val arrayList: Array<String>) : BaseAdapter() {
        override fun getCount(): Int = arrayList.size
        override fun getItem(position: Int): Any = arrayList[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context).inflate(R.layout.mytextview, parent, false)
            val letter = view.findViewById<TextView>(R.id.letter)
            letter.text = arrayList[position]

            val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val size = sizesHashMap[gridSize + if (landscape) 100 else 0]
            letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, size ?: 40f)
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

        sizesHashMap[3] = 70.toFloat()
        sizesHashMap[4] = 60.toFloat()
        sizesHashMap[5] = 54.toFloat()
        sizesHashMap[6] = 45.toFloat()
        sizesHashMap[7] = 41.toFloat()

        sizesHashMap[100+3] = 54.toFloat()
        sizesHashMap[100+4] = 50.toFloat()
        sizesHashMap[100+5] = 40.toFloat()
        sizesHashMap[100+6] = 33.toFloat()
        sizesHashMap[100+7] = 28.toFloat()

        application.assets.open("OUT_WORDS.txt").bufferedReader().useLines {
                lines -> lines.forEach { wordsHashMap.put(it, 1) }
        }
        application.assets.open("OUT_PREFIX.txt").bufferedReader().useLines {
                lines -> lines.forEach { prefixHashMap.put(it, 1) }
        }
    }

    fun reset_grid(){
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
        gridView.numColumns = gridSize;
        gridView.adapter = MyAdapter(this, letterGridValues)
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

    fun extending(prefix: String, path: Array<Pair<Int, Int>>): Array<String>{
        var solutions = arrayOf<String>()
        if (prefix.length >= settings.minWordLength && wordsHashMap.get(prefix) != null){
            solutions = solutions + arrayOf(prefix.uppercase())
        }
        val curpair = path.last()
        //Log.d("salut", "CUR_POS:"+curpair.toString())
        for (pair in neighbors(curpair)){
            if ((path.last() != pair) && (settings.returnLetters || !path.contains(pair))){
                val prefix1 = prefix + letterGridValues.get(pair.first+pair.second*gridSize).lowercase()
                //Log.d("salut", "TEST_PREFIX:"+prefix1)
                if (prefixHashMap.get(prefix1) != null){
                    solutions = solutions + extending(prefix1, path + arrayOf(pair))
                }
            }
        }
        return solutions
    }

    fun neighbors(node:Pair<Int, Int>):Array<Pair<Int, Int>>{
        var out = arrayOf<Pair<Int, Int>>()
        val x = node.first
        val y = node.second
        if (!settings.goThroughEdges) {
            for (i in max(0, x - 1) until min(x + 2, gridSize)) {
                for (j in max(0, y - 1) until min(y + 2, gridSize)) {
                    out = out + Pair(i, j)
                }
            }
        }else{
            for (i in x - 1 until x + 2) {
                for (j in y - 1 until y + 2) {
                    out = out + Pair(i.mod(gridSize), j.mod(gridSize))
                }
            }
        }
        //out.forEach { Log.d("salut", "NEIGHBORS_FOUND:"+it.toString()) }

        return out
    }

    fun solve_grid(){
        wordsFound = arrayOf<String>();

        for (i in 0 until gridSize){
            for (j in 0 until gridSize){
                val startPos = Pair(i,j)
                val letter = letterGridValues.get(i+j*gridSize).lowercase()
                //Log.d("salut", "STARTING_LETTER:"+letter)
                val cur_solutions = extending(letter, arrayOf(startPos))
                //Log.d("salut", "END_LETTER_SOLUTIONS:"+cur_solutions.size.toString())
                wordsFound = wordsFound + cur_solutions;
            }

        }
        wordsFound.sort()
        wordsFound.sortWith(compareByDescending { it.length })

        solved = true
        show_solutions()
    }

    fun show_solutions(){
        val final = wordsFound.distinct()


        var arrAdapt = ArrayAdapter(this, android.R.layout.simple_list_item_1 , final )

        listView.setAdapter(arrAdapt);

    }

    fun clear_list_view(){
        var blank_list = arrayOf<String>()

        var arrAdapt = ArrayAdapter(this, android.R.layout.simple_list_item_1 , blank_list )

        listView.setAdapter(arrAdapt);
        wordsFound = arrayOf<String>()
        solved = false
    }
}