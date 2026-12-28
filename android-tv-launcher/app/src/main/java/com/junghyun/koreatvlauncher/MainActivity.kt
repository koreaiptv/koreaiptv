package com.junghyun.koreatvlauncher

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 우리집 홈 — 감성 안드로이드 TV 런처 (com.junghyun.koreatvlauncher · v1.0).
 *
 * 구성
 * - 왼쪽 위: 시간대별 인사말 · 큰 시계(기기 현지 시각) · 날짜 · [서울 KST] · [박닌 날씨] 알약
 * - 오른쪽 위: [전체 앱] · [설정] 유리 알약
 * - 아래쪽: [내 앱] 독(핀한 앱 카드 + ＋ 앱 추가 타일)
 *
 * 리모컨 포커스 그래프
 * - 위쪽 알약에서 ▼ → 마지막에 보던 '내 앱' 타일
 * - '내 앱' 타일에서 ▲ → 마지막에 보던 위쪽 알약, ◀ ▶ → 이웃 타일(끝에서는 고정)
 * - 타일 OK → 실행, OK 길게 / 메뉴 → [실행 · 왼쪽으로 이동 · 오른쪽으로 이동 · 목록에서 빼기]
 * - ＋ 앱 추가 → 전체 화면 '내 앱 고르기' 오버레이(OK 로 담기/빼기, 즉시 저장)
 * - 전체 앱 오버레이: OK 로 실행, OK 길게로 담기/빼기
 * - 홈 화면에서는 뒤로 가기로 Activity 를 빠져나가지 않는다.
 */
class MainActivity : Activity() {

    // ---------- 뷰 ----------
    private lateinit var store: LauncherStore
    private lateinit var ambient: AmbientBackgroundView
    private lateinit var contentRoot: LinearLayout
    private lateinit var tvGreeting: TextView
    private lateinit var tvClock: TextView
    private lateinit var tvDate: TextView
    private lateinit var pillSeoul: TextView
    private lateinit var pillWeather: TextView
    private lateinit var allAppsPill: TextView
    private lateinit var settingsPill: TextView
    private lateinit var dockScroll: HorizontalScrollView
    private lateinit var dockRow: LinearLayout

    private lateinit var overlayApps: FrameLayout
    private lateinit var overlayTitle: TextView
    private lateinit var overlaySubtitle: TextView
    private lateinit var overlayClose: TextView
    private lateinit var appsLoading: TextView
    private lateinit var appsGrid: RecyclerView

    // ---------- 상태 ----------
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private val weatherWorker: ExecutorService = Executors.newSingleThreadExecutor()

    private var installedApps: List<AppEntry> = emptyList()
    private var appsLoaded = false
    private var loadingApps = false

    private var pinnedOrder: List<String> = emptyList()
    private var dockTileCount = 0
    private var lastDockIndex = 0
    private var lastTopPill: View? = null
    private var pendingInitialDockFocus = true

    private enum class OverlayMode { NONE, BROWSE, PICKER }
    private var overlayMode = OverlayMode.NONE
    private var gridAdapter: AppGridAdapter? = null

    private var settingsDialog: Dialog? = null
    private var actionDialog: Dialog? = null

    private var weatherLoading = false
    private var tickerRunning = false

    // ---------- 시계·날짜 ----------
    private val localTimeFmt = SimpleDateFormat("HH:mm", Locale.KOREAN)
    private val seoulTimeFmt = SimpleDateFormat("HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Seoul")
    }
    private val dateFmt = SimpleDateFormat("yyyy년 M월 d일 EEEE", Locale.KOREAN)

    private var lastClockText = ""
    private var lastDateText = ""
    private var lastSeoulText = ""
    private var lastGreeting = ""

    private val clockTicker = object : Runnable {
        override fun run() {
            updateClock()
            if (tickerRunning) mainHandler.postDelayed(this, 1000L)
        }
    }

    private val weatherTicker = object : Runnable {
        override fun run() {
            refreshWeather(force = true)
            if (tickerRunning) mainHandler.postDelayed(this, WEATHER_INTERVAL_MS)
        }
    }

    // ---------- 생명주기 ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = LauncherStore(this)

        ambient = findViewById(R.id.ambient)
        contentRoot = findViewById(R.id.contentRoot)
        tvGreeting = findViewById(R.id.tvGreeting)
        tvClock = findViewById(R.id.tvClock)
        tvDate = findViewById(R.id.tvDate)
        pillSeoul = findViewById(R.id.pillSeoul)
        pillWeather = findViewById(R.id.pillWeather)
        allAppsPill = findViewById(R.id.allAppsPill)
        settingsPill = findViewById(R.id.settingsPill)
        dockScroll = findViewById(R.id.dockScroll)
        dockRow = findViewById(R.id.dockRow)

        overlayApps = findViewById(R.id.overlayApps)
        overlayTitle = findViewById(R.id.overlayTitle)
        overlaySubtitle = findViewById(R.id.overlaySubtitle)
        overlayClose = findViewById(R.id.overlayClose)
        appsLoading = findViewById(R.id.appsLoading)
        appsGrid = findViewById(R.id.appsGrid)

        appsGrid.layoutManager = GridLayoutManager(this, 6)
        appsGrid.setHasFixedSize(false)

        pinnedOrder = store.getPinned()
        ambient.setDimLevel(store.dimLevel)
        applyPillVisibility()
        updateClock()
        renderWeather()

        allAppsPill.setOnClickListener { openAppsOverlay(OverlayMode.BROWSE) }
        allAppsPill.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) lastTopPill = allAppsPill }
        allAppsPill.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                focusDockTile(lastDockIndex)
                true
            } else {
                false
            }
        }

        settingsPill.setOnClickListener { showSettingsDialog() }
        settingsPill.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) lastTopPill = settingsPill }
        settingsPill.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                focusDockTile(lastDockIndex)
                true
            } else {
                false
            }
        }

        overlayClose.setOnClickListener { closeAppsOverlay() }
        lastTopPill = allAppsPill
    }

    override fun onResume() {
        super.onResume()
        ambient.resume()
        // 혹시 남아 있는 오버레이가 있으면 정리한다(앱 실행 직후 복귀 등).
        if (overlayMode == OverlayMode.NONE && overlayApps.visibility != View.GONE) {
            overlayApps.animate().cancel()
            overlayApps.alpha = 0f
            overlayApps.visibility = View.GONE
            contentRoot.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        }
        startTickers()
        applyPillVisibility()
        updateClock()
        if (store.showWeather) refreshWeather(force = false) else renderWeather()
        pendingInitialDockFocus = true
        reloadApps()
    }

    override fun onPause() {
        super.onPause()
        stopTickers()
        ambient.pause()
        // 홈 버튼 등으로 잠시 빠질 때 떠 있던 대화상자는 닫는다.
        val sd = settingsDialog
        settingsDialog = null
        if (sd != null && sd.isShowing) {
            sd.setOnDismissListener(null)
            sd.dismiss()
        }
        val ad = actionDialog
        actionDialog = null
        if (ad != null && ad.isShowing) {
            ad.setOnDismissListener(null)
            ad.dismiss()
        }
    }

    override fun onDestroy() {
        stopTickers()
        actionDialog?.dismiss()
        settingsDialog?.dismiss()
        worker.shutdownNow()
        weatherWorker.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (overlayMode != OverlayMode.NONE) {
            closeAppsOverlay()
        }
        // 홈 화면에서는 뒤로 가기로 Activity 를 빠져나가지 않는다.
    }

    // ---------- 시계 · 인사말 ----------

    private fun startTickers() {
        if (tickerRunning) return
        tickerRunning = true
        mainHandler.postDelayed(clockTicker, 1000L)
        mainHandler.postDelayed(weatherTicker, WEATHER_INTERVAL_MS)
    }

    private fun stopTickers() {
        tickerRunning = false
        mainHandler.removeCallbacks(clockTicker)
        mainHandler.removeCallbacks(weatherTicker)
    }

    private fun updateClock() {
        val now = Date()

        val clockText = localTimeFmt.format(now)
        if (clockText != lastClockText) {
            lastClockText = clockText
            tvClock.text = clockText
        }

        val dateText = dateFmt.format(now)
        if (dateText != lastDateText) {
            lastDateText = dateText
            tvDate.text = dateText
        }

        val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..9 -> getString(R.string.greeting_morning)
            in 10..16 -> getString(R.string.greeting_afternoon)
            in 17..21 -> getString(R.string.greeting_evening)
            else -> getString(R.string.greeting_night)
        }
        if (greeting != lastGreeting) {
            lastGreeting = greeting
            tvGreeting.text = greeting
        }

        if (store.showSeoul) {
            val seoulText = seoulTimeFmt.format(now)
            if (seoulText != lastSeoulText) {
                lastSeoulText = seoulText
                pillSeoul.text = getString(R.string.pill_seoul, seoulText)
            }
        }
    }

    private fun applyPillVisibility() {
        pillSeoul.visibility = if (store.showSeoul) View.VISIBLE else View.GONE
        if (!store.showWeather) pillWeather.visibility = View.GONE
    }

    // ---------- 날씨 ----------

    private fun renderWeather() {
        if (!store.showWeather) {
            pillWeather.visibility = View.GONE
            return
        }
        val time = store.weatherTime()
        val temp = store.weatherTemp()
        if (time <= 0L || temp == Int.MIN_VALUE) {
            pillWeather.visibility = View.GONE
            return
        }
        val (emoji, desc) = WeatherRepository.describe(store.weatherCode())
        pillWeather.text = getString(R.string.pill_weather, emoji, desc, temp)
        pillWeather.visibility = View.VISIBLE
    }

    private fun refreshWeather(force: Boolean) {
        if (!store.showWeather) {
            pillWeather.visibility = View.GONE
            return
        }
        val age = System.currentTimeMillis() - store.weatherTime()
        if (!force && store.weatherTime() > 0L && age >= 0L && age < WEATHER_TTL_MS) {
            renderWeather()
            return
        }
        // 캐시가 있으면 먼저 보여 주고, 새 값을 조용히 가져온다.
        renderWeather()
        if (weatherLoading) return
        weatherLoading = true
        weatherWorker.execute {
            val result = try {
                WeatherRepository.fetch()
            } catch (t: Throwable) {
                null
            }
            mainHandler.post {
                weatherLoading = false
                if (isFinishing || isDestroyed) return@post
                if (result != null) {
                    store.saveWeather(result.tempC, result.code, System.currentTimeMillis())
                }
                renderWeather()
            }
        }
    }

    // ---------- 설치된 앱 ----------

    private fun reloadApps() {
        if (loadingApps) return
        loadingApps = true
        worker.execute {
            val list = try {
                AppRepository.loadInstalledApps(applicationContext)
            } catch (t: Throwable) {
                emptyList()
            }
            mainHandler.post {
                loadingApps = false
                if (isFinishing || isDestroyed) return@post
                installedApps = list
                appsLoaded = true
                seedPinnedIfNeeded()

                val available = list.map { it.packageName }.toHashSet()
                val stored = store.getPinned()
                val cleaned = stored.filter { available.contains(it) }
                if (cleaned != stored) store.savePinned(cleaned)
                pinnedOrder = cleaned

                renderDock(preferIndex = -1)
                refreshOverlayIfVisible()
            }
        }
    }

    /** 첫 실행 스마트 시드: 한국TV 플레이어 + 흔한 TV 앱 최대 3개(설치된 것만). */
    private fun seedPinnedIfNeeded() {
        if (store.isSeeded()) return
        val pkgs = installedApps.map { it.packageName }.toHashSet()
        val pinned = ArrayList<String>()
        if (pkgs.contains(PLAYER_PACKAGE)) pinned.add(PLAYER_PACKAGE)
        var added = 0
        for (candidate in SEED_TV_APPS) {
            if (added >= 3) break
            if (pkgs.contains(candidate) && !pinned.contains(candidate)) {
                pinned.add(candidate)
                added++
            }
        }
        if (pinned.isNotEmpty()) store.savePinned(pinned)
        store.markSeeded()
    }

    // ---------- 내 앱 독 ----------

    private fun renderDock(preferIndex: Int) {
        val appsByPkg = HashMap<String, AppEntry>()
        for (a in installedApps) appsByPkg[a.packageName] = a

        val visiblePinned = pinnedOrder.filter { appsByPkg.containsKey(it) }
        if (visiblePinned.size != pinnedOrder.size) {
            pinnedOrder = visiblePinned
            store.savePinned(visiblePinned)
        }

        dockRow.removeAllViews()
        val inflater = LayoutInflater.from(this)

        if (visiblePinned.isEmpty()) {
            val hint = TextView(this)
            hint.text = getString(R.string.dock_empty)
            hint.setTextColor(ContextCompat.getColor(this, R.color.text_faint))
            hint.textSize = 13f
            hint.gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(104))
            lp.marginStart = dp(4)
            lp.marginEnd = dp(8)
            hint.layoutParams = lp
            dockRow.addView(hint)
        }

        for (i in visiblePinned.indices) {
            val app = appsByPkg[visiblePinned[i]] ?: continue
            val position = i
            val tile = inflater.inflate(R.layout.item_dock_app, dockRow, false)
            bindDockTile(tile, app)

            tile.setOnClickListener { launchApp(app) }
            tile.setOnLongClickListener {
                showDockActionSheet(app, position)
                true
            }
            tile.setOnFocusChangeListener { v, hasFocus ->
                lastDockIndex = position
                v.isSelected = hasFocus
                animateTile(v, hasFocus)
            }
            tile.setOnKeyListener { _, keyCode, event ->
                if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        focusTopPill()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (position > 0) focusDockTile(position - 1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        focusDockTile(position + 1)
                        true
                    }
                    KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> {
                        showDockActionSheet(app, position)
                        true
                    }
                    else -> false
                }
            }
            dockRow.addView(tile)
        }

        // ＋ 앱 추가 타일 (독의 마지막)
        val addIndex = visiblePinned.size
        val addTile = inflater.inflate(R.layout.item_dock_add, dockRow, false)
        addTile.setOnClickListener { openAppsOverlay(OverlayMode.PICKER) }
        addTile.setOnFocusChangeListener { v, hasFocus ->
            lastDockIndex = addIndex
            v.isSelected = hasFocus
            animateTile(v, hasFocus)
        }
        addTile.setOnKeyListener { _, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> {
                    focusTopPill()
                    true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (addIndex > 0) focusDockTile(addIndex - 1)
                    true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> true
                else -> false
            }
        }
        dockRow.addView(addTile)

        dockTileCount = addIndex + 1
        lastDockIndex = lastDockIndex.coerceIn(0, dockTileCount - 1)

        if (overlayMode == OverlayMode.NONE) {
            val target = when {
                preferIndex >= 0 -> preferIndex
                pendingInitialDockFocus -> lastDockIndex
                currentFocus == null -> lastDockIndex
                else -> -1
            }
            if (target >= 0) {
                pendingInitialDockFocus = false
                val index = target.coerceIn(0, dockTileCount - 1)
                dockRow.post {
                    if (overlayMode == OverlayMode.NONE) focusDockTile(index)
                }
            }
        }
    }

    private fun bindDockTile(tile: View, app: AppEntry) {
        val iconView = tile.findViewById<ImageView>(R.id.dockIcon)
        val labelView = tile.findViewById<TextView>(R.id.dockLabel)
        labelView.text = app.label

        val banner = app.banner
        if (banner != null) {
            // TV 앱 배너(16:9)가 있으면 카드 가득 채워 라운드로 잘라 보여 준다.
            iconView.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            iconView.scaleType = ImageView.ScaleType.CENTER_CROP
            iconView.setBackgroundResource(R.drawable.bg_dock_icon_clip)
            iconView.setClipToOutline(true)
            iconView.setImageDrawable(banner)
        } else {
            val size = dp(60)
            iconView.layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
            iconView.scaleType = ImageView.ScaleType.FIT_CENTER
            iconView.background = null
            iconView.setClipToOutline(false)
            iconView.setImageDrawable(app.icon)
        }
    }

    private fun animateTile(view: View, focused: Boolean) {
        val target = if (focused) 1.08f else 1.0f
        view.animate().scaleX(target).scaleY(target).setDuration(140L).start()
        view.elevation = if (focused) dp(8).toFloat() else 0f
    }

    /** 독에서 index 번째 타일(핀 앱들 + ＋ 추가)로 포커스를 옮긴다. */
    private fun focusDockTile(index: Int) {
        if (dockTileCount <= 0) return
        val i = index.coerceIn(0, dockTileCount - 1)
        val offset = dockRow.childCount - dockTileCount
        val child = dockRow.getChildAt(offset + i) ?: return
        lastDockIndex = i
        child.requestFocus()
        child.post {
            if (overlayMode != OverlayMode.NONE) return@post
            val left = child.left
            val right = left + child.width
            val scrollX = dockScroll.scrollX
            val viewW = dockScroll.width
            val margin = dp(14)
            if (left - margin < scrollX) {
                dockScroll.smoothScrollTo((left - margin).coerceAtLeast(0), 0)
            } else if (right + margin > scrollX + viewW) {
                dockScroll.smoothScrollTo(right + margin - viewW, 0)
            }
        }
    }

    private fun focusTopPill() {
        val target = lastTopPill
        if (target != null && target.visibility == View.VISIBLE) {
            target.requestFocus()
        } else {
            allAppsPill.requestFocus()
        }
    }

    // ---------- 앱 실행 ----------

    private fun launchApp(app: AppEntry) {
        try {
            val intent = Intent(Intent.ACTION_MAIN)
            intent.addCategory(Intent.CATEGORY_LAUNCHER)
            intent.setClassName(app.packageName, app.activityName)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            startActivity(intent)
            return
        } catch (t: Throwable) {
            // 아래 대체 경로 시도
        }
        try {
            val fallback = packageManager.getLaunchIntentForPackage(app.packageName)
            if (fallback != null) {
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(fallback)
                return
            }
        } catch (t: Throwable) {
            // 아래 토스트
        }
        toast(getString(R.string.toast_launch_failed, app.label))
    }

    // ---------- 전체 앱 / 내 앱 고르기 오버레이 ----------

    private fun openAppsOverlay(mode: OverlayMode) {
        overlayMode = mode
        overlayTitle.setText(
            if (mode == OverlayMode.PICKER) R.string.overlay_picker_title else R.string.overlay_all_apps_title
        )
        overlayClose.setText(
            if (mode == OverlayMode.PICKER) R.string.overlay_done else R.string.overlay_close
        )
        overlaySubtitle.text = ""
        overlayApps.visibility = View.VISIBLE
        overlayApps.alpha = 0f
        overlayApps.animate().alpha(1f).setDuration(160L).start()
        contentRoot.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        refreshOverlayIfVisible()
    }

    private fun refreshOverlayIfVisible() {
        val mode = overlayMode
        if (mode == OverlayMode.NONE) return

        if (!appsLoaded) {
            appsLoading.visibility = View.VISIBLE
            appsLoading.setText(R.string.overlay_loading)
            appsGrid.visibility = View.GONE
            overlayClose.post { if (overlayMode == mode) overlayClose.requestFocus() }
            return
        }

        if (installedApps.isEmpty()) {
            appsLoading.visibility = View.VISIBLE
            appsLoading.setText(R.string.overlay_empty)
            appsGrid.visibility = View.GONE
            overlayClose.post { if (overlayMode == mode) overlayClose.requestFocus() }
            return
        }

        appsLoading.visibility = View.GONE
        appsGrid.visibility = View.VISIBLE
        overlaySubtitle.text = if (mode == OverlayMode.PICKER) {
            getString(R.string.overlay_picker_sub)
        } else {
            getString(R.string.overlay_all_apps_sub, installedApps.size)
        }

        val adapter = AppGridAdapter(
            items = installedApps,
            isPinned = { pkg -> pinnedOrder.contains(pkg) },
            pickerMode = (mode == OverlayMode.PICKER),
            onClick = { app, pos -> onGridClick(app, pos) },
            onLongClick = { app, pos -> onGridLongClick(app, pos) }
        )
        gridAdapter = adapter
        appsGrid.adapter = adapter
        appsGrid.scrollToPosition(0)
        appsGrid.post {
            if (overlayMode != mode) return@post
            val first = appsGrid.findViewHolderForAdapterPosition(0)?.itemView
            if (first != null) first.requestFocus() else overlayClose.requestFocus()
        }
    }

    private fun onGridClick(app: AppEntry, position: Int) {
        if (overlayMode == OverlayMode.PICKER) {
            togglePin(app, position)
        } else {
            closeAppsOverlay(restoreFocus = false)
            launchApp(app)
        }
    }

    private fun onGridLongClick(app: AppEntry, position: Int) {
        if (overlayMode == OverlayMode.BROWSE) {
            togglePin(app, position)
        }
    }

    private fun togglePin(app: AppEntry, position: Int) {
        val wasPinned = pinnedOrder.contains(app.packageName)
        if (wasPinned) {
            pinnedOrder = store.unpin(app.packageName)
            toast(getString(R.string.toast_unpinned, app.label))
        } else {
            pinnedOrder = store.pin(app.packageName)
            toast(getString(R.string.toast_pinned, app.label))
        }
        gridAdapter?.let { if (position >= 0) it.notifyItemChanged(position) }
        renderDock(preferIndex = -1)
    }

    private fun closeAppsOverlay(restoreFocus: Boolean = true) {
        if (overlayMode == OverlayMode.NONE) return
        val mode = overlayMode
        overlayMode = OverlayMode.NONE
        gridAdapter = null
        appsGrid.adapter = null
        contentRoot.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        if (restoreFocus) {
            overlayApps.animate().alpha(0f).setDuration(130L).withEndAction {
                if (overlayMode == OverlayMode.NONE) overlayApps.visibility = View.GONE
            }.start()
            if (mode == OverlayMode.PICKER) {
                dockRow.post { focusDockTile(lastDockIndex) }
            } else {
                allAppsPill.post { allAppsPill.requestFocus() }
            }
        } else {
            // 앱을 바로 실행할 때는 페이드 없이 즉시 닫아 포커스가 뒤에 남는 일을 막는다.
            overlayApps.animate().cancel()
            overlayApps.alpha = 0f
            overlayApps.visibility = View.GONE
        }
    }

    // ---------- 앱 액션 시트 (OK 길게 / 메뉴) ----------

    private fun showDockActionSheet(app: AppEntry, position: Int) {
        actionDialog?.dismiss()

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val padH = dp(20)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundResource(R.drawable.bg_modal_panel)
        root.setPadding(padH, dp(18), padH, dp(14))

        val name = TextView(this)
        name.text = app.label
        name.setTextColor(ContextCompat.getColor(this, R.color.cream))
        name.textSize = 17f
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        root.addView(
            name,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val sub = TextView(this)
        sub.text = app.packageName
        sub.setTextColor(ContextCompat.getColor(this, R.color.text_faint))
        sub.textSize = 11f
        sub.maxLines = 1
        sub.ellipsize = TextUtils.TruncateAt.END
        val subLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        subLp.topMargin = dp(3)
        subLp.bottomMargin = dp(10)
        root.addView(sub, subLp)

        val pinnedCount = pinnedOrder.count { pkg -> installedApps.any { it.packageName == pkg } }
        val canLeft = position > 0
        val canRight = position < pinnedCount - 1

        val openBtn = makeSheetButton(getString(R.string.action_open), true) {
            dialog.dismiss()
            launchApp(app)
        }
        val leftBtn = makeSheetButton(getString(R.string.action_move_left), canLeft) {
            pinnedOrder = store.move(app.packageName, -1)
            dialog.dismiss()
            renderDock(preferIndex = (position - 1).coerceAtLeast(0))
        }
        val rightBtn = makeSheetButton(getString(R.string.action_move_right), canRight) {
            pinnedOrder = store.move(app.packageName, 1)
            dialog.dismiss()
            renderDock(preferIndex = (position + 1).coerceAtLeast(0))
        }
        val removeBtn = makeSheetButton(getString(R.string.action_remove), true) {
            pinnedOrder = store.unpin(app.packageName)
            dialog.dismiss()
            toast(getString(R.string.toast_unpinned, app.label))
            renderDock(preferIndex = position.coerceAtMost(pinnedCount - 2).coerceAtLeast(0))
        }

        root.addView(openBtn)
        root.addView(leftBtn)
        root.addView(rightBtn)
        root.addView(removeBtn)

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(0x00000000))
        dialog.window?.setDimAmount(0.55f)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setGravity(Gravity.CENTER)
        dialog.setOnShowListener {
            dialog.window?.setLayout(dp(350), WindowManager.LayoutParams.WRAP_CONTENT)
            openBtn.requestFocus()
        }
        dialog.setOnDismissListener {
            if (actionDialog === dialog) actionDialog = null
            if (!isFinishing && overlayMode == OverlayMode.NONE) focusDockTile(lastDockIndex)
        }
        actionDialog = dialog
        dialog.show()
    }

    private fun makeSheetButton(text: String, enabled: Boolean, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 15f
        tv.gravity = Gravity.CENTER_VERTICAL
        tv.setPadding(dp(18), 0, dp(18), 0)
        tv.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(46)
        ).apply { topMargin = dp(6) }
        tv.setBackgroundResource(R.drawable.bg_sheet_item)
        tv.setTextColor(ContextCompat.getColorStateList(this, R.color.chip_text))
        tv.isFocusable = true
        tv.isClickable = true
        tv.isEnabled = enabled
        if (!enabled) tv.alpha = 0.32f
        tv.setOnClickListener { onClick() }
        return tv
    }

    // ---------- 설정 대화상자 ----------

    private fun showSettingsDialog() {
        settingsDialog?.dismiss()

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_settings)
        dialog.window?.setBackgroundDrawable(ColorDrawable(0x00000000))
        dialog.window?.setDimAmount(0.6f)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setGravity(Gravity.CENTER)

        val dimChips = listOf<TextView>(
            dialog.findViewById<TextView>(R.id.dimChip0),
            dialog.findViewById<TextView>(R.id.dimChip1),
            dialog.findViewById<TextView>(R.id.dimChip2)
        )
        val rowWeather = dialog.findViewById<LinearLayout>(R.id.rowWeather)
        val weatherState = dialog.findViewById<TextView>(R.id.weatherState)
        val rowSeoul = dialog.findViewById<LinearLayout>(R.id.rowSeoul)
        val seoulState = dialog.findViewById<TextView>(R.id.seoulState)
        val rowHome = dialog.findViewById<LinearLayout>(R.id.rowHome)
        val rowSystem = dialog.findViewById<LinearLayout>(R.id.rowSystem)
        val closeBtn = dialog.findViewById<TextView>(R.id.settingsClose)

        // 리모컨 ▲▼ 이동 경로를 또렷하게 고정한다.
        dimChips[0].nextFocusDownId = R.id.rowWeather
        dimChips[1].nextFocusDownId = R.id.rowWeather
        dimChips[2].nextFocusDownId = R.id.rowWeather
        rowWeather.nextFocusUpId = R.id.dimChip1
        rowWeather.nextFocusDownId = R.id.rowSeoul
        rowSeoul.nextFocusUpId = R.id.rowWeather
        rowSeoul.nextFocusDownId = R.id.rowHome
        rowHome.nextFocusUpId = R.id.rowSeoul
        rowHome.nextFocusDownId = R.id.rowSystem
        rowSystem.nextFocusUpId = R.id.rowHome
        rowSystem.nextFocusDownId = R.id.settingsClose
        closeBtn.nextFocusUpId = R.id.rowSystem

        fun refreshStates() {
            val level = store.dimLevel
            for (i in dimChips.indices) dimChips[i].isSelected = (i == level)
            setToggleState(weatherState, store.showWeather)
            setToggleState(seoulState, store.showSeoul)
        }

        for (i in dimChips.indices) {
            dimChips[i].setOnClickListener {
                store.dimLevel = i
                ambient.setDimLevel(i)
                refreshStates()
            }
        }

        // 행이 포커스를 받으면 isSelected 를 전파해 안쪽 제목·설명 색상이 함께 바뀐다.
        for (row in listOf(rowWeather, rowSeoul, rowHome, rowSystem)) {
            row.setOnFocusChangeListener { v, hasFocus -> v.isSelected = hasFocus }
        }

        rowWeather.setOnClickListener {
            store.showWeather = !store.showWeather
            refreshStates()
            applyPillVisibility()
            if (store.showWeather) refreshWeather(force = true) else renderWeather()
        }

        rowSeoul.setOnClickListener {
            store.showSeoul = !store.showSeoul
            refreshStates()
            applyPillVisibility()
            lastSeoulText = ""
            updateClock()
        }

        rowHome.setOnClickListener {
            dialog.dismiss()
            openSystemIntent(Settings.ACTION_HOME_SETTINGS)
        }

        rowSystem.setOnClickListener {
            dialog.dismiss()
            openSystemIntent(Settings.ACTION_SETTINGS)
        }

        closeBtn.setOnClickListener { dialog.dismiss() }

        refreshStates()

        dialog.setOnShowListener {
            val dm = resources.displayMetrics
            val width = minOf(dp(640), dm.widthPixels - dp(64))
            val height = minOf(dp(520), dm.heightPixels - dp(32))
            dialog.window?.setLayout(width, height)
            dimChips[store.dimLevel.coerceIn(0, 2)].requestFocus()
        }
        dialog.setOnDismissListener {
            if (settingsDialog === dialog) settingsDialog = null
            settingsPill.post {
                if (!isFinishing && overlayMode == OverlayMode.NONE) settingsPill.requestFocus()
            }
        }
        settingsDialog = dialog
        dialog.show()
    }

    private fun setToggleState(view: TextView, on: Boolean) {
        view.setText(if (on) R.string.settings_on else R.string.settings_off)
        view.setTextColor(
            ContextCompat.getColor(this, if (on) R.color.amber_soft else R.color.text_muted)
        )
    }

    private fun openSystemIntent(action: String) {
        try {
            val intent = Intent(action)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            return
        } catch (t: Throwable) {
            // 아래 대체 경로 시도
        }
        if (action != Settings.ACTION_SETTINGS) {
            try {
                val fallback = Intent(Settings.ACTION_SETTINGS)
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(fallback)
                return
            } catch (t: Throwable) {
                // 아래 토스트
            }
        }
        toast(getString(R.string.toast_settings_unavailable))
    }

    // ---------- 유틸 ----------

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        private const val PLAYER_PACKAGE = "com.junghyun.koreatvplayer"
        private val SEED_TV_APPS = listOf(
            "com.google.android.youtube.tv",
            "com.google.android.youtube",
            "com.netflix.ninja",
            "com.android.vending"
        )
        private const val WEATHER_INTERVAL_MS = 30 * 60 * 1000L
        private const val WEATHER_TTL_MS = 30 * 60 * 1000L
    }
}
