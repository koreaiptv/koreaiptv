package com.junghyun.koreatvlauncher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * 우리집 홈 — 감성 안드로이드 TV 런처 (com.junghyun.koreatvlauncher · v1.5).
 *
 * 구성
 * - 왼쪽 위: 시간대별 인사말 · 큰 시계(기기 현지 시각) · 날짜 · [서울 KST] · [박닌 날씨] · [구미 날씨] · [AQI] 알약
 * - 오른쪽 위: [전체 앱] · [설정] 유리 알약
 * - 아래쪽: [내 앱] 독(핀한 앱 카드 + ＋ 앱 추가 타일) · 한 줄 조작 안내
 *
 * v1.2
 * - 16:9 TV 배너를 잘림 없이(FIT_CENTER + 어두운 라운드 컨테이너) 표시 (AppIconBinder)
 * - 구미 날씨 알약 (Open-Meteo, 36.1195 / 128.3446)
 * - 앱 내 업데이트: 시작 시 조용히 확인 + 설정의 ‘런처 업데이트 확인’ → 다운로드 → 설치 화면
 *
 * v1.3
 * - 박닌 현재 위치 미세먼지 알약: 환경부 PM2.5 등급 색 점 + 등급 + 값 (Open-Meteo Air Quality, 21.1696 / 106.0548)
 * - 미세먼지 알약에서 OK → PM2.5 · PM10 · US AQI 자세히 보기, 설정의 ‘미세먼지 표시’ 토글
 *
 * v1.4
 * - 메인 배지를 US AQI 기준 등급으로 전환: `● AQI 나쁨 169` (0–50 좋음 · 51–100 보통 · 101–150 민감나쁨 · 151–200 나쁨 · 201+ 매우나쁨)
 * - AQI 알약에서 OK → US AQI · PM2.5 · PM10 · 관측 시각 · US AQI 기준 안내
 *
 * v1.5
 * - 뒤로가기(←)를 길게(0.8초) 누르면 ‘대기 화면(가짜 절전)’ : 완전 검은 #000000 오버레이 + 최소 밝기(0.01)
 * - FLAG_KEEP_SCREEN_ON 유지로 와이파이·ADB 연결을 살려 두고, 오디오 포커스를 가져와 소리·음악을 멈춤
 * - 들어온 뒤 0.5초는 무시하도록 하고, 그 뒤 아무 리모컨 버튼이나 누르면 즉시 복귀 (짧은 뒤로가기는 기존 그대로)
 * - 설정의 ‘대기 화면 (검은 화면)’ 항목과 하단 안내 ‘← 길게: 대기 화면’ 추가
 *
 * v1.6
 * - 첫 번째 날씨 = IP 로 감지한 현재 위치 (get.geojs.io → ipwho.is → 저장 캐시 → 박닌 폴백, 6시간마다 재감지)
 *   같은 좌표·타임존으로 대기질(AQI)도 함께 불러와 위치가 바뀌면 대기질도 따라 바뀐다
 * - 두 번째 날씨 = Open-Meteo Geocoding 으로 도시를 검색해 추가·변경 (기본값 구미, 설정의 '두 번째 도시 검색·변경'에서만)
 * - 상단 배치: 큰 시계 옆에 작은 서울 시각 · 알약은 [현재 위치 날씨] [공기질] [두 번째 날씨] 3개 순서
 *   알약 3개는 보기 전용(포커스 없음) — 포커스는 [내 앱], [전체 앱], [설정] 사이로만 오간다
 * - 홈 화면에서 뒤로가기(←)를 0.6초 안에 두 번 누르면 대기 화면 진입 (첫 탭에는 ‘한 번 더 누르면 대기 화면’ 힌트)
 *   기존 0.8초 길게 누르기도 그대로 유지
 *
 * v1.7
 * - 첫 번째 도시를 설정에서 검색해 수동 고정(기본값 박닌 21.1696/106.0548/Asia/Ho_Chi_Minh)할 수 있다
 *   고정 상태에서는 IP 자동 감지를 하지 않고, 1번 날씨·공기질(AQI) 모두 그 도시 좌표·타임존으로 조회한다
 * - 검색 창의 ‘자동 감지로 전환 (IP)’ 버튼으로 원하면 IP 자동 감지로 되돌릴 수 있다
 * - v1.6 에서 IP 감지로 호치민이 캐시된 사용자도 v1.7 업데이트 시 한 번 박닌 고정으로 정리된다
 *
 * 리모컨 포커스 그래프
 * - 위쪽 알약에서 ▼ → 마지막에 보던 '내 앱' 타일
 * - '내 앱' 타일에서 ▲ → 마지막에 보던 위쪽 알약, ◀ ▶ → 이웃 타일(끝에서는 고정)
 * - 타일 OK → 실행, OK 길게 / 메뉴 → [실행 · 왼쪽으로 이동 · 오른쪽으로 이동 · 목록에서 빼기 · 앱 삭제]
 * - ＋ 앱 추가 → 전체 화면 '내 앱 고르기' 오버레이(OK 로 담기/빼기, 즉시 저장)
 * - 전체 앱 오버레이: OK 로 실행, OK 길게로 앱 메뉴(실행 · 앱 삭제 · 담기/빼기)
 * - 설정 → 기본 런처로 가기(다른 HOME 런처로 이동, 꺼져 있으면 복구 안내) · 다운로드 파일 정리 · 런처 업데이트 확인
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
    private lateinit var pillGumi: TextView
    private lateinit var pillAir: TextView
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
    private val citySearchWorker: ExecutorService = Executors.newSingleThreadExecutor()

    private var installedApps: List<AppEntry> = emptyList()
    private var appsLoaded = false
    private var loadingApps = false
    private var reloadPending = false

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
    private var fileDialog: Dialog? = null
    private var chooserDialog: Dialog? = null
    private var cityDialog: Dialog? = null
    private var alertDialog: AlertDialog? = null
    private var refreshSettingsStates: (() -> Unit)? = null

    private var downloadsRowsBox: LinearLayout? = null
    private var downloadsScroll: ScrollView? = null
    private var downloadsSummaryView: TextView? = null
    private var downloadsDeleteAllView: TextView? = null
    private var downloadsCloseView: TextView? = null

    private var pendingOpenDownloadsAfterPermission = false
    private var packageReceiverRegistered = false

    // ---------- 대기 화면 (가짜 절전, v1.5) ----------
    private lateinit var standbyOverlay: FrameLayout
    private lateinit var standbyHint: TextView
    private var standbyActive = false
    private var standbyEnteredAt = 0L
    private var standbyAwaitingBackUp = false
    private var standbyPrevSystemUi = 0
    private var standbyKeepScreenOnAdded = false
    private var standbyAudioFocusRequest: Any? = null
    private var audioManager: AudioManager? = null
    private var backLongPressArmed = false

    // ---------- 뒤로가기 두 번 → 대기 화면 (v1.6) ----------
    private var lastBackTapAt = 0L
    private var backHintToast: Toast? = null

    private val backDoubleTapResetRunnable = Runnable {
        lastBackTapAt = 0L
    }

    // ---------- 앱 내 업데이트 (v1.2) ----------
    private var autoUpdateChecked = false
    private var pendingRelease: UpdateChecker.ReleaseInfo? = null
    private var updateDismissedThisSession = false
    private var updateDialog: AlertDialog? = null
    private var downloadDialog: AlertDialog? = null
    private var downloadBar: ProgressBar? = null
    private var downloadLabel: TextView? = null
    private var downloadTask: ApkDownloader.Task? = null
    private var waitingInstallPermission = false
    private var pendingInstallRelease: UpdateChecker.ReleaseInfo? = null

    private val downloadsDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREAN)

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val received = intent ?: return
            val action = received.action ?: return
            if (action == Intent.ACTION_PACKAGE_REMOVED || action == Intent.ACTION_PACKAGE_ADDED) {
                if (received.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                reloadApps()
            }
        }
    }

    private var weatherLoading = false
    private var weatherReloadPending = false
    private var weatherEpoch = 0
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
        pillGumi = findViewById(R.id.pillGumi)
        pillAir = findViewById(R.id.pillAir)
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
        standbyOverlay = findViewById(R.id.standbyOverlay)
        standbyHint = findViewById(R.id.standbyHint)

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
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    focusDockTile(lastDockIndex)
                    true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    // 상단 알약은 보기 전용이라 포커스가 없다 — 왼쪽 끝에서 그대로 머문다
                    true
                }
                else -> false
            }
        }

        settingsPill.setOnClickListener { showSettingsDialog() }
        settingsPill.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) lastTopPill = settingsPill }
        settingsPill.setOnKeyListener { _, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    focusDockTile(lastDockIndex)
                    true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> true
                else -> false
            }
        }

        // 상단 알약 3개(현재 위치 날씨 · 공기질 · 두 번째 날씨)는 보기 전용이라 포커스를 받지 않는다 (v1.6).
        // 두 번째 도시 검색·변경과 대기질 자세히 보기는 설정 대화상자에서만 연다.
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
        if (store.showWeather || store.showGumi || store.showAir) refreshWeather(force = false) else renderWeather()
        pendingInitialDockFocus = true
        registerPackageReceiver()
        reloadApps()

        // ‘모든 파일 액세스’ 권한 설정에서 돌아왔을 때
        if (pendingOpenDownloadsAfterPermission) {
            pendingOpenDownloadsAfterPermission = false
            if (hasDownloadsAccess()) {
                mainHandler.post {
                    if (!isFinishing && !isDestroyed && fileDialog == null) showDownloadsDialog()
                }
            } else {
                toast(getString(R.string.downloads_permission_denied))
            }
        }

        // ‘알 수 없는 앱 설치’ 허용 설정에서 돌아왔을 때 → 허용됐으면 바로 다운로드 시작
        if (waitingInstallPermission) {
            val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                packageManager.canRequestPackageInstalls()
            if (canInstall) {
                waitingInstallPermission = false
                val release = pendingInstallRelease
                pendingInstallRelease = null
                if (release != null) beginDownload(release)
            }
        }

        // 앱을 새로 켰을 때 한 번, 화면이 뜬 뒤 조용히 업데이트를 확인한다.
        if (!autoUpdateChecked) {
            autoUpdateChecked = true
            mainHandler.postDelayed({ checkForUpdate(manual = false) }, AUTO_UPDATE_DELAY_MS)
        }
    }

    override fun onPause() {
        super.onPause()
        cancelBackLongPress()
        resetBackDoubleTap()
        // 대기 화면이었으면 화면 밝기·오디오 포커스·화면 켜짐을 원래대로 되돌린다
        if (standbyActive) exitStandby(restoreFocus = false)
        stopTickers()
        ambient.pause()
        unregisterPackageReceiver()
        // 홈 버튼 등으로 잠시 빠질 때 떠 있던 대화상자는 모두 닫는다.
        dismissOpenDialogs()
    }

    override fun onDestroy() {
        cancelBackLongPress()
        if (standbyActive) exitStandby(restoreFocus = false)
        stopTickers()
        dismissOpenDialogs()
        downloadTask?.cancel()
        downloadTask = null
        worker.shutdownNow()
        weatherWorker.shutdownNow()
        citySearchWorker.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        handleShortBack()
    }

    /** 짧게 누른 뒤로 가기: 열린 오버레이만 닫고, 홈 화면에서는 Activity 를 빠져나가지 않는다.
     *  v1.6: 홈 화면(오버레이·대화상자 없음)에서 0.6초 안에 두 번 누르면 대기 화면으로 들어간다.
     *  첫 번째 탭에는 ‘한 번 더 누르면 대기 화면’ 힌트를 띄우고, 두 번째 탭이 오면 즉시 취소한다. */
    private fun handleShortBack() {
        if (standbyActive) {
            exitStandby()
            return
        }
        val hadOverlay = overlayMode != OverlayMode.NONE
        if (overlayMode != OverlayMode.NONE) {
            closeAppsOverlay()
        }
        // 홈 화면에서는 뒤로 가기로 Activity 를 빠져나가지 않는다.
        if (hadOverlay || !isHomeIdle()) {
            resetBackDoubleTap()
            return
        }
        val now = SystemClock.uptimeMillis()
        if (lastBackTapAt > 0L && now - lastBackTapAt <= BACK_DOUBLE_TAP_MS) {
            // 두 번째 탭: 대기 화면으로 들어가고 힌트 토스트는 즉시 거둔다
            lastBackTapAt = 0L
            mainHandler.removeCallbacks(backDoubleTapResetRunnable)
            cancelBackHint()
            enterStandby()
            return
        }
        // 첫 번째 탭: 잠깐 기다렸다가 두 번째 탭이 없으면 상태를 되돌린다
        lastBackTapAt = now
        mainHandler.removeCallbacks(backDoubleTapResetRunnable)
        mainHandler.postDelayed(backDoubleTapResetRunnable, BACK_DOUBLE_TAP_MS)
        showBackDoubleTapHint()
    }

    /** 홈 화면이 그대로 보이는 상태인지 (열린 대화상자·오버레이·대기 화면이 없음). */
    private fun isHomeIdle(): Boolean {
        if (standbyActive) return false
        if (settingsDialog?.isShowing == true || actionDialog?.isShowing == true ||
            fileDialog?.isShowing == true || chooserDialog?.isShowing == true ||
            cityDialog?.isShowing == true || alertDialog?.isShowing == true ||
            updateDialog?.isShowing == true || downloadDialog?.isShowing == true
        ) return false
        return overlayMode == OverlayMode.NONE
    }

    /** 첫 번째 뒤로가기 탭: 짧고 옅은 토스트로 ‘한 번 더 누르면 대기 화면’을 알려 준다. */
    @Suppress("DEPRECATION")
    private fun showBackDoubleTapHint() {
        try {
            backHintToast?.cancel()
            val tv = TextView(this)
            tv.text = getString(R.string.toast_back_double_tap_hint)
            tv.setTextColor(Color.parseColor("#E8EAEF"))
            tv.textSize = 13f
            tv.includeFontPadding = false
            tv.setPadding(dp(16), dp(9), dp(16), dp(9))
            tv.setBackgroundResource(R.drawable.bg_info_pill)
            tv.alpha = 0.85f
            val t = Toast(this)
            t.view = tv
            t.duration = Toast.LENGTH_SHORT
            t.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, dp(72))
            t.show()
            backHintToast = t
        } catch (t: Throwable) {
            toast(getString(R.string.toast_back_double_tap_hint))
        }
    }

    private fun cancelBackHint() {
        try {
            backHintToast?.cancel()
        } catch (t: Throwable) {
            // 이미 사라진 토스트
        }
        backHintToast = null
    }

    private fun resetBackDoubleTap() {
        lastBackTapAt = 0L
        mainHandler.removeCallbacks(backDoubleTapResetRunnable)
        cancelBackHint()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // 대기 화면 중 새 인텐트(홈 버튼·런처 재호출 등)가 오면 바로 복귀한다
        if (standbyActive) exitStandby()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            // 다른 창·대화상자가 앞에 오면 뒤로가기 길게·두 번 누르기 측정을 취소하고 대기 화면도 푼다
            cancelBackLongPress()
            resetBackDoubleTap()
            if (standbyActive) exitStandby(restoreFocus = false)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_STORAGE_PERMISSION) return
        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            showDownloadsDialog()
        } else {
            toast(getString(R.string.downloads_permission_denied))
        }
    }

    private fun dismissOpenDialogs() {
        dismissSilently(settingsDialog)
        settingsDialog = null
        dismissSilently(actionDialog)
        actionDialog = null
        dismissSilently(fileDialog)
        fileDialog = null
        dismissSilently(chooserDialog)
        chooserDialog = null
        dismissSilently(cityDialog)
        cityDialog = null
        refreshSettingsStates = null
        dismissSilently(alertDialog)
        alertDialog = null
        downloadsRowsBox = null
        downloadsScroll = null
        downloadsSummaryView = null
        downloadsDeleteAllView = null
        downloadsCloseView = null
    }

    private fun dismissSilently(dialog: Dialog?) {
        if (dialog == null) return
        dialog.setOnDismissListener(null)
        if (dialog.isShowing) {
            try {
                dialog.dismiss()
            } catch (t: Throwable) {
                // 이미 닫혔거나 창이 사라진 경우
            }
        }
    }

    private fun registerPackageReceiver() {
        if (packageReceiverRegistered) return
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            packageReceiverRegistered = true
        } catch (t: Throwable) {
            // 등록 실패해도 onResume 재조회가 있으므로 계속 동작한다
        }
    }

    private fun unregisterPackageReceiver() {
        if (!packageReceiverRegistered) return
        packageReceiverRegistered = false
        try {
            unregisterReceiver(packageReceiver)
        } catch (t: Throwable) {
            // 이미 해제됨
        }
    }

    // ---------- 리모컨 키 가로채기 · 대기 화면 (가짜 절전, v1.5) ----------

    private val backLongPressRunnable = Runnable {
        if (!backLongPressArmed) return@Runnable
        backLongPressArmed = false
        if (standbyActive || isFinishing || isDestroyed) return@Runnable
        // 대화상자가 앞에 떠 있으면(별도 창이라 보통은 여기까지 오지 않는다) 대기 화면으로 들어가지 않는다
        if (settingsDialog?.isShowing == true || actionDialog?.isShowing == true ||
            fileDialog?.isShowing == true || chooserDialog?.isShowing == true ||
            cityDialog?.isShowing == true || alertDialog?.isShowing == true ||
            updateDialog?.isShowing == true || downloadDialog?.isShowing == true
        ) return@Runnable
        enterStandby()
    }

    private val standbyAudioListener = AudioManager.OnAudioFocusChangeListener { _ -> }

    /**
     * 모든 리모컨 키가 여기로 들어온다.
     * - 대기 화면: 들어온 지 0.5초가 지난 뒤 아무 키의 ACTION_DOWN 이면 깨우고, 그 키는 소비한다.
     * - 평소: BACK 을 800ms 이상 누르고 있으면 대기 화면으로 들어가고, 짧게 떼면 기존 뒤로 가기 동작.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (standbyActive) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    val elapsed = SystemClock.uptimeMillis() - standbyEnteredAt
                    if (event.repeatCount > 0) return true
                    if (event.keyCode == KeyEvent.KEYCODE_BACK && standbyAwaitingBackUp &&
                        elapsed < STANDBY_WAKE_DEBOUNCE_MS
                    ) {
                        // 대기 화면을 열게 한 BACK 키를 아직 누르고 있는 것 — 무시
                        return true
                    }
                    standbyAwaitingBackUp = false
                    if (elapsed >= STANDBY_WAKE_DEBOUNCE_MS) {
                        exitStandby()
                    }
                    return true
                }
                KeyEvent.ACTION_UP -> {
                    if (event.keyCode == KeyEvent.KEYCODE_BACK) standbyAwaitingBackUp = false
                    return true
                }
                else -> return true
            }
        }

        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            // 전체 앱·고르기 오버레이가 열려 있으면 평소처럼 뒤로 가기로 닫기만 한다
            if (overlayMode != OverlayMode.NONE) return super.dispatchKeyEvent(event)
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (event.repeatCount == 0) armBackLongPress()
                    return true
                }
                KeyEvent.ACTION_UP -> {
                    val armed = backLongPressArmed
                    cancelBackLongPress()
                    // 취소된 키(ACTION_UP + FLAG_CANCELED)는 짧은 뒤로가기로 처리하지 않는다
                    if (event.isCanceled) return true
                    if (armed) handleShortBack()
                    return true
                }
            }
        }
        // 뒤로가기가 아닌 다른 키를 누르면 ‘두 번 누르기’ 대기 상태와 힌트를 거둔다
        if (event.action == KeyEvent.ACTION_DOWN) {
            resetBackDoubleTap()
        }
        return super.dispatchKeyEvent(event)
    }

    private fun armBackLongPress() {
        cancelBackLongPress()
        backLongPressArmed = true
        mainHandler.postDelayed(backLongPressRunnable, BACK_LONG_PRESS_MS)
    }

    private fun cancelBackLongPress() {
        backLongPressArmed = false
        mainHandler.removeCallbacks(backLongPressRunnable)
    }

    /** 뒤로가기(←)를 길게(0.8초) 누르면: 완전 검은 화면 + 최소 밝기, 와이파이·ADB 유지. */
    private fun enterStandby() {
        if (standbyActive || isFinishing || isDestroyed) return
        cancelBackLongPress()
        resetBackDoubleTap()
        dismissOpenDialogs()
        if (overlayMode != OverlayMode.NONE) closeAppsOverlay(restoreFocus = false)
        overlayApps.animate().cancel()
        overlayApps.visibility = View.GONE

        standbyActive = true
        standbyEnteredAt = SystemClock.uptimeMillis()
        standbyAwaitingBackUp = true

        // 화면 전체를 덮는 순수 검은(#000000) 오버레이
        standbyOverlay.animate().cancel()
        standbyOverlay.alpha = 1f
        standbyOverlay.visibility = View.VISIBLE
        standbyOverlay.requestFocus()
        standbyOverlay.post { if (standbyActive) standbyOverlay.requestFocus() }

        // 배경 애니메이션·시계 갱신은 잠시 멈춰 TV CPU 를 아낀다 (복귀 시 다시 시작)
        ambient.pause()
        stopTickers()

        hideSystemBarsForStandby()

        // 밝기를 최소(0.01)로 낮춰 빛을 줄인다. 0으로 두면 일부 기기가 화면을 끄고 잠들 수 있어 0.01.
        val lp = window.attributes
        lp.screenBrightness = STANDBY_BRIGHTNESS
        window.attributes = lp
        // 화면이 꺼지거나 안드로이드 TV 화면 보호기(드림)가 시작되지 않게 계속 켜 둔다
        // → 와이파이·ADB 연결 유지
        if ((window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) == 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            standbyKeepScreenOnAdded = true
        }

        // 뒤에서 나오던 소리·음악이 있으면 즉시 멈추도록 오디오 포커스를 가져온다
        requestStandbyAudioFocus()

        // 처음 2초만 아주 옅게 안내 문구를 보여 주고 사라지게 한다 (이후 화면은 순수 검정)
        standbyHint.animate().cancel()
        standbyHint.alpha = 0f
        standbyHint.animate()
            .alpha(0.22f)
            .setDuration(220L)
            .withEndAction {
                if (standbyActive) {
                    standbyHint.animate().alpha(0f).setStartDelay(1800L).setDuration(700L).start()
                }
            }
            .start()
    }

    /** 아무 버튼·화면 전환·새 인텐트로 대기 화면에서 즉시 복귀한다. */
    private fun exitStandby(restoreFocus: Boolean = true) {
        if (!standbyActive) return
        standbyActive = false
        standbyAwaitingBackUp = false

        standbyHint.animate().cancel()
        standbyHint.alpha = 0f
        standbyOverlay.animate().cancel()
        standbyOverlay.alpha = 1f
        standbyOverlay.visibility = View.GONE

        restoreSystemBarsAfterStandby()

        // 밝기 원래대로
        val lp = window.attributes
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
        if (standbyKeepScreenOnAdded) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            standbyKeepScreenOnAdded = false
        }

        abandonStandbyAudioFocus()

        if (!isFinishing && !isDestroyed) {
            ambient.resume()
            startTickers()
            updateClock()
            if (restoreFocus) {
                mainHandler.post {
                    if (!standbyActive && !isFinishing && !isDestroyed) focusDockTile(lastDockIndex)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBarsForStandby() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val controller = window.insetsController
                if (controller != null) {
                    controller.systemBarsBehavior =
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsets.Type.systemBars())
                }
            } else {
                standbyPrevSystemUi = window.decorView.systemUiVisibility
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    )
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } catch (t: Throwable) {
            // 시스템 바 숨김에 실패해도 검은 오버레이는 그대로 동작한다
        }
    }

    @Suppress("DEPRECATION")
    private fun restoreSystemBarsAfterStandby() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.show(WindowInsets.Type.systemBars())
            } else {
                window.decorView.systemUiVisibility = standbyPrevSystemUi
            }
        } catch (t: Throwable) {
            // 무시
        }
    }

    /** AUDIOFOCUS_GAIN 으로 소리·음악을 즉시 멈춘다 (Android 8+ AudioFocusRequest, 이전은 레거시 API). */
    @Suppress("DEPRECATION")
    private fun requestStandbyAudioFocus() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioManager = am
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(standbyAudioListener)
                    .build()
                standbyAudioFocusRequest = request
                am.requestAudioFocus(request)
            } else {
                am.requestAudioFocus(
                    standbyAudioListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        } catch (t: Throwable) {
            // 오디오 포커스 요청이 실패해도 대기 화면은 계속 동작한다
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonStandbyAudioFocus() {
        val am = audioManager
        if (am != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val request = standbyAudioFocusRequest as? AudioFocusRequest
                    if (request != null) am.abandonAudioFocusRequest(request)
                } else {
                    am.abandonAudioFocus(standbyAudioListener)
                }
            } catch (t: Throwable) {
                // 무시
            }
        }
        standbyAudioFocusRequest = null
        audioManager = null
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
                // v1.6: 큰 시계 옆 작은 글씨 — `서울 12:32`
                pillSeoul.text = getString(R.string.seoul_clock_small, seoulText)
            }
        }
    }

    private fun applyPillVisibility() {
        pillSeoul.visibility = if (store.showSeoul) View.VISIBLE else View.GONE
        if (!store.showWeather) {
            pillWeather.visibility = View.GONE
            if (lastTopPill === pillWeather) lastTopPill = allAppsPill
        }
        if (!store.showGumi) {
            pillGumi.visibility = View.GONE
            if (lastTopPill === pillGumi) lastTopPill = allAppsPill
        }
        if (!store.showAir) {
            pillAir.visibility = View.GONE
            if (lastTopPill === pillAir) lastTopPill = allAppsPill
        }
    }

    // ---------- 날씨 (현재 위치 · 두 번째 도시) · 공기질 ----------

    /**
     * 첫 번째 도시(날씨·공기질 공용). v1.7 부터는 수동 고정(기본 박닌)이거나,
     * 사용자가 ‘자동 감지로 전환 (IP)’ 을 고른 경우에만 IP 감지 결과가 저장된다.
     * 저장값이 비어 있으면 기본 폴백(박닌 · 21.1696/106.0548 · Asia/Ho_Chi_Minh).
     */
    private fun currentPlace(): GeoPlace {
        return GeoPlace(
            store.firstCityName(),
            store.firstCityLat().toDouble(),
            store.firstCityLon().toDouble(),
            store.firstCityTz()
        )
    }

    private fun firstCityModeLabel(): String =
        getString(if (store.isFirstCityAuto()) R.string.city_mode_auto else R.string.city_mode_manual)

    private fun currentCityLabel(): String = currentPlace().city

    /** 두 번째 도시(기본값 구미). 사용자가 검색해 바꾸면 그 도시. */
    private fun secondPlace(): GeoPlace = GeoPlace(
        store.secondCityName(),
        store.secondCityLat().toDouble(),
        store.secondCityLon().toDouble(),
        store.secondCityTz()
    )

    private fun renderWeather() {
        // 1번 알약: 현재 위치 날씨 (IP 자동 감지, v1.6) — 도시 이름 + 아이콘 + 기온
        if (!store.showWeather) {
            pillWeather.visibility = View.GONE
        } else {
            val time = store.weatherTime()
            val temp = store.weatherTemp()
            if (time <= 0L || temp == Int.MIN_VALUE) {
                pillWeather.visibility = View.GONE
            } else {
                val (emoji, _) = WeatherRepository.describe(store.weatherCode())
                pillWeather.text = getString(R.string.pill_weather_city, currentCityLabel(), emoji, temp)
                pillWeather.visibility = View.VISIBLE
            }
        }

        // 2번 알약: 현재 위치 대기질 (v1.4 US AQI · v1.6 현재 위치 좌표 연동)
        if (!store.showAir) {
            pillAir.visibility = View.GONE
        } else {
            val time = store.airTime()
            val aqi = store.airUsAqi()
            if (time <= 0L || aqi < 0) {
                pillAir.visibility = View.GONE
            } else {
                val grade = AirQualityRepository.grade(aqi)
                val label = getString(grade.labelRes)
                val full = getString(R.string.pill_air, label, aqi)
                val sp = SpannableString(full)
                val start = full.indexOf(label)
                if (start >= 0) {
                    val color = ContextCompat.getColor(this, grade.colorRes)
                    sp.setSpan(
                        ForegroundColorSpan(color),
                        start,
                        start + label.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    sp.setSpan(
                        StyleSpan(Typeface.BOLD),
                        start,
                        start + label.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                pillAir.text = sp
                pillAir.setCompoundDrawablesWithIntrinsicBounds(grade.dotRes, 0, 0, 0)
                pillAir.visibility = View.VISIBLE
            }
        }

        // 3번 알약: 두 번째 도시 날씨 (v1.6 — 검색으로 고른 도시, 기본 구미)
        if (!store.showGumi) {
            pillGumi.visibility = View.GONE
        } else {
            val time = store.gumiWeatherTime()
            val temp = store.gumiWeatherTemp()
            if (time <= 0L || temp == Int.MIN_VALUE) {
                pillGumi.visibility = View.GONE
            } else {
                val (emoji, _) = WeatherRepository.describe(store.gumiWeatherCode())
                pillGumi.text = getString(R.string.pill_weather_city, store.secondCityName(), emoji, temp)
                pillGumi.visibility = View.VISIBLE
            }
        }

        // 보고 있던 상단 포커스 대상이 사라졌으면 기본 위치(전체 앱)로 돌려 둔다
        val top = lastTopPill
        if (top != null && top !== allAppsPill && top !== settingsPill && top.visibility != View.VISIBLE) {
            lastTopPill = allAppsPill
        }
    }

    private fun weatherStale(timeMs: Long): Boolean {
        val age = System.currentTimeMillis() - timeMs
        return timeMs <= 0L || age < 0L || age >= WEATHER_TTL_MS
    }

    /** 현재 위치 캐시가 오래됐는지(6시간). 캐시가 아예 없으면 true. */
    private fun locationStale(): Boolean {
        val time = store.curLocTime()
        val age = System.currentTimeMillis() - time
        return time <= 0L || age < 0L || age >= LOCATION_TTL_MS
    }

    /**
     * 날씨·대기질을 새로 불러온다.
     * v1.7: 첫 번째 도시가 수동 고정이면 IP 조회(LocationRepository.detect)를 아예 하지 않고
     * 저장된 그 도시 좌표·타임존으로 1번 날씨와 공기질을 함께 불러온다.
     * IP 자동 감지 모드일 때만 위치 캐시가 6시간 넘게 오래됐으면 IP 위치를 다시 감지하고,
     * 위치가 바뀌면 같은 좌표·타임존으로 현재 위치 날씨와 대기질을 함께 다시 불러온다.
     * 두 번째 도시 날씨는 저장된 두 번째 도시 좌표로 불러온다.
     */
    private fun refreshWeather(force: Boolean, forceLocation: Boolean = false) {
        if (!store.showWeather && !store.showGumi && !store.showAir) {
            pillWeather.visibility = View.GONE
            pillGumi.visibility = View.GONE
            pillAir.visibility = View.GONE
            return
        }
        val showCur = store.showWeather
        val showSecond = store.showGumi
        val showAir = store.showAir
        // v1.7: 첫 번째 도시가 수동 고정이면 IP 자동 감지를 하지 않는다
        val autoLoc = store.isFirstCityAuto()
        val needCur = showCur && (force || weatherStale(store.weatherTime()))
        val needSecond = showSecond && (force || weatherStale(store.gumiWeatherTime()))
        val needAir = showAir && (force || weatherStale(store.airTime()))
        val needLoc = autoLoc && (showCur || showAir) && (forceLocation || locationStale())
        // 캐시가 있으면 먼저 보여 주고,
        renderWeather()
        if (!needCur && !needSecond && !needAir && !needLoc) return
        if (weatherLoading) {
            // 불러오는 중에 새 요청(도시 변경·위치 강제 갱신)이 오면 끝난 뒤 한 번 더 불러온다
            weatherReloadPending = true
            return
        }
        weatherLoading = true
        val epoch = weatherEpoch
        val curBefore = currentPlace()
        val second = secondPlace()
        weatherWorker.execute {
            // 1) IP 자동 감지 모드이고 위치가 오래됐을 때만 IP 로 다시 감지 (수동 고정이면 호출 안 함)
            val detected: GeoPlace? = if (needLoc) {
                try {
                    LocationRepository.detect()
                } catch (t: Throwable) {
                    null
                }
            } else {
                null
            }
            val locChanged = detected != null && LocationRepository.isDifferentPlace(curBefore, detected)
            // 수동 고정이면 감지 결과를 쓰지 않고 저장된 도시를 그대로 쓴다
            val usePlace = if (autoLoc) (detected ?: curBefore) else curBefore
            // 2) 첫 번째 도시 날씨 (위치가 바뀌었으면 캐시가 신선해도 다시)
            val curWeather = if (showCur && (needCur || locChanged)) {
                try {
                    WeatherRepository.fetchAt(usePlace.lat, usePlace.lon, usePlace.tz)
                } catch (t: Throwable) {
                    null
                }
            } else {
                null
            }
            // 3) 두 번째 도시 날씨
            val secondWeather = if (showSecond && needSecond) {
                try {
                    WeatherRepository.fetchAt(second.lat, second.lon, second.tz)
                } catch (t: Throwable) {
                    null
                }
            } else {
                null
            }
            // 4) 대기질 — 첫 번째 도시와 같은 좌표·타임존
            val air = if (showAir && (needAir || locChanged)) {
                try {
                    AirQualityRepository.fetchAt(usePlace.lat, usePlace.lon, usePlace.tz)
                } catch (t: Throwable) {
                    null
                }
            } else {
                null
            }
            mainHandler.post {
                weatherLoading = false
                if (isFinishing || isDestroyed) return@post
                val now = System.currentTimeMillis()
                // 불러오는 중에 첫 번째 도시가 바뀜(수동 선택·자동 전환) → 이 결과는 버리고 새 설정으로 다시 받는다
                if (epoch != weatherEpoch) {
                    weatherReloadPending = false
                    refreshWeather(force = true)
                    return@post
                }
                if (detected != null) {
                    store.saveCurrentLocation(detected.city, detected.lat, detected.lon, detected.tz, now)
                    if (locChanged) {
                        // 위치가 바뀌면 이전 위치의 캐시는 지우고 새 좌표로 다시 채운다
                        store.saveWeather(0, -1, 0L)
                        store.saveAir(Float.NaN, Float.NaN, -1, "", 0L)
                    }
                }
                if (curWeather != null) {
                    store.saveWeather(curWeather.tempC, curWeather.code, now)
                }
                if (secondWeather != null) {
                    store.saveGumiWeather(secondWeather.tempC, secondWeather.code, now)
                }
                if (air != null) {
                    store.saveAir(air.pm25, air.pm10, air.usAqi, air.observedAt, now)
                }
                renderWeather()
                if (weatherReloadPending) {
                    weatherReloadPending = false
                    refreshWeather(force = true)
                }
            }
        }
    }

    // ---------- 대기질 자세히 보기 (v1.4 · US AQI) ----------

    /** 설정의 ‘대기질 자세히 보기’: US AQI · PM2.5 · PM10 · 관측 시각 · US AQI 기준 자세히 보기. */
    private fun showAirDialog() {
        val time = store.airTime()
        val aqi = store.airUsAqi()
        if (time <= 0L || aqi < 0) {
            toast(getString(R.string.air_dialog_nodata))
            return
        }
        val grade = AirQualityRepository.grade(aqi)
        val gradeLabel = getString(grade.labelRes)
        val pm25 = store.airPm25()
        val pm10 = store.airPm10()
        val observed = store.airObserved()
        val stamp = if (observed.length >= 16) observed.substring(11, 16) else observed

        val sb = StringBuilder()
        sb.append(getString(R.string.air_dialog_aqi, aqi, gradeLabel))
        sb.append('\n').append(getString(R.string.air_dialog_pm25, formatAirValue(pm25)))
        sb.append('\n').append(getString(R.string.air_dialog_pm10, formatAirValue(pm10)))
        sb.append("\n\n").append(getString(R.string.air_dialog_scale))
        if (stamp.isNotBlank()) sb.append('\n').append(getString(R.string.air_dialog_updated, stamp))

        dismissSilently(alertDialog)
        alertDialog = null
        val d = AlertDialog.Builder(this)
            .setTitle(getString(R.string.air_dialog_title, currentCityLabel(), gradeLabel))
            .setMessage(sb.toString())
            .setPositiveButton(R.string.dialog_close, null)
            .create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
        }
        d.setOnDismissListener {
            if (alertDialog === d) alertDialog = null
        }
        alertDialog = d
        d.show()
    }

    private fun formatAirValue(value: Float): String =
        String.format(Locale.US, "%.1f", if (value.isNaN()) 0f else value)

    // ---------- 설치된 앱 ----------

    private fun reloadApps() {
        if (loadingApps) {
            reloadPending = true
            return
        }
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

                if (reloadPending) {
                    reloadPending = false
                    reloadApps()
                    return@post
                }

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
        // v1.2: 16:9 배너는 FIT_CENTER(어두운 라운드 컨테이너)로 잘림 없이, 정사각 배너는 꽉 차게,
        // 배너가 없으면 정사각 런처 아이콘을 가운데에 그린다.
        AppIconBinder.bindDock(iconView, app)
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
        if (target != null && target.visibility == View.VISIBLE && target.isFocusable) {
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
            showGridActionSheet(app, position)
        } else if (overlayMode == OverlayMode.PICKER) {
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
            mainHandler.post { maybeShowUpdateDialog() }
        } else {
            // 앱을 바로 실행할 때는 페이드 없이 즉시 닫아 포커스가 뒤에 남는 일을 막는다.
            overlayApps.animate().cancel()
            overlayApps.alpha = 0f
            overlayApps.visibility = View.GONE
        }
    }

    // ---------- 앱 액션 시트 (OK 길게 / 메뉴) ----------

    private data class SheetAction(
        val label: String,
        val enabled: Boolean = true,
        val onClick: () -> Unit
    )

    private fun showActionSheet(
        title: String,
        subtitle: String,
        actions: List<SheetAction>,
        onDismissFocus: (() -> Unit)? = null
    ) {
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
        name.text = title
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
        sub.text = subtitle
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

        var firstEnabled: TextView? = null
        for (action in actions) {
            val btn = makeSheetButton(action.label, action.enabled) {
                dialog.dismiss()
                action.onClick()
            }
            if (action.enabled && firstEnabled == null) firstEnabled = btn
            root.addView(btn)
        }

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(0x00000000))
        dialog.window?.setDimAmount(0.55f)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setGravity(Gravity.CENTER)
        dialog.setOnShowListener {
            dialog.window?.setLayout(dp(350), WindowManager.LayoutParams.WRAP_CONTENT)
            firstEnabled?.requestFocus()
        }
        dialog.setOnDismissListener {
            if (actionDialog === dialog) actionDialog = null
            if (!isFinishing && overlayMode == OverlayMode.NONE) onDismissFocus?.invoke()
        }
        actionDialog = dialog
        dialog.show()
    }

    private fun showDockActionSheet(app: AppEntry, position: Int) {
        val pinnedCount = pinnedOrder.count { pkg -> installedApps.any { it.packageName == pkg } }
        showActionSheet(
            title = app.label,
            subtitle = app.packageName,
            actions = listOf(
                SheetAction(getString(R.string.action_open)) { launchApp(app) },
                SheetAction(getString(R.string.action_move_left), position > 0) {
                    pinnedOrder = store.move(app.packageName, -1)
                    renderDock(preferIndex = (position - 1).coerceAtLeast(0))
                },
                SheetAction(getString(R.string.action_move_right), position < pinnedCount - 1) {
                    pinnedOrder = store.move(app.packageName, 1)
                    renderDock(preferIndex = (position + 1).coerceAtLeast(0))
                },
                SheetAction(getString(R.string.action_remove)) {
                    pinnedOrder = store.unpin(app.packageName)
                    toast(getString(R.string.toast_unpinned, app.label))
                    renderDock(preferIndex = position.coerceAtMost(pinnedCount - 2).coerceAtLeast(0))
                },
                SheetAction(getString(R.string.action_uninstall)) { requestUninstall(app) }
            ),
            onDismissFocus = { focusDockTile(lastDockIndex) }
        )
    }

    private fun showGridActionSheet(app: AppEntry, position: Int) {
        val pinned = pinnedOrder.contains(app.packageName)
        showActionSheet(
            title = app.label,
            subtitle = app.packageName,
            actions = listOf(
                SheetAction(getString(R.string.action_open)) {
                    closeAppsOverlay(restoreFocus = false)
                    launchApp(app)
                },
                SheetAction(getString(R.string.action_uninstall)) { requestUninstall(app) },
                SheetAction(
                    if (pinned) getString(R.string.action_remove) else getString(R.string.action_pin)
                ) { togglePin(app, position) },
                SheetAction(getString(R.string.dialog_close)) { }
            ),
            onDismissFocus = null
        )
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

    // ---------- 앱 삭제 (언인스톨) ----------

    private fun requestUninstall(app: AppEntry) {
        if (app.packageName == packageName) {
            toast(getString(R.string.toast_cannot_uninstall_self))
            return
        }
        val ai: ApplicationInfo? = try {
            packageManager.getApplicationInfo(app.packageName, 0)
        } catch (t: Throwable) {
            null
        }
        val isSystem = ai != null &&
            (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        if (isSystem) {
            showSystemAppDialog(app)
            return
        }
        val uri = Uri.parse("package:${app.packageName}")
        try {
            val intent = Intent(Intent.ACTION_DELETE, uri)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            return
        } catch (t: Throwable) {
            // 아래 대체 경로
        }
        try {
            @Suppress("DEPRECATION")
            val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, uri)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            return
        } catch (t: Throwable) {
            // 아래 대체 경로
        }
        // 삭제 화면을 못 열면 앱 정보 설정으로 안내한다.
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (t: Throwable) {
            // 아래 토스트
        }
        toast(getString(R.string.toast_uninstall_unavailable))
    }

    private fun showSystemAppDialog(app: AppEntry) {
        dismissSilently(alertDialog)
        alertDialog = null
        val d = AlertDialog.Builder(this)
            .setTitle(R.string.uninstall_system_title)
            .setMessage(getString(R.string.uninstall_system_message, app.label))
            .setNegativeButton(R.string.dialog_close, null)
            .setPositiveButton(R.string.launcher_open_app_info) { _, _ ->
                openAppDetails(app.packageName)
            }
            .create()
        alertDialog = d
        d.show()
    }

    private fun openAppDetails(pkg: String) {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$pkg")
            )
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (t: Throwable) {
            openSystemIntent(Settings.ACTION_SETTINGS)
        }
    }

    // ---------- 기본 런처 ----------

    /** 우리집 홈을 제외하고 지금 켜져 있는(활성) HOME 런처들. */
    private fun findOtherHomeLaunchers(): List<ResolveInfo> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved: List<ResolveInfo> = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (t: Throwable) {
            emptyList()
        }
        val seen = HashSet<String>()
        val out = ArrayList<ResolveInfo>()
        for (info in resolved) {
            val ai = info.activityInfo ?: continue
            val pkg = ai.packageName ?: continue
            if (pkg == packageName) continue
            if (!ai.enabled) continue
            val appInfo = ai.applicationInfo
            if (appInfo != null && !appInfo.enabled) continue
            if (!seen.add(pkg)) continue
            out.add(info)
        }
        return out
    }

    private fun launcherLabel(info: ResolveInfo): String {
        val fallback = info.activityInfo?.packageName ?: ""
        return try {
            info.loadLabel(packageManager)?.toString()?.trim().orEmpty().ifEmpty { fallback }
        } catch (t: Throwable) {
            fallback
        }
    }

    /** 사용자가 꺼 둔(disable-user) 흔한 TV 기본 런처 중 비활성화된 것. */
    private fun findDisabledKnownLaunchers(): List<Pair<String, String>> {
        val pm = packageManager
        val out = ArrayList<Pair<String, String>>()
        for (pkg in KNOWN_TV_LAUNCHERS) {
            val info: ApplicationInfo? = try {
                pm.getApplicationInfo(pkg, 0)
            } catch (t: Throwable) {
                try {
                    pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
                } catch (t2: Throwable) {
                    null
                }
            }
            if (info == null) continue
            if (info.enabled) continue
            val label = try {
                pm.getApplicationLabel(info).toString().trim().ifEmpty { pkg }
            } catch (t: Throwable) {
                pkg
            }
            out.add(pkg to label)
        }
        return out
    }

    private fun goToDefaultLauncher() {
        val launchers = findOtherHomeLaunchers()
        if (launchers.size == 1) {
            launchHomeLauncher(launchers[0])
            return
        }
        if (launchers.size > 1) {
            showLauncherChooser(launchers)
            return
        }
        showNoLauncherDialog()
    }

    private fun launchHomeLauncher(info: ResolveInfo) {
        val ai = info.activityInfo ?: return
        val label = launcherLabel(info)
        try {
            val intent = Intent(Intent.ACTION_MAIN)
            intent.addCategory(Intent.CATEGORY_HOME)
            intent.setClassName(ai.packageName, ai.name)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            toast(getString(R.string.toast_launcher_opened, label))
            return
        } catch (t: Throwable) {
            // 아래 대체 경로
        }
        try {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            home.setPackage(ai.packageName)
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(home)
            toast(getString(R.string.toast_launcher_opened, label))
            return
        } catch (t: Throwable) {
            // 아래 토스트
        }
        toast(getString(R.string.toast_no_other_launcher))
    }

    private fun showLauncherChooser(launchers: List<ResolveInfo>) {
        dismissSilently(chooserDialog)
        chooserDialog = null

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val padH = dp(20)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundResource(R.drawable.bg_modal_panel)
        root.setPadding(padH, dp(18), padH, dp(14))

        val name = TextView(this)
        name.text = getString(R.string.launcher_chooser_title)
        name.setTextColor(ContextCompat.getColor(this, R.color.cream))
        name.textSize = 17f
        root.addView(
            name,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val sub = TextView(this)
        sub.text = getString(R.string.launcher_chooser_sub)
        sub.setTextColor(ContextCompat.getColor(this, R.color.text_faint))
        sub.textSize = 11f
        val subLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        subLp.topMargin = dp(3)
        subLp.bottomMargin = dp(10)
        root.addView(sub, subLp)

        var first: TextView? = null
        for (info in launchers) {
            val label = launcherLabel(info)
            val btn = makeSheetButton(label, true) {
                dialog.dismiss()
                launchHomeLauncher(info)
            }
            if (first == null) first = btn
            root.addView(btn)
        }
        val closeBtn = makeSheetButton(getString(R.string.dialog_close), true) { dialog.dismiss() }
        root.addView(closeBtn)

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(0x00000000))
        dialog.window?.setDimAmount(0.55f)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setGravity(Gravity.CENTER)
        dialog.setOnShowListener {
            dialog.window?.setLayout(dp(350), WindowManager.LayoutParams.WRAP_CONTENT)
            first?.requestFocus()
        }
        dialog.setOnDismissListener {
            if (chooserDialog === dialog) chooserDialog = null
        }
        chooserDialog = dialog
        dialog.show()
    }

    private fun showNoLauncherDialog() {
        dismissSilently(alertDialog)
        alertDialog = null
        val disabled = findDisabledKnownLaunchers()
        val message: String
        val targetPkg: String?
        if (disabled.isNotEmpty()) {
            val (pkg, label) = disabled[0]
            targetPkg = pkg
            message = getString(R.string.launcher_none_message, label, pkg)
        } else {
            targetPkg = null
            message = getString(R.string.launcher_none_message_generic)
        }
        val d = AlertDialog.Builder(this)
            .setTitle(R.string.launcher_none_title)
            .setMessage(message)
            .setNegativeButton(R.string.dialog_close, null)
            .setPositiveButton(R.string.launcher_open_system_app_settings) { _, _ ->
                openAppSettingsForLauncher(targetPkg)
            }
            .create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
        }
        alertDialog = d
        d.show()
    }

    private fun openAppSettingsForLauncher(pkg: String?) {
        if (!pkg.isNullOrEmpty()) {
            try {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$pkg")
                )
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                return
            } catch (t: Throwable) {
                // 아래 대체 경로
            }
        }
        for (action in listOf(
            Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS,
            Settings.ACTION_HOME_SETTINGS,
            Settings.ACTION_SETTINGS
        )) {
            try {
                val intent = Intent(action)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                return
            } catch (t: Throwable) {
                // 다음 대체 경로
            }
        }
        toast(getString(R.string.toast_settings_unavailable))
    }

    // ---------- 다운로드 파일 정리 ----------

    private data class DownloadFile(
        val file: File,
        val name: String,
        val size: Long,
        val modified: Long,
        val isApk: Boolean,
        val folderLabel: String
    )

    private fun hasDownloadsAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= 30) {
            try {
                Environment.isExternalStorageManager()
            } catch (t: Throwable) {
                false
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun openDownloadsCleanup() {
        if (hasDownloadsAccess()) {
            showDownloadsDialog()
            return
        }
        if (Build.VERSION.SDK_INT >= 30) {
            showAllFilesAccessDialog()
            return
        }
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ),
                REQ_STORAGE_PERMISSION
            )
            return
        }
        showDownloadsDialog()
    }

    private fun showAllFilesAccessDialog() {
        dismissSilently(alertDialog)
        alertDialog = null
        val d = AlertDialog.Builder(this)
            .setTitle(R.string.downloads_permission_title)
            .setMessage(R.string.downloads_permission_message)
            .setNegativeButton(R.string.dialog_close, null)
            .setPositiveButton(R.string.downloads_permission_open) { _, _ ->
                openAllFilesAccessSettings()
            }
            .create()
        alertDialog = d
        d.show()
    }

    private fun openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                pendingOpenDownloadsAfterPermission = true
                return
            } catch (t: Throwable) {
                // 아래 대체 경로
            }
            try {
                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                pendingOpenDownloadsAfterPermission = true
                return
            } catch (t: Throwable) {
                // 아래 대체 경로
            }
        }
        // 마지막 대체: 우리집 홈 앱 정보 화면
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            pendingOpenDownloadsAfterPermission = true
        } catch (t: Throwable) {
            toast(getString(R.string.toast_settings_unavailable))
        }
    }

    private fun downloadDirectories(): List<Pair<File, String>> {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val root = Environment.getExternalStorageDirectory()
        val list = ArrayList<Pair<File, String>>()
        val seen = HashSet<String>()

        fun add(dir: File, label: String) {
            try {
                if (!dir.exists() || !dir.isDirectory) return
                val key = dir.canonicalPath
                if (seen.add(key)) list.add(dir to label)
            } catch (t: Throwable) {
                // 접근 못 하는 경로는 건너뛴다
            }
        }

        add(downloads, "")
        add(File(downloads, "Downloader"), "Downloader")
        add(File(root, "Downloader"), "Downloader")
        return list
    }

    private fun fileSize(file: File): Long = try {
        file.length()
    } catch (t: Throwable) {
        0L
    }

    private fun scanDownloadFiles(): List<DownloadFile> {
        val out = ArrayList<DownloadFile>()
        for ((dir, label) in downloadDirectories()) {
            val files = try {
                dir.listFiles()
            } catch (t: Throwable) {
                null
            } ?: continue
            for (f in files) {
                if (f == null) continue
                val isFile = try {
                    f.isFile
                } catch (t: Throwable) {
                    false
                }
                if (!isFile) continue
                val name = f.name
                if (name.isEmpty() || name.startsWith(".")) continue
                val isApk = name.endsWith(".apk", ignoreCase = true)
                val modified = try {
                    f.lastModified()
                } catch (t: Throwable) {
                    0L
                }
                out.add(
                    DownloadFile(
                        file = f,
                        name = name,
                        size = fileSize(f),
                        modified = modified,
                        isApk = isApk,
                        folderLabel = label
                    )
                )
            }
        }
        out.sortWith(Comparator<DownloadFile> { a, b ->
            when {
                a.isApk != b.isApk -> if (a.isApk) -1 else 1
                a.modified != b.modified -> b.modified.compareTo(a.modified)
                else -> a.name.compareTo(b.name, ignoreCase = true)
            }
        })
        return out
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
        if (bytes >= 1024L) {
            return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        }
        return "$bytes B"
    }

    private fun showDownloadsDialog() {
        dismissSilently(fileDialog)
        fileDialog = null

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val padH = dp(26)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundResource(R.drawable.bg_modal_panel)
        root.setPadding(padH, dp(22), padH, dp(20))

        // 헤더
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL

        val title = TextView(this)
        title.text = getString(R.string.downloads_title)
        title.setTextColor(ContextCompat.getColor(this, R.color.cream))
        title.textSize = 22f
        title.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        title.includeFontPadding = false
        title.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        header.addView(title)

        val brand = TextView(this)
        brand.text = getString(R.string.brand_label)
        brand.setTextColor(ContextCompat.getColor(this, R.color.amber_soft))
        brand.textSize = 12f
        brand.letterSpacing = 0.16f
        brand.includeFontPadding = false
        header.addView(brand)

        root.addView(
            header,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        // 요약
        val summary = TextView(this)
        summary.text = getString(R.string.downloads_summary_empty)
        summary.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
        summary.textSize = 12f
        summary.includeFontPadding = false
        val summaryLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        summaryLp.topMargin = dp(8)
        root.addView(summary, summaryLp)

        // 파일 목록 (스크롤)
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.clipToPadding = false
        val scrollLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(62))
        scrollLp.topMargin = dp(10)
        root.addView(scroll, scrollLp)

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        scroll.addView(
            box,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        // 아래 버튼들
        val btnRow = LinearLayout(this)
        btnRow.orientation = LinearLayout.HORIZONTAL
        btnRow.gravity = Gravity.END or Gravity.CENTER_VERTICAL

        val deleteAll = makePillAction(
            getString(R.string.downloads_delete_all_apk_none),
            R.drawable.bg_chip_option
        )
        deleteAll.layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) }

        val close = makePillAction(getString(R.string.dialog_close), R.drawable.bg_glass_pill)
        close.layoutParams = LinearLayout.LayoutParams(dp(112), dp(44))

        btnRow.addView(deleteAll)
        btnRow.addView(close)
        val btnLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        btnLp.topMargin = dp(12)
        root.addView(btnRow, btnLp)

        downloadsRowsBox = box
        downloadsScroll = scroll
        downloadsSummaryView = summary
        downloadsDeleteAllView = deleteAll
        downloadsCloseView = close

        deleteAll.setOnClickListener { confirmDeleteAllApks() }
        close.setOnClickListener { dialog.dismiss() }

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(0x00000000))
        dialog.window?.setDimAmount(0.6f)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setGravity(Gravity.CENTER)
        dialog.setOnShowListener {
            val dm = resources.displayMetrics
            val width = minOf(dp(680), dm.widthPixels - dp(64))
            dialog.window?.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.setOnDismissListener {
            if (fileDialog === dialog) fileDialog = null
            if (downloadsRowsBox === box) {
                downloadsRowsBox = null
                downloadsScroll = null
                downloadsSummaryView = null
                downloadsDeleteAllView = null
                downloadsCloseView = null
            }
        }
        fileDialog = dialog
        dialog.show()
        refreshDownloadList()
    }

    private fun makePillAction(text: String, backgroundRes: Int): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 14f
        tv.gravity = Gravity.CENTER
        tv.includeFontPadding = false
        tv.setPadding(dp(16), 0, dp(16), 0)
        tv.setBackgroundResource(backgroundRes)
        tv.setTextColor(ContextCompat.getColorStateList(this, R.color.chip_text))
        tv.isFocusable = true
        tv.isClickable = true
        tv.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(44)
        )
        return tv
    }

    private fun refreshDownloadList() {
        val box = downloadsRowsBox ?: return
        val scroll = downloadsScroll ?: return
        val summaryView = downloadsSummaryView ?: return
        val deleteAllView = downloadsDeleteAllView ?: return
        val closeView = downloadsCloseView

        val entries = scanDownloadFiles()
        box.removeAllViews()

        val apkEntries = entries.filter { it.isApk }
        val totalBytes = entries.fold(0L) { acc, e -> acc + e.size }
        val apkBytes = apkEntries.fold(0L) { acc, e -> acc + e.size }

        summaryView.text = if (entries.isEmpty()) {
            getString(R.string.downloads_summary_empty)
        } else {
            getString(R.string.downloads_summary, entries.size, apkEntries.size, formatBytes(totalBytes))
        }

        var firstRow: View? = null
        if (entries.isEmpty()) {
            val empty = TextView(this)
            empty.text = getString(R.string.downloads_empty)
            empty.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
            empty.textSize = 14f
            empty.gravity = Gravity.CENTER
            empty.includeFontPadding = false
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(104)
            )
            box.addView(empty, lp)
        } else {
            for ((index, entry) in entries.withIndex()) {
                val row = makeDownloadRow(entry)
                if (index == 0) firstRow = row
                box.addView(row)
            }
        }

        if (apkEntries.isEmpty()) {
            deleteAllView.text = getString(R.string.downloads_delete_all_apk_none)
            deleteAllView.isEnabled = false
            deleteAllView.isFocusable = false
            deleteAllView.alpha = 0.35f
        } else {
            deleteAllView.text = getString(
                R.string.downloads_delete_all_apk,
                apkEntries.size,
                formatBytes(apkBytes)
            )
            deleteAllView.isEnabled = true
            deleteAllView.isFocusable = true
            deleteAllView.alpha = 1f
            deleteAllView.isClickable = true
        }

        // 내용 길이에 맞춰 목록 스크롤 높이를 조정한다 (최대 310dp)
        val rowCount = if (entries.isEmpty()) 1 else entries.size
        val perRow = if (entries.isEmpty()) dp(104) else dp(62)
        val contentHeight = rowCount * perRow + dp(4)
        val scrollHeight = minOf(dp(310), maxOf(dp(62), contentHeight))
        val lp = scroll.layoutParams as? LinearLayout.LayoutParams
        if (lp != null) {
            lp.height = scrollHeight
            scroll.layoutParams = lp
        } else {
            scroll.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                scrollHeight
            )
        }

        val focusTarget = firstRow ?: closeView ?: deleteAllView
        mainHandler.post {
            if (fileDialog?.isShowing == true) focusTarget.requestFocus()
        }
    }

    private fun makeDownloadRow(entry: DownloadFile): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setBackgroundResource(R.drawable.bg_setting_row)
        row.isClickable = true
        row.isFocusable = true
        val pad = dp(16)
        row.setPadding(pad, 0, pad, 0)
        row.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(56)
        ).apply { topMargin = dp(6) }

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

        val nameView = TextView(this)
        nameView.text = entry.name
        nameView.setTextColor(ContextCompat.getColorStateList(this, R.color.setting_title))
        nameView.textSize = 15f
        nameView.maxLines = 1
        nameView.ellipsize = TextUtils.TruncateAt.MIDDLE
        nameView.includeFontPadding = false
        texts.addView(nameView)

        val subView = TextView(this)
        val date = downloadsDateFormat.format(Date(entry.modified))
        val size = formatBytes(entry.size)
        subView.text = if (entry.folderLabel.isEmpty()) {
            getString(R.string.downloads_item_sub, size, date)
        } else {
            getString(R.string.downloads_item_sub_folder, entry.folderLabel, size, date)
        }
        subView.setTextColor(ContextCompat.getColorStateList(this, R.color.setting_sub))
        subView.textSize = 11f
        subView.maxLines = 1
        subView.ellipsize = TextUtils.TruncateAt.END
        val subLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        subLp.topMargin = dp(3)
        texts.addView(subView, subLp)

        row.addView(texts)

        val tag = TextView(this)
        if (entry.isApk) {
            tag.text = getString(R.string.downloads_apk_badge)
            tag.setBackgroundResource(R.drawable.bg_apk_badge)
            tag.setTextColor(ContextCompat.getColor(this, R.color.badge_text))
            tag.textSize = 11f
            tag.gravity = Gravity.CENTER
            tag.includeFontPadding = false
            tag.setPadding(dp(8), dp(3), dp(8), dp(3))
            val tagLp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            tagLp.marginStart = dp(10)
            row.addView(tag, tagLp)
        } else {
            tag.text = getString(R.string.downloads_delete_hint)
            tag.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
            tag.textSize = 12f
            val tagLp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            tagLp.marginStart = dp(10)
            row.addView(tag, tagLp)
        }

        row.setOnFocusChangeListener { v, hasFocus -> v.isSelected = hasFocus }
        row.setOnClickListener { confirmDeleteFile(entry) }
        return row
    }

    private fun confirmDeleteFile(entry: DownloadFile) {
        dismissSilently(alertDialog)
        alertDialog = null
        val d = AlertDialog.Builder(this)
            .setTitle(R.string.downloads_confirm_title)
            .setMessage(
                getString(
                    R.string.downloads_confirm_message,
                    entry.name,
                    formatBytes(entry.size)
                )
            )
            .setNegativeButton(R.string.downloads_delete_no, null)
            .setPositiveButton(R.string.downloads_delete_yes) { _, _ ->
                deleteDownloadFile(entry)
            }
            .create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_NEGATIVE)?.requestFocus()
        }
        alertDialog = d
        d.show()
    }

    private fun deleteDownloadFile(entry: DownloadFile) {
        val ok = try {
            entry.file.delete()
        } catch (t: Throwable) {
            false
        }
        if (ok) {
            toast(getString(R.string.downloads_deleted, entry.name))
        } else {
            toast(getString(R.string.downloads_delete_failed, entry.name))
        }
        refreshDownloadList()
    }

    private fun confirmDeleteAllApks() {
        val apks = scanDownloadFiles().filter { it.isApk }
        if (apks.isEmpty()) return
        val total = apks.fold(0L) { acc, e -> acc + e.size }
        dismissSilently(alertDialog)
        alertDialog = null
        val d = AlertDialog.Builder(this)
            .setTitle(R.string.downloads_confirm_title)
            .setMessage(
                getString(
                    R.string.downloads_confirm_all_message,
                    apks.size,
                    formatBytes(total)
                )
            )
            .setNegativeButton(R.string.downloads_delete_no, null)
            .setPositiveButton(R.string.downloads_delete_yes) { _, _ ->
                var deleted = 0
                for (a in apks) {
                    val ok = try {
                        a.file.delete()
                    } catch (t: Throwable) {
                        false
                    }
                    if (ok) deleted++
                }
                when {
                    deleted == apks.size -> toast(getString(R.string.downloads_deleted_many, deleted))
                    deleted > 0 -> toast(
                        getString(R.string.downloads_deleted_many_partial, apks.size, deleted)
                    )
                    else -> toast(getString(R.string.downloads_delete_failed, "APK"))
                }
                refreshDownloadList()
            }
            .create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_NEGATIVE)?.requestFocus()
        }
        alertDialog = d
        d.show()
    }

    // ---------- 첫 번째·두 번째 도시 검색 대화상자 (v1.6 · v1.7 첫 번째 도시 추가) ----------

    /** 검색 대화상자가 어느 알약의 도시를 바꿀지 (v1.7) */
    private enum class CityTarget { FIRST, SECOND }

    /**
     * 도시를 검색하는 리모컨 친화적 대화상자.
     * - target = FIRST → 첫 번째 날씨·공기질 도시(수동 고정). 아래 버튼은 ‘자동 감지로 전환 (IP)’
     * - target = SECOND → 두 번째 날씨 도시. 아래 버튼은 ‘도시 지우기 (숨김)’
     * EditText(IME 검색 버튼) + 검색 버튼 + 결과 목록(방향키 이동 · OK 선택 저장) + 아래 버튼 + 닫기.
     */
    private fun showCitySearchDialog(
        returnFocus: View? = null,
        target: CityTarget = CityTarget.SECOND
    ) {
        val isFirst = target == CityTarget.FIRST
        dismissSilently(cityDialog)
        cityDialog = null

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val padH = dp(22)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundResource(R.drawable.bg_modal_panel)
        root.setPadding(padH, dp(20), padH, dp(18))

        val title = TextView(this)
        title.text = getString(if (isFirst) R.string.city_search_title_first else R.string.city_search_title)
        title.setTextColor(ContextCompat.getColor(this, R.color.cream))
        title.textSize = 20f
        title.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        title.includeFontPadding = false
        root.addView(
            title,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val sub = TextView(this)
        sub.text = if (isFirst) {
            getString(R.string.city_search_sub_first, store.firstCityName(), firstCityModeLabel())
        } else {
            getString(R.string.city_search_sub, store.secondCityName())
        }
        sub.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
        sub.textSize = 11f
        sub.includeFontPadding = false
        val subLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        subLp.topMargin = dp(5)
        subLp.bottomMargin = dp(12)
        root.addView(sub, subLp)

        // 입력 줄: EditText + 검색 버튼
        val inputRow = LinearLayout(this)
        inputRow.orientation = LinearLayout.HORIZONTAL
        inputRow.gravity = Gravity.CENTER_VERTICAL

        val edit = EditText(this)
        edit.id = View.generateViewId()
        edit.hint = getString(R.string.city_search_hint)
        edit.setTextSize(15f)
        edit.setTextColor(ContextCompat.getColor(this, R.color.cream))
        edit.setHintTextColor(ContextCompat.getColor(this, R.color.text_muted))
        edit.inputType = InputType.TYPE_CLASS_TEXT
        edit.imeOptions = EditorInfo.IME_ACTION_SEARCH
        edit.setSingleLine(true)
        edit.setBackgroundResource(R.drawable.bg_city_input)
        edit.setPadding(dp(14), 0, dp(14), 0)
        edit.isFocusable = true
        edit.isFocusableInTouchMode = true
        edit.layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f)
        inputRow.addView(edit)

        val searchBtn = makePillAction(getString(R.string.city_search_action), R.drawable.bg_chip_option)
        searchBtn.id = View.generateViewId()
        searchBtn.layoutParams = LinearLayout.LayoutParams(dp(96), dp(46)).apply { marginStart = dp(8) }
        inputRow.addView(searchBtn)

        root.addView(
            inputRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val status = TextView(this)
        status.text = getString(R.string.city_search_status_idle)
        status.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
        status.textSize = 12f
        status.includeFontPadding = false
        val statusLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        statusLp.topMargin = dp(10)
        root.addView(status, statusLp)

        // 결과 목록 (스크롤)
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.clipToPadding = false
        scroll.visibility = View.GONE
        val scrollLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56))
        scrollLp.topMargin = dp(8)
        root.addView(scroll, scrollLp)

        val resultsBox = LinearLayout(this)
        resultsBox.orientation = LinearLayout.VERTICAL
        scroll.addView(
            resultsBox,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        // 아래 버튼: 도시 지우기(숨김) · 닫기
        val btnRow = LinearLayout(this)
        btnRow.orientation = LinearLayout.HORIZONTAL
        btnRow.gravity = Gravity.END or Gravity.CENTER_VERTICAL

        val clearBtn = makePillAction(
            getString(if (isFirst) R.string.city_search_auto else R.string.city_search_clear),
            R.drawable.bg_chip_option
        )
        clearBtn.id = View.generateViewId()
        clearBtn.layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) }

        val closeBtn = makePillAction(getString(R.string.dialog_close), R.drawable.bg_glass_pill)
        closeBtn.id = View.generateViewId()
        closeBtn.layoutParams = LinearLayout.LayoutParams(dp(100), dp(44))

        btnRow.addView(clearBtn)
        btnRow.addView(closeBtn)
        val btnLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        btnLp.topMargin = dp(12)
        root.addView(btnRow, btnLp)

        edit.nextFocusRightId = searchBtn.id
        searchBtn.nextFocusLeftId = edit.id
        clearBtn.nextFocusRightId = closeBtn.id
        closeBtn.nextFocusLeftId = clearBtn.id
        edit.nextFocusDownId = clearBtn.id
        searchBtn.nextFocusDownId = clearBtn.id
        clearBtn.nextFocusUpId = edit.id
        closeBtn.nextFocusUpId = edit.id

        fun bindResults(query: String, results: List<CityResult>) {
            resultsBox.removeAllViews()
            if (results.isEmpty()) {
                scroll.visibility = View.GONE
                status.text = getString(R.string.city_search_no_results, query)
                edit.nextFocusDownId = clearBtn.id
                searchBtn.nextFocusDownId = clearBtn.id
                clearBtn.nextFocusUpId = edit.id
                closeBtn.nextFocusUpId = edit.id
                return
            }
            status.text = getString(R.string.city_search_results, results.size)
            val rowIds = ArrayList<Int>()
            val rows = ArrayList<View>()
            val perRow = dp(56)
            for (c in results) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.VERTICAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.id = View.generateViewId()
                row.setBackgroundResource(R.drawable.bg_setting_row)
                row.isFocusable = true
                row.isClickable = true
                row.setPadding(dp(14), dp(6), dp(14), dp(6))
                row.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    perRow
                )

                val nameView = TextView(this)
                nameView.text = c.name
                nameView.setTextColor(ContextCompat.getColorStateList(this, R.color.setting_title))
                nameView.textSize = 15f
                nameView.includeFontPadding = false
                nameView.maxLines = 1
                nameView.ellipsize = TextUtils.TruncateAt.END
                row.addView(nameView)

                val subView = TextView(this)
                subView.text = c.subtitle
                subView.setTextColor(ContextCompat.getColorStateList(this, R.color.setting_sub))
                subView.textSize = 11f
                subView.includeFontPadding = false
                subView.maxLines = 1
                subView.ellipsize = TextUtils.TruncateAt.END
                val slp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                slp.topMargin = dp(2)
                row.addView(subView, slp)

                row.setOnFocusChangeListener { v, hasFocus -> v.isSelected = hasFocus }
                row.setOnClickListener {
                    if (isFirst) selectFirstCity(c, dialog) else selectSecondCity(c, dialog)
                }
                rowIds.add(row.id)
                rows.add(row)
                resultsBox.addView(row)
            }
            for (i in rows.indices) {
                val r = rows[i]
                r.nextFocusUpId = if (i == 0) edit.id else rowIds[i - 1]
                r.nextFocusDownId = if (i == rows.size - 1) clearBtn.id else rowIds[i + 1]
            }
            edit.nextFocusDownId = rowIds.first()
            searchBtn.nextFocusDownId = rowIds.first()
            clearBtn.nextFocusUpId = rowIds.last()
            closeBtn.nextFocusUpId = rowIds.last()
            scroll.visibility = View.VISIBLE
            val rowsHeight = results.size * perRow + dp(4)
            val lp = scroll.layoutParams as? LinearLayout.LayoutParams
            if (lp != null) {
                lp.height = minOf(dp(252), rowsHeight)
                scroll.layoutParams = lp
            }
            scroll.post {
                if (cityDialog === dialog && dialog.isShowing) {
                    resultsBox.getChildAt(0)?.requestFocus()
                }
            }
        }

        fun doSearch() {
            val query = edit.text.toString().trim()
            if (query.isEmpty()) {
                status.text = getString(R.string.city_search_empty_query)
                edit.requestFocus()
                return
            }
            status.text = getString(R.string.city_search_searching, query)
            scroll.visibility = View.GONE
            resultsBox.removeAllViews()
            try {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(edit.windowToken, 0)
            } catch (t: Throwable) {
                // 키보드를 못 닫아도 검색은 계속한다
            }
            citySearchWorker.execute {
                val results = try {
                    CitySearchRepository.search(query)
                } catch (t: Throwable) {
                    emptyList()
                }
                mainHandler.post {
                    if (cityDialog !== dialog || !dialog.isShowing) return@post
                    bindResults(query, results)
                }
            }
        }

        searchBtn.setOnClickListener { doSearch() }
        edit.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                doSearch()
                true
            } else {
                false
            }
        }
        clearBtn.setOnClickListener {
            if (isFirst) {
                switchFirstCityToAuto(dialog)
            } else {
                store.showGumi = false
                dialog.dismiss()
                applyPillVisibility()
                renderWeather()
                refreshSettingsStates?.invoke()
                toast(getString(R.string.toast_second_city_cleared))
            }
        }
        closeBtn.setOnClickListener { dialog.dismiss() }

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(0x00000000))
        dialog.window?.setDimAmount(0.6f)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.setGravity(Gravity.CENTER)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
        dialog.setOnShowListener {
            val dm = resources.displayMetrics
            val width = minOf(dp(560), dm.widthPixels - dp(64))
            dialog.window?.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
            edit.requestFocus()
        }
        dialog.setOnDismissListener {
            if (cityDialog === dialog) cityDialog = null
            refreshSettingsStates?.invoke()
            if (!isFinishing && !isDestroyed && overlayMode == OverlayMode.NONE && !standbyActive) {
                val visibleReturn = returnFocus?.takeIf { it.isShown }
                val target: View = visibleReturn
                    ?: if (pillGumi.visibility == View.VISIBLE) pillGumi else allAppsPill
                target.post {
                    if (target.isShown) target.requestFocus()
                }
            }
        }
        cityDialog = dialog
        dialog.show()
    }

    /** 검색 결과에서 도시를 골랐을 때: 저장하고 두 번째 날씨 알약을 새 도시로 바로 다시 부른다. */
    private fun selectSecondCity(city: CityResult, dialog: Dialog) {
        store.saveSecondCity(city.name, city.lat, city.lon, city.tz)
        store.showGumi = true
        // 도시가 바뀌었으니 이전 도시의 날씨 캐시는 버리고 새 좌표로 다시 부른다
        store.saveGumiWeather(0, -1, 0L)
        dialog.dismiss()
        applyPillVisibility()
        renderWeather()
        refreshWeather(force = true)
        toast(getString(R.string.toast_second_city_set, city.name))
    }

    /**
     * 검색 결과에서 고른 도시를 첫 번째 도시로 수동 고정한다 (v1.7).
     * 이때부터 IP 가 호치민으로 잡혀도 절대 바뀌지 않고, 1번 날씨와 공기질(AQI) 모두
     * 이 도시의 좌표·타임존으로 조회한다. 이전 도시의 날씨·대기질 캐시는 버린다.
     */
    private fun selectFirstCity(city: CityResult, dialog: Dialog) {
        val label = LocationRepository.manualCityLabel(city.name)
        store.saveFirstCityManual(label, city.lat, city.lon, city.tz)
        store.saveWeather(0, -1, 0L)
        store.saveAir(Float.NaN, Float.NaN, -1, "", 0L)
        // 불러오는 중이던 이전 도시 결과는 버리게 한다
        weatherEpoch++
        dialog.dismiss()
        applyPillVisibility()
        renderWeather()
        refreshWeather(force = true)
        refreshSettingsStates?.invoke()
        toast(getString(R.string.toast_first_city_set, label))
    }

    /**
     * 첫 번째 도시를 IP 자동 감지로 되돌린다 (v1.7).
     * 이미 자동 감지 상태에서 누르면 위치를 한 번 더 확인한다.
     */
    private fun switchFirstCityToAuto(dialog: Dialog?) {
        val wasAuto = store.isFirstCityAuto()
        store.setFirstCityAuto()
        weatherEpoch++
        dialog?.dismiss()
        applyPillVisibility()
        renderWeather()
        refreshWeather(force = true, forceLocation = true)
        refreshSettingsStates?.invoke()
        toast(
            getString(
                if (wasAuto) R.string.toast_first_city_auto_redetect else R.string.toast_first_city_auto
            )
        )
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
        val rowFirstCity = dialog.findViewById<LinearLayout>(R.id.rowFirstCity)
        val firstCitySub = dialog.findViewById<TextView>(R.id.firstCitySub)
        val rowGumi = dialog.findViewById<LinearLayout>(R.id.rowGumi)
        val gumiState = dialog.findViewById<TextView>(R.id.gumiState)
        val rowSecondCity = dialog.findViewById<LinearLayout>(R.id.rowSecondCity)
        val secondCitySub = dialog.findViewById<TextView>(R.id.secondCitySub)
        val rowAir = dialog.findViewById<LinearLayout>(R.id.rowAir)
        val airState = dialog.findViewById<TextView>(R.id.airState)
        val rowAirDetail = dialog.findViewById<LinearLayout>(R.id.rowAirDetail)
        val rowSeoul = dialog.findViewById<LinearLayout>(R.id.rowSeoul)
        val seoulState = dialog.findViewById<TextView>(R.id.seoulState)
        val rowHome = dialog.findViewById<LinearLayout>(R.id.rowHome)
        val rowDefault = dialog.findViewById<LinearLayout>(R.id.rowDefaultLauncher)
        val defaultSub = dialog.findViewById<TextView>(R.id.defaultLauncherSub)
        val rowSystem = dialog.findViewById<LinearLayout>(R.id.rowSystem)
        val rowStandby = dialog.findViewById<LinearLayout>(R.id.rowStandby)
        val rowUpdate = dialog.findViewById<LinearLayout>(R.id.rowUpdate)
        val updateSub = dialog.findViewById<TextView>(R.id.updateSub)
        val rowClean = dialog.findViewById<LinearLayout>(R.id.rowCleanDownloads)
        val closeBtn = dialog.findViewById<TextView>(R.id.settingsClose)

        // 리모컨 ▲▼ 이동 경로를 또렷하게 고정한다.
        dimChips[0].nextFocusDownId = R.id.rowWeather
        dimChips[1].nextFocusDownId = R.id.rowWeather
        dimChips[2].nextFocusDownId = R.id.rowWeather
        rowWeather.nextFocusUpId = R.id.dimChip1
        rowWeather.nextFocusDownId = R.id.rowFirstCity
        rowFirstCity.nextFocusUpId = R.id.rowWeather
        rowFirstCity.nextFocusDownId = R.id.rowAir
        rowAir.nextFocusUpId = R.id.rowFirstCity
        rowAir.nextFocusDownId = R.id.rowAirDetail
        rowAirDetail.nextFocusUpId = R.id.rowAir
        rowAirDetail.nextFocusDownId = R.id.rowGumi
        rowGumi.nextFocusUpId = R.id.rowAirDetail
        rowGumi.nextFocusDownId = R.id.rowSecondCity
        rowSecondCity.nextFocusUpId = R.id.rowGumi
        rowSecondCity.nextFocusDownId = R.id.rowSeoul
        rowSeoul.nextFocusUpId = R.id.rowSecondCity
        rowSeoul.nextFocusDownId = R.id.rowHome
        rowHome.nextFocusUpId = R.id.rowSeoul
        rowHome.nextFocusDownId = R.id.rowDefaultLauncher
        rowDefault.nextFocusUpId = R.id.rowHome
        rowDefault.nextFocusDownId = R.id.rowSystem
        rowSystem.nextFocusUpId = R.id.rowDefaultLauncher
        rowSystem.nextFocusDownId = R.id.rowStandby
        rowStandby.nextFocusUpId = R.id.rowSystem
        rowStandby.nextFocusDownId = R.id.rowUpdate
        rowUpdate.nextFocusUpId = R.id.rowStandby
        rowUpdate.nextFocusDownId = R.id.rowCleanDownloads
        rowClean.nextFocusUpId = R.id.rowUpdate
        rowClean.nextFocusDownId = R.id.settingsClose
        closeBtn.nextFocusUpId = R.id.rowCleanDownloads

        updateSub.text = getString(R.string.settings_update_sub, currentVersionName())

        // 지금 켜진 다른 기본 런처가 있는지 미리 보여 준다.
        val homeLaunchers = findOtherHomeLaunchers()
        defaultSub.text = when {
            homeLaunchers.isEmpty() -> getString(R.string.settings_default_sub_none)
            homeLaunchers.size == 1 -> getString(
                R.string.settings_default_sub_found,
                launcherLabel(homeLaunchers[0])
            )
            else -> getString(
                R.string.settings_default_sub_multi,
                homeLaunchers.size,
                launcherLabel(homeLaunchers[0])
            )
        }

        fun refreshStates() {
            val level = store.dimLevel
            for (i in dimChips.indices) dimChips[i].isSelected = (i == level)
            setToggleState(weatherState, store.showWeather)
            setToggleState(gumiState, store.showGumi)
            setToggleState(airState, store.showAir)
            setToggleState(seoulState, store.showSeoul)
            firstCitySub.text = getString(
                R.string.settings_first_city_sub,
                store.firstCityName(),
                firstCityModeLabel()
            )
            secondCitySub.text = getString(R.string.settings_second_city_sub, store.secondCityName())
        }
        refreshSettingsStates = { refreshStates() }

        for (i in dimChips.indices) {
            dimChips[i].setOnClickListener {
                store.dimLevel = i
                ambient.setDimLevel(i)
                refreshStates()
            }
        }

        // 행이 포커스를 받으면 isSelected 를 전파해 안쪽 제목·설명 색상이 함께 바뀐다.
        for (row in listOf(rowWeather, rowFirstCity, rowAir, rowAirDetail, rowGumi, rowSecondCity, rowSeoul, rowHome, rowDefault, rowSystem, rowStandby, rowUpdate, rowClean)) {
            row.setOnFocusChangeListener { v, hasFocus -> v.isSelected = hasFocus }
        }

        rowWeather.setOnClickListener {
            store.showWeather = !store.showWeather
            refreshStates()
            applyPillVisibility()
            if (store.showWeather) refreshWeather(force = true) else renderWeather()
        }

        // 첫 번째 도시 검색·변경 (v1.7): 검색해서 고르면 고정, 검색 창의 ‘자동 감지로 전환 (IP)’ 로 자동 복귀
        rowFirstCity.setOnClickListener {
            showCitySearchDialog(returnFocus = rowFirstCity, target = CityTarget.FIRST)
        }

        rowGumi.setOnClickListener {
            store.showGumi = !store.showGumi
            refreshStates()
            applyPillVisibility()
            if (store.showGumi) refreshWeather(force = true) else renderWeather()
        }

        rowAir.setOnClickListener {
            store.showAir = !store.showAir
            refreshStates()
            applyPillVisibility()
            if (store.showAir) refreshWeather(force = true) else renderWeather()
        }

        // 대기질 상세 보기 (v1.6: 홈 알약은 보기 전용이라 여기 설정에서만 연다)
        rowAirDetail.setOnClickListener {
            showAirDialog()
        }

        // 두 번째 도시 검색·변경 (v1.6): 설정에서만 진입한다. 고르면 그 도시로 바로 바뀐다
        rowSecondCity.setOnClickListener {
            showCitySearchDialog(returnFocus = rowSecondCity, target = CityTarget.SECOND)
        }

        rowSeoul.setOnClickListener {
            store.showSeoul = !store.showSeoul
            refreshStates()
            applyPillVisibility()
            lastSeoulText = ""
            updateClock()
        }

        rowUpdate.setOnClickListener {
            checkForUpdate(manual = true)
        }

        rowHome.setOnClickListener {
            dialog.dismiss()
            openSystemIntent(Settings.ACTION_HOME_SETTINGS)
        }

        rowDefault.setOnClickListener {
            goToDefaultLauncher()
        }

        rowSystem.setOnClickListener {
            dialog.dismiss()
            openSystemIntent(Settings.ACTION_SETTINGS)
        }

        // 대기 화면 (v1.5): 설정 창을 닫고 바로 검은 화면 대기로 들어간다
        rowStandby.setOnClickListener {
            dialog.dismiss()
            enterStandby()
        }

        rowClean.setOnClickListener {
            openDownloadsCleanup()
        }

        closeBtn.setOnClickListener { dialog.dismiss() }

        refreshStates()

        dialog.setOnShowListener {
            val dm = resources.displayMetrics
            val width = minOf(dp(640), dm.widthPixels - dp(64))
            val height = minOf(dp(600), dm.heightPixels - dp(32))
            dialog.window?.setLayout(width, height)
            dimChips[store.dimLevel.coerceIn(0, 2)].requestFocus()
        }
        dialog.setOnDismissListener {
            if (settingsDialog === dialog) settingsDialog = null
            refreshSettingsStates = null
            settingsPill.post {
                if (!isFinishing && overlayMode == OverlayMode.NONE && !standbyActive) settingsPill.requestFocus()
            }
            mainHandler.post { maybeShowUpdateDialog() }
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

    // ---------- 앱 내 업데이트 (launcher-latest, v1.2) ----------

    @Suppress("DEPRECATION")
    private fun currentVersionCode(): Int = try {
        val info = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
    } catch (t: Throwable) {
        0
    }

    private fun currentVersionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (t: Throwable) {
        ""
    }

    /** GitHub Release(launcher-latest)에서 최신 버전을 확인한다. manual=true 면 Toast 로 결과를 알린다. */
    private fun checkForUpdate(manual: Boolean) {
        if (manual) toast(getString(R.string.update_checking))
        UpdateChecker.check { info, error ->
            if (isFinishing || isDestroyed) return@check
            if (info == null) {
                if (manual) toast(getString(R.string.update_check_failed, error ?: "unknown"))
                return@check
            }
            val curCode = currentVersionCode()
            val curName = currentVersionName()
            if (!UpdateChecker.isNewer(info, curCode, curName)) {
                pendingRelease = null
                if (manual) toast(getString(R.string.update_latest, curName))
                return@check
            }
            pendingRelease = info
            if (manual) {
                // 수동 확인이면 ‘나중에’로 닫아 둔 상태라도 다시 물어본다
                updateDismissedThisSession = false
                settingsDialog?.dismiss()
            }
            maybeShowUpdateDialog()
        }
    }

    /** 새 버전이 있고 이번 세션에서 ‘나중에’를 누르지 않았으면 업데이트 대화상자를 띄운다. */
    private fun maybeShowUpdateDialog() {
        val info = pendingRelease ?: return
        if (updateDismissedThisSession) return
        if (isFinishing || isDestroyed) return
        if (standbyActive) return
        if (overlayMode != OverlayMode.NONE) return
        if (settingsDialog?.isShowing == true || actionDialog?.isShowing == true ||
            fileDialog?.isShowing == true || chooserDialog?.isShowing == true ||
            cityDialog?.isShowing == true
        ) return
        if (updateDialog?.isShowing == true || downloadDialog?.isShowing == true) return
        showUpdateDialog(info)
    }

    private fun showUpdateDialog(info: UpdateChecker.ReleaseInfo) {
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.update_dialog_title, info.versionName))
            .setMessage(buildUpdateMessage(info))
            .setNegativeButton(R.string.update_later) { d, _ ->
                updateDismissedThisSession = true
                d.dismiss()
            }
            .setPositiveButton(R.string.update_now) { d, _ ->
                d.dismiss()
                startUpdate(info)
            }
            .create()
        dialog.setOnShowListener {
            val updateBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            updateBtn?.requestFocus()
            updateBtn?.post {
                if (dialog.isShowing) updateBtn.requestFocus()
            }
        }
        dialog.setOnCancelListener {
            // 뒤로 가기로 닫아도 ‘나중에’와 같게 처리한다
            updateDismissedThisSession = true
        }
        dialog.setOnDismissListener {
            if (updateDialog === dialog) updateDialog = null
        }
        updateDialog = dialog
        dialog.show()
    }

    private fun buildUpdateMessage(info: UpdateChecker.ReleaseInfo): String {
        val sb = StringBuilder()
        sb.append(getString(R.string.update_dialog_versions, currentVersionName(), info.versionName))
        sb.append("\n\n").append(getString(R.string.update_dialog_desc))
        if (info.apkSize > 0) {
            sb.append("\n\n").append(
                getString(R.string.update_dialog_size, String.format(Locale.US, "%.1f", info.apkSize / 1048576.0))
            )
        }
        if (info.notes.isNotBlank()) sb.append("\n\n").append(info.notes)
        return sb.toString()
    }

    /** [업데이트] 클릭: Android 8+ 에서 설치 권한이 없으면 허용 안내 → 설정 화면 → 돌아오면 자동으로 다운로드. */
    private fun startUpdate(info: UpdateChecker.ReleaseInfo) {
        if (info.apkUrl.isBlank()) {
            toast(getString(R.string.update_no_apk))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingInstallRelease = info
            waitingInstallPermission = true
            toast(getString(R.string.update_need_permission_toast))
            val permDialog = AlertDialog.Builder(this)
                .setTitle(R.string.update_permission_title)
                .setMessage(R.string.update_permission_message)
                .setNegativeButton(R.string.cancel) { d, _ ->
                    waitingInstallPermission = false
                    pendingInstallRelease = null
                    d.dismiss()
                }
                .setPositiveButton(R.string.update_open_settings) { d, _ ->
                    d.dismiss()
                    openUnknownSourcesSettings()
                }
                .create()
            permDialog.setOnShowListener {
                permDialog.getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
            }
            permDialog.show()
            return
        }
        beginDownload(info)
    }

    private fun openUnknownSourcesSettings() {
        try {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (t: Throwable) {
            try {
                val fallback = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(fallback)
            } catch (t2: Throwable) {
                waitingInstallPermission = false
                pendingInstallRelease = null
                toast(getString(R.string.update_permission_open_failed))
            }
        }
    }

    /** APK를 cacheDir/update 로 내려받으며 진행률 대화상자를 보여준다 (취소 버튼·뒤로 가기로 취소). */
    private fun beginDownload(info: UpdateChecker.ReleaseInfo) {
        pendingRelease = null
        val dest = File(File(cacheDir, "update"), "korea-tv-launcher.apk")
        val pad = dp(20)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(pad, pad, pad, dp(8))
        val label = TextView(this)
        label.text = getString(R.string.update_download_starting)
        label.textSize = 14f
        label.setTextColor(Color.parseColor("#FFF5F7FA"))
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.isIndeterminate = true
        bar.max = 100
        box.addView(label)
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(12)
        box.addView(bar, lp)

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.update_downloading_title)
            .setView(box)
            .setCancelable(true)
            .setNegativeButton(R.string.cancel) { d, _ ->
                downloadTask?.cancel()
                downloadTask = null
                d.dismiss()
                toast(getString(R.string.update_download_cancelled))
            }
            .create()
        dialog.setOnCancelListener {
            downloadTask?.cancel()
            downloadTask = null
        }
        dialog.setOnDismissListener {
            if (downloadDialog === dialog) downloadDialog = null
            downloadBar = null
            downloadLabel = null
        }
        downloadDialog = dialog
        downloadBar = bar
        downloadLabel = label
        dialog.show()

        downloadTask = ApkDownloader.download(
            url = info.apkUrl,
            destFile = dest,
            onProgress = { p ->
                val b = downloadBar ?: return@download
                val l = downloadLabel ?: return@download
                if (p.total > 0) {
                    b.isIndeterminate = false
                    b.progress = p.percent
                    l.text = getString(
                        R.string.update_download_progress,
                        p.percent,
                        String.format(Locale.US, "%.1f", p.downloaded / 1048576.0),
                        String.format(Locale.US, "%.1f", p.total / 1048576.0)
                    )
                } else {
                    l.text = getString(
                        R.string.update_download_progress_unknown,
                        String.format(Locale.US, "%.1f", p.downloaded / 1048576.0)
                    )
                }
            },
            onSuccess = { file ->
                downloadTask = null
                if (isFinishing || isDestroyed) return@download
                downloadDialog?.dismiss()
                installApk(file)
            },
            onError = { message ->
                downloadTask = null
                val wasShowing = downloadDialog?.isShowing == true
                downloadDialog?.dismiss()
                if (wasShowing && !isFinishing && !isDestroyed) {
                    toast(getString(R.string.update_download_failed, message))
                }
            }
        )
    }

    /** FileProvider Uri로 시스템 패키지 설치 화면을 연다 (같은 고정 키로 서명돼 있어 덮어쓰기 업데이트가 된다). */
    private fun installApk(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (t: Throwable) {
            toast(getString(R.string.update_install_failed, t.message ?: t.javaClass.simpleName))
        }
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
        private val KNOWN_TV_LAUNCHERS = listOf(
            "com.google.android.tvlauncher",
            "com.google.android.apps.tv.launcherx"
        )
        private const val REQ_STORAGE_PERMISSION = 4101
        private const val AUTO_UPDATE_DELAY_MS = 2500L
        private const val WEATHER_INTERVAL_MS = 30 * 60 * 1000L
        private const val WEATHER_TTL_MS = 30 * 60 * 1000L
        // v1.5 대기 화면: 뒤로가기 0.8초 길게 · 진입 직후 0.5초 무시 · 밝기 0.01
        private const val BACK_LONG_PRESS_MS = 800L
        private const val STANDBY_WAKE_DEBOUNCE_MS = 500L
        private const val STANDBY_BRIGHTNESS = 0.01f
        // v1.6: 홈 화면에서 뒤로가기 두 번(0.6초 안) → 대기 화면 · 위치 캐시 6시간
        // v1.7: 첫 번째 도시 기본값(박닌 21.1696/106.0548/Asia/Ho_Chi_Minh)은 LauncherStore 에 있다
        private const val BACK_DOUBLE_TAP_MS = 600L
        private const val LOCATION_TTL_MS = 6 * 60 * 60 * 1000L
    }
}
