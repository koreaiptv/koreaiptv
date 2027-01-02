package com.junghyun.koreatvplayer

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 한국TV 플레이어 메인 화면 (v1.15).
 *
 * v1.15 추가 — 편성표(EPG): 지금/다음 프로그램 + 오늘 전체 편성표
 * - 앱 시작 시 저장소 루트의 epg_kr.json(채널별 오늘·내일 편성, epoch 초)을 [EpgRepository] 가
 *   백그라운드로 읽어 cacheDir/epg_kr.json 에 캐시한다(2시간 지나면 갱신, 실패하면 조용히 캐시 사용).
 * - 채널 목록 각 행: 채널 이름 아래에 "● 지금 방송 중인 프로그램" (포커스된 행은 "다음 HH:mm · 제목").
 * - 채널 변경 OSD: 지금 프로그램 제목 · 시간 범위(HH:mm–HH:mm, 기기 시간대) · 진행 막대 · 다음 프로그램.
 *   5초간 보이고, OSD 가 떠 있는 동안 진행 막대와 다음 프로그램이 주기적으로 갱신된다.
 * - 오늘 전체 편성표 대화상자: 드로어 왼쪽 열 "📅 편성표" 버튼 또는 리모컨 INFO/GUIDE 키로 연다.
 *   오늘 하루 전체를 시간순으로 보여주고 "● 지금" 행을 강조·자동 스크롤한다. ▲▼ 이동, BACK 닫기.
 *   대화상자라 재생은 끊기지 않는다.
 *
 * v1.14 추가 — 재생 실패 시 자동 채널 이동
 * - 채널이 연결에 실패해 자동 재시도(최대 2회)까지 모두 실패하면, 설정 `재생 실패 시 자동 채널 이동`
 *   (기본 켜짐)이 켜져 있을 때 다음 작동하는 채널을 찾아 자동으로 넘어간다.
 * - ⭐ 즐겨찾기에서 시작한 재생이면 즐겨찾기 목록 안에서만, 아니면 같은 group(예: 한국방송) 안에서만
 *   다음 채널을 찾는다(라디오·해외 그룹으로 갑자기 넘어가지 않는다).
 * - 이미 채널을 찾아 이동 중이면 실패한 채널을 다시 재시도하지 않고 곧바로 다음 후보로 넘어간다.
 * - 한 번의 스캔에서 최대 MAX_AUTO_SKIPS(8)번까지 건너뛰고, 이미 실패한 채널은 다시 시도하지 않는다.
 * - 이동 중 OSD "A 연결 실패 → 다음 채널 찾는 중…", 새 채널이 재생되면(STATE_READY)
 *   "A 연결 실패 → B 자동 전환" 안내를 한 번만 보여주고 스캔 상태를 초기화한다.
 * - 사용자가 직접 채널을 바꾸면(▲▼ · 드로어 선택 · 다시 시도) 스캔 상태를 초기화한다.
 * - 주변 채널까지 모두 실패하면 와이파이·인터넷 연결을 확인하라는 오류 화면을 보여준다.
 * - 홈 버튼으로 백그라운드(일시정지)된 동안에는 자동 이동하지 않는다.
 *
 * v1.13 추가 — 방송국 로고(tvg-logo) 표시
 * - 채널 행(왼쪽 번호와 채널 이름 사이, 36×26dp)과 채널 변경 OSD 배너(채널 이름 옆, 56×38dp)에
 *   방송국 로고를 밝은 둥근 상자(#E8EEF7) 안에 표시한다(검은색·투명 로고도 어두운 TV 화면에서 또렷하게).
 * - 로고는 [LogoLoader] 가 메모리(LruCache) + 디스크(cacheDir/logos) 캐시로 불러오고,
 *   큰 이미지는 128px 안팎으로 다운샘플하며, 뷰 재활용·실패 URL 캐시·.svg 건너뛰기를 처리한다.
 * - 로고가 없는 채널(약 1/3)이나 로드를 실패한 채널은 채널 이름 1~2글자 모노그램 배지를 보여준다.
 *
 * v1.12 수정 — ⭐ 즐겨찾기에서 재생한 채널의 ▲/▼ 이동
 * - 전체 화면 ▲/▼ · 채널 업/다운(zap)이 어느 탭에서 골랐든 전체 채널 목록(`channels`)을 돌아서,
 *   ⭐ 즐겨찾기 탭에서 고른 채널을 보고 있어도 다음 채널이 한국방송 목록에서 움직였다.
 * - 재생을 시작한 목록을 `playbackFromFavorites` 로 기억해, ⭐ 즐겨찾기 탭에서 고른 채널이면
 *   ▲/▼ · 채널 업/다운이 즐겨찾기한 채널들 안에서만 순환한다(마지막 ↔ 처음).
 * - 즐겨찾기에서 재생 중 드로어를 열면 ⭐ 즐겨찾기 탭이 현재 채널 강조로 바로 열린다.
 * - 즐겨찾기가 모두 해제돼 비면 일반 전체 목록 순환으로 자연스럽게 돌아간다.
 * - 즐겨찾기 안에서 이동할 때 OSD 번호는 전체 목록 번호 대신 "⭐ 3 / 5" 로 보여준다.
 *
 * v1.11 수정 — 즐겨찾기 토글 뒤 화면 먹통 버그
 * - 채널 행에서 OK 길게 눌러 즐겨찾기를 바꾸면 `notifyDataSetChanged()` 가 포커스된 행 뷰를
 *   RecyclerView 에서 제거해 창 포커스가 사라지고, 그 뒤 모든 방향키·OK·BACK 이 먹통이 됐다.
 * - 목록 갱신은 DiffUtil(submit) + stable ID + 바뀐 행만 notifyItemChanged 로 바꾸고,
 *   갱신 직후 포커스가 목록 밖으로 풀렸으면 그 행으로 되돌린다.
 * - OK 키 추적 상태는 ACTION_UP · 취소된 키(isCanceled) · onWindowFocusChanged(false) · onPause 에서 초기화한다.
 *
 * v1.10 추가 — 즐겨찾기 + 앱 내 업데이트
 * - 왼쪽 열 맨 위의 "⭐ 즐겨찾기 N" 탭: 즐겨찾기한 채널만 모아 본다 (비면 안내 문구).
 * - 채널 행에서 OK 길게 누르기(또는 채널 목록에서 메뉴/★/노란색 버튼): 즐겨찾기 추가/해제 + Toast + 별표 즉시 갱신.
 * - 설정 대화상자: 시청 중 채널 "☆ 즐겨찾기 추가 / ★ 즐겨찾기 해제" 버튼, "앱 업데이트 확인" 버튼.
 * - 앱 시작 시 GitHub Release(tv-latest)를 조용히 확인해 새 버전이 있으면 "업데이트 / 나중에" 대화상자를 띄우고,
 *   [업데이트]를 누르면 APK를 내려받아(진행률 표시) 시스템 설치 화면을 연다 (Android 8+ 알 수 없는 앱 설치 허용 안내 포함).
 *
 * 전체 화면(드로어 닫힘) 리모컨 조작
 * - OK / Enter 짧게: 채널 드로어 열기 (오른쪽 열의 현재 시청 채널에 포커스)
 * - ◀ (D-pad Left): 채널 드로어 열기 (왼쪽 열의 현재 국가 버튼 — 한국방송/한국라디오/베트남방송/미국방송 — 에 포커스)
 * - ▶ (D-pad Right): 채널 드로어 열기 (현재 시청 채널에 포커스) — 설정 대화상자는 열지 않는다
 * - 뒤로 가기: 채널 드로어 열기 ("한 번 더 누르면 종료됩니다") → 드로어에서 한 번 더 누르면 앱 종료
 * - ▲ / ▼ 또는 채널 업·다운: 이전·다음 채널 즉시 변경 + 하단 OSD
 * - 메뉴 버튼 / OK 길게 누르기: 설정 대화상자 열기 (또는 드로어의 설정 버튼)
 *
 * 채널 드로어 (2열 사이드바: 왼쪽 국가 버튼(한국방송 · 한국라디오 · 베트남방송 · 미국방송)+자막·새로고침·설정·종료 | 오른쪽 채널 목록)
 * - 왼쪽 열에는 국가 버튼 4개(한국방송 · 한국라디오 · 베트남방송 · 미국방송)만 크게 표시하고, 그 아래에 자막 토글·새로고침·설정·종료 버튼이 고정된다 (스크롤·잘림 없음)
 * - 자막 버튼(자막: 켬/끔): HLS/CC 내장 자막(CEA-608 · WebVTT)을 켜고 끈다. 기본 켜짐
 * - 채널 행의 작은 회색 글씨로 그룹(한국방송 · 한국라디오 · 베트남방송 · 미국방송)을 유지한다
 * - 채널 목록의 어느 행에서든 ◀: 왼쪽 열의 현재 국가 버튼으로 즉시 이동 (맨 위로 스크롤할 필요 없음)
 * - 국가 버튼/하단 버튼에서 ▶: 오른쪽 채널 목록으로 즉시 이동 (현재 채널 또는 첫 채널)
 * - 국가 버튼에서 OK: 해당 국가 채널만 표시하고 채널 목록 맨 위로 포커스
 * - 왼쪽 열 ▲▼: 한국방송 ↔ 한국라디오 ↔ 베트남방송 ↔ 미국방송 ↔ 자막 ↔ 새로고침 ↔ 설정 ↔ 종료 를 위아래로 한 줄 이동
 * - 채널 목록 맨 첫 행에서 ▲: 현재 국가 버튼으로 이동
 * - 뒤로 가기: 앱 종료 (종료 확인 대화상자)
 *
 * 라디오 오버레이
 * - 한국라디오 채널 중 영상 트랙이 없는 오디오 전용 스트림(AAC/MP3/HLS)을 재생하면
 *   검은 화면 대신 ♪ 배지 + 채널 이름 + "라디오 · 오디오 전용 스트림" 안내를 가운데에 표시한다.
 * - 영상이 있는 라디오(예: KBS 보이는 라디오)는 영상만 정상 재생하고 오버레이는 뜨지 않는다.
 *
 * 설정 대화상자
 * - 처음 포커스는 '닫기' 버튼 — OK 한 번이면 바로 닫힌다
 * - 뒤로 가기 / ESC 키 → OnKeyListener에서 즉시 닫는다 (리모컨 기종과 무관)
 */
@OptIn(UnstableApi::class)
class MainActivity : Activity() {

    private enum class DrawerFocus { CHANNEL, COUNTRY }

    private lateinit var prefs: Prefs

    private lateinit var root: View
    private lateinit var playerView: PlayerView
    private lateinit var bufferingBox: View
    private lateinit var bufferingText: TextView
    private lateinit var errorOverlay: View
    private lateinit var errorTitle: TextView
    private lateinit var errorDetail: TextView
    private lateinit var retryButton: Button
    private lateinit var osdBox: View
    private lateinit var osdLogoBox: View
    private lateinit var osdLogo: ImageView
    private lateinit var osdLogoMono: TextView
    private lateinit var osdNumber: TextView
    private lateinit var osdName: TextView
    private lateinit var osdGroup: TextView
    private lateinit var osdEpgBox: View
    private lateinit var osdEpgNow: TextView
    private lateinit var osdEpgTime: TextView
    private lateinit var osdEpgProgress: ProgressBar
    private lateinit var osdEpgNext: TextView
    private lateinit var drawerPanel: View
    private lateinit var drawerCount: TextView
    private lateinit var refreshButton: Button
    private lateinit var subtitleButton: Button
    private lateinit var epgButton: Button
    private lateinit var settingsButton: Button
    private lateinit var exitButton: Button
    private lateinit var favoriteButton: Button
    private lateinit var channelEmpty: TextView
    private lateinit var countryKoreaButton: Button
    private lateinit var countryRadioButton: Button
    private lateinit var countryVietnamButton: Button
    private lateinit var countryUsaButton: Button
    private lateinit var channelList: RecyclerView
    private lateinit var radioOverlay: View
    private lateinit var radioName: TextView

    /** 왼쪽 열 버튼 10개(즐겨찾기 · 한국방송 · 한국라디오 · 베트남방송 · 미국방송 · 자막 · 편성표 · 새로고침 · 설정 · 종료) — ▲▼ 이동 순서 그대로 */
    private lateinit var leftButtons: List<Button>

    private lateinit var player: ExoPlayer
    private lateinit var channelAdapter: ChannelAdapter

    private val channels = ArrayList<Channel>()
    private var currentCountry: String = COUNTRY_KOREA

    /**
     * 재생을 시작한 목록 기준 (v1.12) — true 면 ⭐ 즐겨찾기 탭에서 고른 채널을 보고 있다는 뜻.
     * 이 값이 true 이면 전체 화면 ▲▼ · 채널 업/다운 이 즐겨찾기한 채널들 안에서만 순환한다.
     * onResume · 재생목록 새로고침으로는 바뀌지 않고, 드로어에서 다른 탭(국가)의 채널을 고를 때만 false 가 된다.
     */
    private var playbackFromFavorites: Boolean
        get() = prefs.playbackFromFavorites
        set(value) {
            prefs.playbackFromFavorites = value
        }

    private var currentIndex = -1
    private var drawerOpen = false
    private var errorVisible = false
    private var okDown = false
    private var okLongPressed = false
    private var autoRetries = 0

    // 자동 채널 이동 (v1.14) — 재생에 실패한 채널(URL)을 모아 두고 다음 작동 채널을 찾아 이동한다
    private val autoSkipVisitedUrls: MutableSet<String> = HashSet()
    private var autoSkipCount = 0
    private var autoSkipFromName: String? = null

    private var wasPlayingBeforePause = false
    private var isActivityPaused = false
    private var settingsDialog: Dialog? = null
    private var exitDialog: AlertDialog? = null
    private var settingsFavButton: Button? = null

    // 편성표(EPG, v1.15)
    private var scheduleDialog: Dialog? = null
    private var osdChannelIndex = -1
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
    private val scheduleDateFormat = SimpleDateFormat("M월 d일 (E)", Locale.KOREAN)
    private val epgListener: () -> Unit = { onEpgUpdated() }

    // 채널 목록에서 OK 길게 누르기(즐겨찾기 토글) 처리용
    private var channelOkDownPos = -1
    private var channelOkLongHandled = false

    // 앱 내 업데이트
    private var pendingRelease: UpdateChecker.ReleaseInfo? = null
    private var updateDismissedThisSession = false
    private var updateDialog: AlertDialog? = null
    private var downloadDialog: AlertDialog? = null
    private var downloadBar: ProgressBar? = null
    private var downloadLabel: TextView? = null
    private var downloadTask: ApkDownloader.Task? = null
    private var waitingInstallPermission = false

    private val handler = Handler(Looper.getMainLooper())

    /** OSD 가 화면에 떠 있는 동안 진행 막대·다음 프로그램을 주기적으로 새로 계산한다. */
    private val osdEpgTickRunnable = object : Runnable {
        override fun run() {
            if (osdBox.visibility != View.VISIBLE) return
            val idx = osdChannelIndex
            if (idx in channels.indices) updateOsdEpg(idx)
            handler.postDelayed(this, OSD_EPG_TICK_MS)
        }
    }

    private val hideOsdRunnable = Runnable {
        osdBox.visibility = View.GONE
        osdChannelIndex = -1
        handler.removeCallbacks(osdEpgTickRunnable)
    }

    private val retryRunnable = Runnable {
        val idx = currentIndex
        if (!isFinishing && !isDestroyed && !isActivityPaused && idx in channels.indices) {
            playChannel(idx, showOsd = false, resetRetries = false)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> showBuffering(true, null)
                Player.STATE_READY -> {
                    showBuffering(false, null)
                    autoRetries = 0
                    refreshRadioOverlay()
                    notifyAutoSkipReady()
                }
                Player.STATE_ENDED -> {
                    // 라이브 스트림이 끝나면 자동으로 다시 연결한다
                    showBuffering(false, null)
                    if (autoSkipCount > 0) onCurrentChannelFailed(null) else scheduleAutoRetry()
                }
                Player.STATE_IDLE -> showBuffering(false, null)
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshRadioOverlay()
        }

        override fun onPlayerError(error: PlaybackException) {
            showBuffering(false, null)
            if (currentIndex !in channels.indices) {
                showStreamError(error)
                return
            }
            if (autoSkipCount > 0) {
                // 자동 채널 이동으로 넘어온 채널이 또 실패하면 재시도 대기 없이 바로 다음 후보로 넘어간다
                handler.removeCallbacks(retryRunnable)
                onCurrentChannelFailed(error)
                return
            }
            if (autoRetries < MAX_AUTO_RETRIES) {
                scheduleAutoRetry()
            } else {
                onCurrentChannelFailed(error)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        prefs = Prefs(this)
        LogoLoader.init(applicationContext)
        // 편성표(EPG): 캐시를 먼저 읽고 2시간 넘었으면 백그라운드로 새로 받는다 (실패해도 재생에 영향 없음)
        EpgRepository.init(applicationContext)
        EpgRepository.addListener(epgListener)
        EpgRepository.refreshIfStale()
        bindViews()
        setupPlayer()
        setupDrawer()

        startup()
        // 앱 시작 시 새 버전을 조용히 확인한다 (짧은 타임아웃, 실패해도 재생에 영향 없음)
        checkForUpdate(manual = false)
    }

    /** 휴대폰·태블릿에서 화면을 탭하면 채널 드로어를 연다 (TV 리모컨은 OK / ◀). */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && !drawerOpen) {
            openDrawer(DrawerFocus.CHANNEL)
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun bindViews() {
        root = findViewById(R.id.root)
        playerView = findViewById(R.id.playerView)
        bufferingBox = findViewById(R.id.bufferingBox)
        bufferingText = findViewById(R.id.bufferingText)
        errorOverlay = findViewById(R.id.errorOverlay)
        errorTitle = findViewById(R.id.errorTitle)
        errorDetail = findViewById(R.id.errorDetail)
        retryButton = findViewById(R.id.retryButton)
        osdBox = findViewById(R.id.osdBox)
        osdLogoBox = findViewById(R.id.osdLogoBox)
        osdLogo = findViewById(R.id.osdLogo)
        osdLogoMono = findViewById(R.id.osdLogoMono)
        osdNumber = findViewById(R.id.osdNumber)
        osdName = findViewById(R.id.osdName)
        osdGroup = findViewById(R.id.osdGroup)
        osdEpgBox = findViewById(R.id.osdEpgBox)
        osdEpgNow = findViewById(R.id.osdEpgNow)
        osdEpgTime = findViewById(R.id.osdEpgTime)
        osdEpgProgress = findViewById(R.id.osdEpgProgress)
        osdEpgNext = findViewById(R.id.osdEpgNext)
        drawerPanel = findViewById(R.id.drawerPanel)
        drawerCount = findViewById(R.id.drawerCount)
        refreshButton = findViewById(R.id.refreshButton)
        subtitleButton = findViewById(R.id.subtitleButton)
        epgButton = findViewById(R.id.epgButton)
        settingsButton = findViewById(R.id.settingsButton)
        exitButton = findViewById(R.id.exitButton)
        favoriteButton = findViewById(R.id.favoriteButton)
        channelEmpty = findViewById(R.id.channelEmpty)
        countryKoreaButton = findViewById(R.id.countryKoreaButton)
        countryRadioButton = findViewById(R.id.countryRadioButton)
        countryVietnamButton = findViewById(R.id.countryVietnamButton)
        countryUsaButton = findViewById(R.id.countryUsaButton)
        channelList = findViewById(R.id.channelList)
        radioOverlay = findViewById(R.id.radioOverlay)
        radioName = findViewById(R.id.radioName)
        leftButtons = listOf(
            favoriteButton,
            countryKoreaButton,
            countryRadioButton,
            countryVietnamButton,
            countryUsaButton,
            subtitleButton,
            epgButton,
            refreshButton,
            settingsButton,
            exitButton
        )
    }

    private fun setupPlayer() {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(playerListener)
        playerView.useController = false
        playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        playerView.setShutterBackgroundColor(Color.BLACK)
        playerView.player = player
        setupSubtitleView()
        applySubtitlePreference()
        updateSubtitleButtonLabel()
    }

    // ------------------------------------------------------------------
    // 내장 자막 (HLS/CC — CEA-608 · WebVTT) 토글
    // ------------------------------------------------------------------

    /** TV 거실 시청에 맞게 자막 스타일을 잡는다: 흰 글씨 + 검은 외곽선 + 반투명 검은 배경, 화면 높이의 5% 크기. */
    private fun setupSubtitleView() {
        val subtitleView = playerView.subtitleView ?: return
        subtitleView.setStyle(
            CaptionStyleCompat(
                Color.WHITE,
                Color.argb(0x99, 0, 0, 0),
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                Color.BLACK,
                null
            )
        )
        subtitleView.setFractionalTextSize(0.05f)
        subtitleView.setApplyEmbeddedFontSizes(false)
    }

    /** 저장된 자막 설정을 플레이어에 반영한다 (텍스트 트랙 비활성화 = 자막 끔). */
    private fun applySubtitlePreference() {
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !prefs.subtitlesEnabled)
            .build()
    }

    private fun updateSubtitleButtonLabel() {
        subtitleButton.text = getString(
            if (prefs.subtitlesEnabled) R.string.subtitle_on else R.string.subtitle_off
        )
    }

    private fun toggleSubtitles() {
        prefs.subtitlesEnabled = !prefs.subtitlesEnabled
        updateSubtitleButtonLabel()
        applySubtitlePreference()
        val message = if (!prefs.subtitlesEnabled) {
            getString(R.string.subtitle_toast_off)
        } else {
            val hasTextTrack = player.currentTracks.groups.any {
                it.type == C.TRACK_TYPE_TEXT && it.isSupported
            }
            getString(if (hasTextTrack) R.string.subtitle_toast_on else R.string.subtitle_toast_no_track)
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun setupDrawer() {
        channelAdapter = ChannelAdapter(
            onSelected = { index -> onChannelSelected(index) },
            isFavorite = { ch -> prefs.isFavorite(ch.favKey) },
            onLongPressed = { index -> toggleFavorite(index) },
            epgLabel = { ch -> epgRowLabel(ch, focused = false) },
            epgFocusLabel = { ch -> epgRowLabel(ch, focused = true) }
        )

        // 오른쪽 열: 채널 목록 (세로)
        channelList.layoutManager = LinearLayoutManager(this)
        channelList.adapter = channelAdapter
        channelList.itemAnimator = null

        // 왼쪽 열: 즐겨찾기 탭 + 국가 버튼 4개 (한국방송 · 한국라디오 · 베트남방송 · 미국방송) + 자막 · 새로고침 · 설정 · 종료
        favoriteButton.setOnClickListener { onCountrySelected(CATEGORY_FAVORITES) }
        countryKoreaButton.setOnClickListener { onCountrySelected(COUNTRY_KOREA) }
        countryRadioButton.setOnClickListener { onCountrySelected(COUNTRY_RADIO) }
        countryVietnamButton.setOnClickListener { onCountrySelected(COUNTRY_VIETNAM) }
        countryUsaButton.setOnClickListener { onCountrySelected(COUNTRY_USA) }

        subtitleButton.setOnClickListener { toggleSubtitles() }
        epgButton.setOnClickListener { openScheduleDialog(scheduleTargetIndex()) }
        refreshButton.setOnClickListener {
            closeDrawer()
            manualRefresh()
        }
        settingsButton.setOnClickListener { showSettings() }
        exitButton.setOnClickListener { showExitConfirmDialog() }
        retryButton.setOnClickListener { onRetryClicked() }
    }

    // ------------------------------------------------------------------
    // 재생목록 로딩
    // ------------------------------------------------------------------

    private fun startup() {
        val cached = PlaylistStore.readCache(this)
        if (cached.isNotEmpty()) {
            // 캐시로 즉시 시작하고, 네트워크 갱신은 백그라운드에서 조용히 진행
            applyChannelList(cached)
            val start = pickStartIndex()
            if (start >= 0) playChannel(start, showOsd = true)
            refreshInBackground()
        } else {
            loadFromNetworkFirst()
        }
    }

    private fun loadFromNetworkFirst() {
        showBuffering(true, getString(R.string.loading_playlist))
        PlaylistStore.load(this, prefs.playlistUrl) { result ->
            if (isFinishing || isDestroyed) return@load
            if (result.channels.isEmpty()) {
                showPlaylistError(result.error)
            } else {
                applyChannelList(result.channels)
                val start = pickStartIndex()
                if (start >= 0) playChannel(start, showOsd = true)
            }
        }
    }

    private fun applyChannelList(list: List<Channel>) {
        resetAutoSkipState()
        channels.clear()
        channels.addAll(list)
        refreshDrawerCount()
        // 재생목록이 바뀌어 즐겨찾기가 하나도 남지 않았으면 즐겨찾기 순환 모드를 해제한다
        if (playbackFromFavorites && favoriteCountInPlaylist() == 0) playbackFromFavorites = false
    }

    /**
     * 채널의 group-title을 보고 한국방송 / 한국라디오 / 베트남방송 / 미국방송 중 어디에 속하는지 정한다.
     * - "한국라디오" 는 오직 한국라디오로만 (한국방송으로 새지 않는다)
     * - "한국방송" 은 오직 한국방송으로
     * - 새 그룹명("베트남방송" · "미국방송")과 옛 접두사("VN ·" · "US · ") 모두 인식
     */
    private fun countryOf(channel: Channel): String = when {
        channel.group == COUNTRY_RADIO || channel.group.startsWith(RADIO_GROUP_PREFIX) -> COUNTRY_RADIO
        channel.group.startsWith(US_GROUP_PREFIX) || channel.group == COUNTRY_USA -> COUNTRY_USA
        channel.group.startsWith(VN_GROUP_PREFIX) || channel.group == COUNTRY_VIETNAM -> COUNTRY_VIETNAM
        else -> COUNTRY_KOREA
    }

    private fun updateCountrySelection() {
        favoriteButton.isSelected = currentCountry == CATEGORY_FAVORITES
        countryKoreaButton.isSelected = currentCountry == COUNTRY_KOREA
        countryRadioButton.isSelected = currentCountry == COUNTRY_RADIO
        countryVietnamButton.isSelected = currentCountry == COUNTRY_VIETNAM
        countryUsaButton.isSelected = currentCountry == COUNTRY_USA
    }

    private fun refreshDrawerCount() {
        drawerCount.text = getString(R.string.drawer_count, channels.size)
        refreshFavoriteTabLabel()
    }

    /** 현재 재생목록에 있는 채널 중 즐겨찾기한 채널 수 */
    private fun favoriteCountInPlaylist(): Int = channels.count { prefs.isFavorite(it.favKey) }

    /** 지금 재생목록에서 즐겨찾기한 채널들의 전체 목록 인덱스 — 목록 순서 그대로 */
    private fun favoriteIndices(): List<Int> {
        val list = ArrayList<Int>()
        for (i in channels.indices) {
            if (prefs.isFavorite(channels[i].favKey)) list.add(i)
        }
        return list
    }

    /** 왼쪽 열 맨 위 즐겨찾기 탭의 개수 표시(⭐ 즐겨찾기 N)를 갱신한다. */
    private fun refreshFavoriteTabLabel() {
        if (!::favoriteButton.isInitialized) return
        favoriteButton.text = getString(R.string.fav_tab, favoriteCountInPlaylist())
    }

    /** 즐겨찾기 탭이 비었을 때 오른쪽 패널 가운데에 안내 문구를 보여준다. */
    private fun updateEmptyState() {
        if (!::channelEmpty.isInitialized) return
        if (channelAdapter.itemCount > 0) {
            channelEmpty.visibility = View.GONE
        } else {
            channelEmpty.text = getString(
                if (currentCountry == CATEGORY_FAVORITES) R.string.fav_empty else R.string.channel_empty
            )
            channelEmpty.visibility = View.VISIBLE
        }
    }

    private fun pickStartIndex(): Int {
        if (channels.isEmpty()) return -1
        if (!prefs.autoplayLast) return 0
        val lastUrl = prefs.lastChannelUrl
        if (!lastUrl.isNullOrBlank()) {
            val byUrl = channels.indexOfFirst { it.url == lastUrl }
            if (byUrl >= 0) return byUrl
        }
        val lastName = prefs.lastChannelName
        if (!lastName.isNullOrBlank()) {
            val byName = channels.indexOfFirst { it.name == lastName }
            if (byName >= 0) return byName
        }
        return 0
    }

    /** 앱 시작 시 캐시로 먼저 재생한 뒤, 네트워크 목록으로 조용히 갱신 (시청 방해 없음). */
    private fun refreshInBackground() {
        PlaylistStore.load(this, prefs.playlistUrl) { result ->
            if (isFinishing || isDestroyed) return@load
            if (result.channels.isEmpty() || result.fromCache) return@load

            val prevName = channels.getOrNull(currentIndex)?.name
            val prevUrl = channels.getOrNull(currentIndex)?.url
            applyChannelList(result.channels)

            val idx = when {
                !prevUrl.isNullOrBlank() -> {
                    val byUrl = channels.indexOfFirst { it.url == prevUrl }
                    if (byUrl >= 0) byUrl
                    else if (!prevName.isNullOrBlank()) channels.indexOfFirst { it.name == prevName }
                    else -1
                }
                !prevName.isNullOrBlank() -> channels.indexOfFirst { it.name == prevName }
                else -> -1
            }
            if (idx >= 0) {
                currentIndex = idx
                channelAdapter.activeIndex = idx
            }
            refreshRadioOverlay()
            if (drawerOpen) {
                updateCountrySelection()
                applyFilter()
                val pos = channelAdapter.positionOf(currentIndex).let { if (it >= 0) it else 0 }
                focusChannelItem(pos)
            }
        }
    }

    /** 설정 대화상자의 "지금 새로고침" 또는 URL 변경 저장 시: 네트워크에서 새로 받아 현재 채널을 다시 시작. */
    private fun manualRefresh() {
        showOsdMessage(getString(R.string.osd_refreshing))
        PlaylistStore.load(this, prefs.playlistUrl) { result ->
            if (isFinishing || isDestroyed) return@load

            if (result.channels.isEmpty() || result.fromCache) {
                showOsdMessage(getString(R.string.osd_refresh_failed, result.error ?: "unknown"))
                if (channels.isEmpty()) showPlaylistError(result.error)
                return@load
            }

            val prevName = channels.getOrNull(currentIndex)?.name
            applyChannelList(result.channels)
            val idx = if (!prevName.isNullOrBlank()) channels.indexOfFirst { it.name == prevName } else -1
            val target = if (idx >= 0) idx else pickStartIndex()
            if (target >= 0) playChannel(target, showOsd = true)

            if (drawerOpen) {
                updateCountrySelection()
                applyFilter()
                val pos = channelAdapter.positionOf(currentIndex).let { if (it >= 0) it else 0 }
                focusChannelItem(pos)
            }
            showOsdMessage(getString(R.string.osd_refreshed, channels.size))
        }
    }

    // ------------------------------------------------------------------
    // 재생
    // ------------------------------------------------------------------

    private fun playChannel(index: Int, showOsd: Boolean, resetRetries: Boolean = true) {
        // 백그라운드(일시정지) 중에는 자동 재시도·콜백으로 재생을 시작하지 않는다
        if (isActivityPaused) return
        if (index !in channels.indices) return
        handler.removeCallbacks(retryRunnable)
        if (resetRetries) autoRetries = 0

        val prevIndex = currentIndex
        currentIndex = index
        channelAdapter.activeIndex = index
        val ch = channels[index]
        prefs.lastChannelName = ch.name
        prefs.lastChannelUrl = ch.url

        hideError()
        showBuffering(true, getString(R.string.connecting, ch.name))

        // 채널별 User-Agent / Referer 헤더를 적용한 HTTP 데이터 소스
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(ch.userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_PLAYER_USER_AGENT)
            .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(READ_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)

        val headers = HashMap<String, String>()
        val referer = ch.referer
        if (!referer.isNullOrBlank()) {
            headers["Referer"] = referer
            val uri = Uri.parse(referer)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                headers["Origin"] = "${uri.scheme}://${uri.host}"
            }
        }
        if (headers.isNotEmpty()) httpFactory.setDefaultRequestProperties(headers)

        val mediaItem = MediaItem.Builder()
            .setUri(ch.url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(ch.name).build())
            .build()

        val source: MediaSource = if (isHlsUrl(ch.url)) {
            HlsMediaSource.Factory(httpFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
        }

        player.setMediaSource(source)
        player.prepare()
        player.playWhenReady = true

        if (drawerOpen) refreshActiveChannelRows(prevIndex)
        if (showOsd) showOsd(index)
    }

    private fun isHlsUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return path.contains(".m3u8") || path.endsWith(".m3u")
    }

    private fun scheduleAutoRetry() {
        if (isActivityPaused) return
        if (currentIndex !in channels.indices) return
        autoRetries++
        if (autoRetries > MAX_AUTO_RETRIES) {
            onCurrentChannelFailed(null)
            return
        }
        handler.removeCallbacks(retryRunnable)
        handler.postDelayed(retryRunnable, 1200L * autoRetries)
    }

    private fun retryCurrentChannel() {
        handler.removeCallbacks(retryRunnable)
        autoRetries = 0
        resetAutoSkipState()
        if (currentIndex in channels.indices && channels.isNotEmpty()) {
            playChannel(currentIndex, showOsd = false)
        } else {
            hideError()
            loadFromNetworkFirst()
        }
    }

    // ------------------------------------------------------------------
    // 재생 실패 시 자동 채널 이동 (v1.14)
    // ------------------------------------------------------------------

    /** 자동 채널 이동 스캔 상태를 비운다 — 사용자가 직접 채널을 바꿨거나 새 채널이 재생됐을 때. */
    private fun resetAutoSkipState() {
        autoSkipVisitedUrls.clear()
        autoSkipCount = 0
        autoSkipFromName = null
    }

    /**
     * 현재 채널이 실패했을 때 호출한다.
     * 자동 채널 이동이 켜져 있고 같은 범위(⭐ 즐겨찾기 또는 같은 group)에 아직 시도하지 않은 채널이 있으면
     * 그 채널로 넘어가고 true 를 돌려준다. 이동할 곳이 없거나 MAX_AUTO_SKIPS 번을 넘기면 false.
     */
    private fun tryAutoSkip(): Boolean {
        if (isActivityPaused) return false
        if (!prefs.autoSkipOnError) return false
        val cur = channels.getOrNull(currentIndex) ?: return false
        autoSkipVisitedUrls.add(cur.url)
        if (autoSkipFromName == null) autoSkipFromName = cur.name
        if (autoSkipCount >= MAX_AUTO_SKIPS) return false
        val next = findNextAutoSkipCandidate(cur) ?: return false
        autoSkipCount++
        playChannel(next, showOsd = false, resetRetries = false)
        showOsdMessage(getString(R.string.osd_auto_skip_searching, cur.name))
        return true
    }

    /**
     * 다음 자동 이동 후보를 고른다.
     * - ⭐ 즐겨찾기에서 시작한 재생이고 즐겨찾기가 2개 이상이면 즐겨찾기 목록 안에서만 순환한다.
     * - 아니면 현재 채널과 같은 group(예: 한국방송) 안에서만 다음 채널을 찾는다.
     *   라디오·해외 그룹으로 갑자기 넘어가지 않고, 그룹에 다른 채널이 없으면 null.
     * - 한 번의 스캔에서 이미 실패한 URL(autoSkipVisitedUrls)은 다시 고르지 않는다.
     */
    private fun findNextAutoSkipCandidate(cur: Channel): Int? {
        if (playbackFromFavorites) {
            val fav = favoriteIndices()
            if (fav.size >= 2) {
                val pos = fav.indexOf(currentIndex)
                for (step in 1..fav.size) {
                    val idx = if (pos >= 0) fav[(pos + step) % fav.size] else fav[step - 1]
                    val ch = channels.getOrNull(idx) ?: continue
                    if (ch.url !in autoSkipVisitedUrls) return idx
                }
                return null
            }
        }
        val group = cur.group
        val sameGroup = ArrayList<Int>()
        for (i in channels.indices) {
            if (channels[i].group == group) sameGroup.add(i)
        }
        if (sameGroup.size < 2) return null
        val pos = sameGroup.indexOf(currentIndex)
        for (step in 1..sameGroup.size) {
            val idx = if (pos >= 0) sameGroup[(pos + step) % sameGroup.size] else sameGroup[step - 1]
            val ch = channels[idx]
            if (ch.url !in autoSkipVisitedUrls) return idx
        }
        return null
    }

    /**
     * 현재 채널이 최종 실패했을 때(재시도 소진 · 스캔 중 오류 · 스트림 종료):
     * 자동 채널 이동을 시도하고, 더 갈 곳이 없으면 오류 화면을 보여준다.
     */
    private fun onCurrentChannelFailed(error: PlaybackException?) {
        if (isActivityPaused) return
        if (tryAutoSkip()) return
        val scannedNeighbors = prefs.autoSkipOnError && autoSkipCount > 0
        resetAutoSkipState()
        showStreamError(error, scannedNeighbors)
    }

    /** 자동 이동으로 넘어간 채널이 재생(STATE_READY)되면 스캔 상태를 비우고 전환 안내를 한 번 보여준다. */
    private fun notifyAutoSkipReady() {
        if (autoSkipCount <= 0) return
        val fromName = autoSkipFromName
        val newName = channels.getOrNull(currentIndex)?.name
        resetAutoSkipState()
        if (!fromName.isNullOrBlank() && !newName.isNullOrBlank()) {
            showOsdMessage(getString(R.string.osd_auto_skipped, fromName, newName))
        }
    }

    private fun onRetryClicked() {
        retryCurrentChannel()
    }

    private fun togglePlayPause() {
        if (channels.isEmpty() || currentIndex !in channels.indices) return
        if (player.isPlaying) {
            player.playWhenReady = false
            showOsdMessage(getString(R.string.osd_paused))
        } else if (player.playbackState == Player.STATE_IDLE) {
            playChannel(currentIndex, showOsd = false)
        } else {
            player.playWhenReady = true
            showOsdMessage(getString(R.string.osd_playing))
        }
    }

    /**
     * 전체 화면 ▲/▼ · 채널 업/다운.
     * v1.12 — ⭐ 즐겨찾기 탭에서 시작한 재생이면 즐겨찾기 목록 안에서만 순환한다
     * (마지막 → 처음, 처음 → 마지막). 즐겨찾기가 모두 해제돼 비면 일반 전체 목록 순환으로 돌아간다.
     */
    private fun zap(delta: Int) {
        if (channels.isEmpty()) return
        // 사용자가 직접 채널을 바꾸면 진행 중이던 자동 채널 이동 스캔은 끝난다
        resetAutoSkipState()
        if (playbackFromFavorites) {
            val fav = favoriteIndices()
            if (fav.isEmpty()) {
                playbackFromFavorites = false
            } else {
                val cur = currentIndex
                val pos = fav.indexOf(cur)
                val next = if (pos >= 0) {
                    fav[(pos + delta + fav.size) % fav.size]
                } else if (delta >= 0) {
                    // 재생 중인 채널이 즐겨찾기에서 빠졌으면 전체 목록 위치 기준 다음 즐겨찾기(없으면 처음)
                    fav.firstOrNull { it > cur } ?: fav.first()
                } else {
                    fav.lastOrNull { it < cur } ?: fav.last()
                }
                if (next == cur) {
                    // 즐겨찾기가 하나뿐이면 같은 채널을 다시 연결하지 않고 OSD만 보여준다
                    showOsd(next)
                } else {
                    playChannel(next, showOsd = true)
                }
                return
            }
        }
        val size = channels.size
        val base = if (currentIndex in channels.indices) currentIndex else 0
        val next = (base + delta + size) % size
        playChannel(next, showOsd = true)
    }

    // ------------------------------------------------------------------
    // 버퍼링 / 오류 / OSD
    // ------------------------------------------------------------------

    private fun showBuffering(show: Boolean, label: String?) {
        bufferingBox.visibility = if (show) View.VISIBLE else View.GONE
        if (show && label != null) bufferingText.text = label
        refreshRadioOverlay()
    }

    private fun showStreamError(error: PlaybackException?, scannedNeighbors: Boolean = false) {
        showBuffering(false, null)
        errorVisible = true
        errorTitle.text = getString(R.string.error_title)
        val chName = channels.getOrNull(currentIndex)?.name ?: getString(R.string.app_name)
        val cause = error?.cause
        val code = when {
            cause is HttpDataSource.InvalidResponseCodeException -> "HTTP ${cause.responseCode}"
            error != null -> error.errorCodeName
            else -> "stream ended"
        }
        errorDetail.text = if (scannedNeighbors) {
            getString(R.string.error_detail_auto_skip, chName, code)
        } else {
            getString(R.string.error_detail, chName, code)
        }
        errorOverlay.visibility = View.VISIBLE
        refreshRadioOverlay()
        if (!drawerOpen) retryButton.requestFocus()
    }

    private fun showPlaylistError(error: String?) {
        showBuffering(false, null)
        errorVisible = true
        errorTitle.text = getString(R.string.error_playlist_title)
        errorDetail.text = getString(R.string.error_playlist_detail, error ?: "unknown")
        errorOverlay.visibility = View.VISIBLE
        refreshRadioOverlay()
        if (!drawerOpen) retryButton.requestFocus()
    }

    private fun hideError() {
        if (!errorVisible) return
        errorVisible = false
        errorOverlay.visibility = View.GONE
        if (!drawerOpen) root.requestFocus()
        refreshRadioOverlay()
    }

    // ------------------------------------------------------------------
    // 라디오 오버레이 (오디오 전용 한국라디오 채널)
    // ------------------------------------------------------------------

    /** 현재 재생 중인 스트림에 지원되는 영상 트랙이 있는지 (있으면 보이는 라디오 같은 영상 라디오). */
    private fun hasVideoTrack(): Boolean =
        player.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }

    /**
     * 한국라디오 채널을 "영상 없이" (오디오 전용 AAC/MP3/HLS 스트림) 재생 중일 때만
     * 가운데 ♪ 배지 + 채널 이름 오버레이를 보여준다.
     * - 한국라디오가 아니거나, 영상이 있는 채널이거나, 버퍼링·오류·드로어가 화면을 차지하면 숨긴다.
     * - 상태를 항상 현재 값에서 다시 계산하므로 어느 경로로 끝나도 화면이 깨지지 않는다.
     */
    private fun refreshRadioOverlay() {
        if (!::radioOverlay.isInitialized || !::player.isInitialized) return
        val ch = channels.getOrNull(currentIndex)
        if (ch == null || countryOf(ch) != COUNTRY_RADIO) {
            radioOverlay.visibility = View.GONE
            return
        }
        radioName.text = ch.name
        val show = !drawerOpen &&
            !errorVisible &&
            bufferingBox.visibility != View.VISIBLE &&
            player.playbackState == Player.STATE_READY &&
            !hasVideoTrack()
        radioOverlay.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showOsd(index: Int) {
        val ch = channels.getOrNull(index) ?: return
        var number = String.format(Locale.US, "%02d", index + 1)
        var group = ch.group
        if (playbackFromFavorites) {
            val fav = favoriteIndices()
            val pos = fav.indexOf(index)
            if (pos >= 0) {
                // 즐겨찾기 안에서 이동 중이면 전체 목록 번호 대신 "⭐ 3 / 5" 로 보여준다
                number = getString(R.string.osd_fav_position, pos + 1, fav.size)
                group = getString(R.string.fav_group_label)
            }
        }
        osdNumber.visibility = View.VISIBLE
        osdGroup.visibility = View.VISIBLE
        osdNumber.text = number
        osdName.text = ch.name
        osdGroup.text = group
        // 채널 변경 배너의 방송국 로고 (없거나 실패하면 모노그램)
        osdLogoBox.visibility = View.VISIBLE
        LogoLoader.bind(osdLogo, osdLogoMono, ch.logo, ch.name)
        osdBox.visibility = View.VISIBLE
        osdChannelIndex = index
        val epgShown = updateOsdEpg(index)
        handler.removeCallbacks(hideOsdRunnable)
        handler.removeCallbacks(osdEpgTickRunnable)
        handler.postDelayed(hideOsdRunnable, if (epgShown) OSD_DURATION_MS_EPG else OSD_DURATION_MS)
        if (epgShown) handler.postDelayed(osdEpgTickRunnable, OSD_EPG_TICK_MS)
    }

    private fun showOsdMessage(message: String) {
        osdNumber.visibility = View.GONE
        osdGroup.visibility = View.GONE
        osdLogoBox.visibility = View.GONE
        osdEpgBox.visibility = View.GONE
        osdChannelIndex = -1
        handler.removeCallbacks(osdEpgTickRunnable)
        osdName.text = message
        osdBox.visibility = View.VISIBLE
        handler.removeCallbacks(hideOsdRunnable)
        handler.postDelayed(hideOsdRunnable, OSD_DURATION_MS + 500L)
    }

    // ------------------------------------------------------------------
    // 편성표(EPG): 지금/다음 프로그램 · 오늘 전체 편성표 대화상자 (v1.15)
    // ------------------------------------------------------------------

    /** 편성 데이터가 새로 들어왔을 때 화면을 맞춘다 (드로어 행 문구, 떠 있는 OSD). */
    private fun onEpgUpdated() {
        if (isFinishing || isDestroyed) return
        if (drawerOpen) channelAdapter.refreshEpg()
        if (osdBox.visibility == View.VISIBLE && osdChannelIndex in channels.indices) {
            updateOsdEpg(osdChannelIndex)
        }
    }

    private fun formatTime(epochSec: Long): String = timeFormat.format(Date(epochSec * 1000L))

    private fun timeRange(p: EpgRepository.Program): String =
        formatTime(p.startSec) + "–" + formatTime(p.endSec)

    private fun stripBadgeName(name: String): String =
        name.replace(Regex("\\s*\\[[^\\]]*\\]\\s*$"), "").trim().ifEmpty { name.trim() }

    /**
     * 채널 행의 편성 문구.
     * - 일반 행: "● 지금 프로그램"
     * - 포커스된 행: "다음 HH:mm · 다음 프로그램" (없으면 지금 프로그램)
     * 편성 정보가 없으면 빈 문자열 → 행은 기존과 같다.
     */
    private fun epgRowLabel(ch: Channel, focused: Boolean): String {
        val nowSec = System.currentTimeMillis() / 1000L
        val cur = EpgRepository.current(ch, nowSec)
        val next = EpgRepository.next(ch, nowSec)
        if (focused && next != null) {
            return getString(R.string.epg_next_row, formatTime(next.startSec), next.title)
        }
        if (cur != null) return getString(R.string.epg_now_row, cur.title)
        if (next != null) return getString(R.string.epg_next_row, formatTime(next.startSec), next.title)
        return ""
    }

    /**
     * OSD 배너의 편성 정보(지금 프로그램 · 시간 범위 · 진행 막대 · 다음 프로그램)를 채운다.
     * 지금 방송 중인 프로그램이 없으면 숨기고 false 를 돌려준다.
     */
    private fun updateOsdEpg(index: Int): Boolean {
        val ch = channels.getOrNull(index)
        val nowSec = System.currentTimeMillis() / 1000L
        val cur = ch?.let { EpgRepository.current(it, nowSec) }
        if (ch == null || cur == null) {
            osdEpgBox.visibility = View.GONE
            return false
        }
        osdEpgBox.visibility = View.VISIBLE
        osdEpgNow.text = cur.title
        osdEpgTime.text = timeRange(cur)
        val span = (cur.endSec - cur.startSec).coerceAtLeast(1L)
        osdEpgProgress.progress = (((nowSec - cur.startSec) * 1000L) / span).coerceIn(0L, 1000L).toInt()
        val next = EpgRepository.next(ch, nowSec)
        if (next != null) {
            osdEpgNext.visibility = View.VISIBLE
            osdEpgNext.text = getString(R.string.epg_osd_next, formatTime(next.startSec), next.title)
        } else {
            osdEpgNext.visibility = View.GONE
        }
        return true
    }

    /** 편성표를 열 대상 채널: 드로어에서 채널 행에 포커스가 있으면 그 행, 아니면 지금 보는 채널. */
    private fun scheduleTargetIndex(): Int {
        if (drawerOpen) {
            val f = currentFocus
            if (f != null && isInside(f, channelList)) {
                val pos = itemAdapterPosition(channelList, f)
                val item = channelAdapter.items.getOrNull(pos)
                if (item != null) return item.index
            }
        }
        return currentIndex
    }

    /** 오늘 전체 편성표 대화상자 열기. 재생은 그대로 계속된다. */
    private fun openScheduleDialog(index: Int) {
        if (scheduleDialog?.isShowing == true) return
        val ch = channels.getOrNull(index)
        if (ch == null) {
            Toast.makeText(this, R.string.schedule_no_channel, Toast.LENGTH_SHORT).show()
            return
        }
        if (!EpgRepository.hasData()) {
            Toast.makeText(this, R.string.schedule_epg_loading, Toast.LENGTH_SHORT).show()
            return
        }
        showScheduleDialog(ch, EpgRepository.today(ch, System.currentTimeMillis()))
    }

    private fun showScheduleDialog(ch: Channel, programs: List<EpgRepository.Program>) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_schedule)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        val titleView = dialog.findViewById<TextView>(R.id.scheduleTitle)
        val dateView = dialog.findViewById<TextView>(R.id.scheduleDate)
        val nowView = dialog.findViewById<TextView>(R.id.scheduleNow)
        val listView = dialog.findViewById<RecyclerView>(R.id.scheduleList)
        val emptyView = dialog.findViewById<TextView>(R.id.scheduleEmpty)

        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000L
        titleView.text = getString(R.string.schedule_title, stripBadgeName(ch.name))
        dateView.text = scheduleDateFormat.format(Date(nowMs))
        val cur = EpgRepository.current(ch, nowSec)
        nowView.text = if (cur != null) {
            getString(R.string.schedule_now, cur.title, timeRange(cur))
        } else {
            getString(R.string.schedule_now_none)
        }

        val rows = ArrayList<ScheduleAdapter.Row>(programs.size)
        var livePos = -1
        var nextPos = -1
        for (i in programs.indices) {
            val p = programs[i]
            val live = p.startSec <= nowSec && nowSec < p.endSec
            val past = p.endSec <= nowSec
            if (live) livePos = i
            if (nextPos < 0 && p.startSec > nowSec) nextPos = i
            rows.add(ScheduleAdapter.Row(p, live, past))
        }
        val adapter = ScheduleAdapter()
        adapter.submit(rows)
        listView.layoutManager = LinearLayoutManager(this)
        listView.adapter = adapter
        listView.itemAnimator = null

        if (rows.isEmpty()) {
            emptyView.visibility = View.VISIBLE
            listView.visibility = View.GONE
        } else {
            emptyView.visibility = View.GONE
            listView.visibility = View.VISIBLE
        }

        // 리모컨 뒤로 가기·ESC → 대화상자만 닫는다 (재생 유지)
        dialog.setOnKeyListener { d, keyCode, event ->
            if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) &&
                event.action == KeyEvent.ACTION_UP
            ) {
                d.dismiss()
                true
            } else {
                false
            }
        }

        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val width = minOf((resources.displayMetrics.widthPixels * 0.72f).toInt(), dp(820))
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.CENTER)
        }
        val target = when {
            livePos >= 0 -> livePos
            nextPos >= 0 -> nextPos
            else -> 0
        }
        dialog.setOnShowListener {
            if (rows.isEmpty()) return@setOnShowListener
            val lm = listView.layoutManager as? LinearLayoutManager
            lm?.scrollToPositionWithOffset(target, 0)
            focusScheduleRow(listView, target, 0)
        }
        dialog.setOnDismissListener {
            if (scheduleDialog === dialog) scheduleDialog = null
            if (drawerOpen && settingsDialog?.isShowing != true) {
                if (::epgButton.isInitialized) epgButton.requestFocus()
            } else if (!drawerOpen && !errorVisible) {
                root.requestFocus()
            }
            maybeShowUpdateDialog()
        }
        scheduleDialog = dialog
        dialog.show()
    }

    private fun focusScheduleRow(listView: RecyclerView, position: Int, attempt: Int) {
        listView.postDelayed({
            if (scheduleDialog?.isShowing != true) return@postDelayed
            val vh = listView.findViewHolderForAdapterPosition(position)
            if (vh != null) {
                vh.itemView.requestFocus()
            } else if (attempt < 12) {
                focusScheduleRow(listView, position, attempt + 1)
            }
        }, if (attempt == 0) 0L else 40L)
    }

    // ------------------------------------------------------------------
    // 채널 드로어 (2열: 왼쪽 국가 버튼 + 하단 버튼 | 오른쪽 채널 목록)
    // ------------------------------------------------------------------

    private fun openDrawer(focus: DrawerFocus = DrawerFocus.CHANNEL) {
        if (drawerOpen) return
        drawerOpen = true
        drawerPanel.visibility = View.VISIBLE
        refreshDrawerCount()
        refreshRadioOverlay()

        // 재생 중인 채널의 목록 기준을 드로어에 맞춘다:
        // ⭐ 즐겨찾기에서 시작한 재생이면 즐겨찾기 탭을 현재 채널 그대로 열고,
        // 즐겨찾기가 비었거나 일반 목록이면 현재 채널의 국가(한국방송/한국라디오/베트남방송/미국방송)를 연다.
        val cur = channels.getOrNull(currentIndex)
        if (playbackFromFavorites) {
            if (favoriteCountInPlaylist() > 0) {
                currentCountry = CATEGORY_FAVORITES
            } else {
                playbackFromFavorites = false
                if (cur != null) currentCountry = countryOf(cur)
            }
        } else {
            cur?.let { currentCountry = countryOf(it) }
        }
        updateCountrySelection()
        applyFilter()

        when (focus) {
            DrawerFocus.CHANNEL -> {
                val pos = channelAdapter.positionOf(currentIndex).let { if (it >= 0) it else 0 }
                focusChannelItem(pos)
            }
            DrawerFocus.COUNTRY -> focusActiveCountry()
        }
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        drawerPanel.visibility = View.GONE
        root.requestFocus()
        refreshRadioOverlay()
        maybeShowUpdateDialog()
    }

    private fun applyFilter() {
        val filtered = ArrayList<ChannelAdapter.Item>()
        if (currentCountry == CATEGORY_FAVORITES) {
            for (i in channels.indices) {
                val ch = channels[i]
                if (prefs.isFavorite(ch.favKey)) filtered.add(ChannelAdapter.Item(ch, i))
            }
        } else {
            for (i in channels.indices) {
                val ch = channels[i]
                if (countryOf(ch) == currentCountry) filtered.add(ChannelAdapter.Item(ch, i))
            }
        }
        channelAdapter.activeIndex = currentIndex
        channelAdapter.submit(filtered)
        updateEmptyState()
    }

    private fun onCountrySelected(country: String) {
        if (currentCountry != country) {
            currentCountry = country
            updateCountrySelection()
            applyFilter()
            channelList.scrollToPosition(0)
        }
        // 국가 버튼을 고르면 오른쪽 채널 목록의 맨 위(첫 채널)로 포커스
        focusChannelItem(0)
    }

    private fun onChannelSelected(index: Int) {
        if (index !in channels.indices) return
        // 사용자가 목록에서 직접 고르면 진행 중이던 자동 채널 이동 스캔은 끝난다
        resetAutoSkipState()
        // 어느 탭에서 고른 채널인지 기억한다 — ⭐ 즐겨찾기 탭에서 고르면 ▲▼ 도 즐겨찾기 안에서만 이동
        playbackFromFavorites = currentCountry == CATEGORY_FAVORITES
        closeDrawer()
        if (index == currentIndex && player.playbackState == Player.STATE_READY) {
            showOsd(index)
        } else {
            playChannel(index, showOsd = true)
        }
    }

    /** 왼쪽 열의 현재 국가 버튼(한국방송 · 한국라디오 · 베트남방송 · 미국방송)으로 포커스 이동. */
    private fun focusActiveCountry() {
        if (!drawerOpen) return
        val target = when (currentCountry) {
            CATEGORY_FAVORITES -> favoriteButton
            COUNTRY_USA -> countryUsaButton
            COUNTRY_VIETNAM -> countryVietnamButton
            COUNTRY_RADIO -> countryRadioButton
            else -> countryKoreaButton
        }
        target.requestFocus()
    }

    /** 왼쪽 열(국가 버튼/하단 버튼)에서 ▶: 오른쪽 채널 목록으로 이동 (현재 채널이 보이면 그 행, 아니면 첫 행). */
    private fun focusChannelFromLeftColumn() {
        if (!drawerOpen) return
        var pos = channelAdapter.positionOf(currentIndex)
        if (pos < 0) {
            val lm = channelList.layoutManager as? LinearLayoutManager
            val first = lm?.findFirstVisibleItemPosition() ?: 0
            pos = if (first >= 0 && first < channelAdapter.itemCount) first else 0
        }
        focusChannelItem(pos)
    }

    /** 오른쪽 채널 목록의 한 행으로 포커스 이동. position 0은 맨 위, 나머지는 1/3 지점에 맞춘다. */
    private fun focusChannelItem(position: Int) {
        if (!drawerOpen || position < 0 || position >= channelAdapter.itemCount) return
        channelList.postDelayed({
            if (!drawerOpen || position >= channelAdapter.itemCount) return@postDelayed
            val lm = channelList.layoutManager as? LinearLayoutManager
            if (lm != null && channelList.height > 0 && position > 0) {
                lm.scrollToPositionWithOffset(position, channelList.height / 3)
            } else {
                channelList.scrollToPosition(position)
            }
            requestItemFocus(position, 0)
        }, 20L)
    }

    private fun requestItemFocus(position: Int, attempt: Int) {
        channelList.postDelayed({
            if (!drawerOpen || position >= channelAdapter.itemCount) return@postDelayed
            val holder = channelList.findViewHolderForAdapterPosition(position)
            if (holder != null) {
                holder.itemView.requestFocus()
            } else if (attempt < 12) {
                requestItemFocus(position, attempt + 1)
            }
        }, if (attempt == 0) 0L else 50L)
    }

    // ------------------------------------------------------------------
    // 즐겨찾기 추가 / 해제
    // ------------------------------------------------------------------

    /**
     * 채널의 즐겨찾기 상태를 뒤집는다. Toast + 별표 + 왼쪽 탭 개수를 즉시 갱신하고,
     * 즐겨찾기 탭을 보고 있으면 목록을 다시 그려 뺀 채널을 바로 목록에서 없앤다.
     * [adapterPosition] 은 즐겨찾기 탭에서 뺀 뒤 포커스를 옮길 위치(없으면 현재 목록에서 찾는다).
     */
    private fun toggleFavorite(index: Int, adapterPosition: Int = -1) {
        val ch = channels.getOrNull(index) ?: return
        val added = prefs.toggleFavorite(ch.favKey)
        Toast.makeText(
            this,
            getString(if (added) R.string.fav_added else R.string.fav_removed),
            Toast.LENGTH_SHORT
        ).show()
        refreshFavoriteTabLabel()
        // 즐겨찾기를 모두 해제해 목록이 비면 즐겨찾기 순환 모드도 일반 전체 목록으로 되돌린다
        if (playbackFromFavorites && favoriteCountInPlaylist() == 0) {
            playbackFromFavorites = false
        }
        updateSettingsFavButton()
        if (!drawerOpen) return
        if (currentCountry == CATEGORY_FAVORITES) {
            // 즐겨찾기 탭: 뺀 행이 목록에서 사라지므로 DiffUtil 로 바뀐 행만 갱신하고,
            // 포커스는 같은 자리(끝이었으면 새 마지막 행)로 옮긴다. 비면 즐겨찾기 탭 버튼으로.
            val pos = if (adapterPosition >= 0) adapterPosition else channelAdapter.positionOf(index)
            applyFilter()
            if (channelAdapter.itemCount > 0) {
                focusChannelItem(pos.coerceIn(0, channelAdapter.itemCount - 1))
            } else {
                favoriteButton.requestFocus()
            }
        } else {
            // 다른 카테고리: 별표 한 칸만 바뀌므로 그 행만 다시 그린다.
            // (통째 notifyDataSetChanged 금지 — 포커스된 행이 제거되며 화면이 먹통이 된다)
            val pos = if (adapterPosition >= 0) adapterPosition else channelAdapter.positionOf(index)
            if (pos >= 0) {
                channelAdapter.notifyItemChanged(pos)
                ensureChannelRowFocus(pos)
            }
        }
    }

    /**
     * 드로어가 열린 채 현재 채널(▶ 표시)이 바뀌었을 때, 그 두 행만 다시 그린다.
     * 목록 전체를 다시 그리면 포커스가 풀리므로 쓰지 않는다.
     */
    private fun refreshActiveChannelRows(prevIndex: Int) {
        if (!drawerOpen) return
        val positions = listOf(prevIndex, currentIndex)
            .map { channelAdapter.positionOf(it) }
            .filter { it >= 0 }
            .distinct()
        for (p in positions) channelAdapter.notifyItemChanged(p)
    }

    /**
     * 안전장치 — 목록을 갱신한 뒤 포커스가 채널 목록 밖으로 풀렸으면 [pos] 행으로 되돌린다.
     * (RecyclerView 가 행을 다시 그리며 포커스를 잃는 경우에도 D-pad 가 계속 살아 있게)
     */
    private fun ensureChannelRowFocus(pos: Int) {
        if (!drawerOpen) return
        channelList.postDelayed({
            if (!drawerOpen || pos < 0 || pos >= channelAdapter.itemCount) return@postDelayed
            val focused = currentFocus
            if (focused != null && isInside(focused, channelList)) return@postDelayed
            requestItemFocus(pos, 0)
        }, 32L)
    }

    /** 설정 대화상자의 즐겨찾기 버튼 글씨를 현재 채널 상태에 맞춘다. */
    private fun updateSettingsFavButton() {
        val b = settingsFavButton ?: return
        val ch = channels.getOrNull(currentIndex)
        val fav = ch != null && prefs.isFavorite(ch.favKey)
        b.text = getString(if (fav) R.string.fav_remove else R.string.fav_add)
    }

    /**
     * 채널 목록에서 OK 길게 누르기 → 즐겨찾기 토글, 짧게 누르기 → 채널 선택.
     * (행 뷰의 기본 클릭 처리 대신 여기서 직접 처리해, 길게 누른 뒤 Key Up 이 채널을 선택해 버리지 않게 한다)
     */
    private fun handleChannelOkKey(event: KeyEvent): Boolean {
        if (!isOkKey(event.keyCode)) return false
        if (event.action == KeyEvent.ACTION_UP && event.isCanceled) {
            // 키가 취소돼도 추적 상태를 반드시 비운다 (다음 OK 가 막히지 않게)
            channelOkDownPos = -1
            channelOkLongHandled = false
            return true
        }
        val focused = currentFocus
        if (focused == null || !isInside(focused, channelList)) {
            // 즐겨찾기 탭에서 길게 눌러 목록이 다시 그려진 직후처럼 포커스가 잠시 목록 밖이면,
            // 남아 있던 Key Up 은 채널 선택으로 이어지지 않게 소비만 한다
            if (event.action == KeyEvent.ACTION_UP && (channelOkDownPos >= 0 || channelOkLongHandled)) {
                channelOkDownPos = -1
                channelOkLongHandled = false
                return true
            }
            return false
        }
        val pos = itemAdapterPosition(channelList, focused)
        if (pos < 0 || pos >= channelAdapter.itemCount) {
            if (event.action == KeyEvent.ACTION_UP) {
                channelOkDownPos = -1
                channelOkLongHandled = false
            }
            return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                channelOkDownPos = pos
                channelOkLongHandled = false
            } else if (!channelOkLongHandled) {
                channelOkLongHandled = true
                val item = channelAdapter.items.getOrNull(pos)
                if (item != null) toggleFavorite(item.index, pos)
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_UP) {
            val downPos = channelOkDownPos
            val longHandled = channelOkLongHandled
            channelOkDownPos = -1
            channelOkLongHandled = false
            if (!longHandled && downPos >= 0) {
                val item = channelAdapter.items.getOrNull(downPos)
                if (item != null) onChannelSelected(item.index)
            }
            return true
        }
        return true
    }

    /**
     * ★(BOOKMARK/STAR/PROG_YELLOW) 키: 지금 보고 있는 채널(또는 채널 목록에서 포커스된 행)의 즐겨찾기 토글.
     * 메뉴(MENU) 키: 채널 목록 위에서만 즐겨찾기 토글 — 전체 화면·왼쪽 열에서는 기존처럼 설정을 연다.
     */
    private fun handleFavoriteShortcutKey(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val isStarKey = keyCode == KeyEvent.KEYCODE_BOOKMARK ||
            keyCode == KeyEvent.KEYCODE_STAR ||
            keyCode == KeyEvent.KEYCODE_PROG_YELLOW
        val isMenuKey = keyCode == KeyEvent.KEYCODE_MENU
        if (!isStarKey && !isMenuKey) return false

        val focused = currentFocus
        val inChannelList = focused != null && isInside(focused, channelList)
        if (isMenuKey && !inChannelList) return false

        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                val pos = if (inChannelList && focused != null) itemAdapterPosition(channelList, focused) else -1
                val item = if (pos >= 0) channelAdapter.items.getOrNull(pos) else null
                if (item != null) {
                    toggleFavorite(item.index, pos)
                } else if (currentIndex in channels.indices) {
                    toggleFavorite(currentIndex)
                }
            }
            return true
        }
        return event.action == KeyEvent.ACTION_UP
    }

    /**
     * 드로어가 열려 있을 때 2열(왼쪽 국가 버튼·하단 버튼 ↔ 오른쪽 채널 목록) 사이의 D-pad 이동을
     * 기본 포커스 탐색에 맡기지 않고 명시적으로 처리한다.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (drawerOpen && settingsDialog?.isShowing != true && exitDialog?.isShowing != true) {
            if (handleFavoriteShortcutKey(event)) return true
            // OK 짧게(채널 선택)·길게(즐겨찾기) 모두 여기서 처리한다 — Key Up 이 행 클릭으로 새지 않게 ACTION_UP 도 가로챈다
            if (handleChannelOkKey(event)) return true
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (handleDrawerDpad(event)) return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleDrawerDpad(event: KeyEvent): Boolean {
        val focused = currentFocus ?: return false
        return when {
            isInside(focused, channelList) -> handleChannelListDpad(event, focused)
            leftButtons.any { it === focused } -> handleLeftColumnDpad(event, focused)
            else -> false
        }
    }

    /**
     * 오른쪽 열(채널 목록): ◀ = 현재 국가 버튼, ▶ = 드로어 닫기,
     * 첫 행 ▲ = 맨 마지막 행으로 순환, 마지막 행 ▼ = 맨 첫 행(1번)으로 순환.
     * (항목이 1개뿐이면 첫 행 ▲ 는 기존처럼 현재 국가 버튼으로 이동한다.)
     */
    private fun handleChannelListDpad(event: KeyEvent, focused: View): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (event.repeatCount == 0) focusActiveCountry()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (event.repeatCount == 0) closeDrawer()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                val pos = itemAdapterPosition(channelList, focused)
                if (pos == 0) {
                    if (event.repeatCount == 0) {
                        if (channelAdapter.itemCount > 1) {
                            wrapChannelFocus(channelAdapter.itemCount - 1)
                        } else {
                            focusActiveCountry()
                        }
                    }
                    return true
                }
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                val pos = itemAdapterPosition(channelList, focused)
                if (pos >= 0 && pos >= channelAdapter.itemCount - 1) {
                    if (event.repeatCount == 0 && pos == channelAdapter.itemCount - 1 && channelAdapter.itemCount > 1) {
                        wrapChannelFocus(0)
                    }
                    return true
                }
            }
        }
        return false
    }

    /**
     * 채널 목록 순환 이동: 마지막 행에서 ▼ → 0번(맨 위), 첫 행에서 ▲ → 마지막 행.
     * 지체 없이 바로 scrollToPosition 한 뒤, 레이아웃이 끝나 뷰 홀더가 붙는 대로 포커스를 옮긴다.
     */
    private fun wrapChannelFocus(target: Int) {
        if (!drawerOpen || target < 0 || target >= channelAdapter.itemCount) return
        channelList.scrollToPosition(target)
        requestItemFocus(target, 0)
    }

    /**
     * 왼쪽 열 버튼 8개(한국방송 → 한국라디오 → 베트남방송 → 미국방송 → 자막 → 새로고침 → 설정 → 종료)를
     * 한 줄 목록으로 처리한다. (버튼 종류별로 따로 나누지 않아 어느 버튼에서든 방향키가 막히지 않는다)
     * - ▲: 바로 위 버튼 (맨 위 한국방송에서는 그대로 머문다)
     * - ▼: 바로 아래 버튼 (맨 아래 종료에서는 그대로 머문다)
     * - ▶: 오른쪽 채널 목록으로 이동 (현재 채널이 보이면 그 행, 아니면 첫 행)
     * - ◀: 왼쪽 열 끝 — 막힘
     */
    private fun handleLeftColumnDpad(event: KeyEvent, focused: View): Boolean {
        val index = leftButtons.indexOfFirst { it === focused }
        if (index < 0) return false
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (event.repeatCount == 0) focusChannelFromLeftColumn()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> return true
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (event.repeatCount == 0 && index > 0) {
                    leftButtons[index - 1].requestFocus()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (event.repeatCount == 0 && index < leftButtons.size - 1) {
                    leftButtons[index + 1].requestFocus()
                }
                return true
            }
        }
        return false
    }

    private fun itemAdapterPosition(list: RecyclerView, focused: View): Int {
        var v: View? = focused
        while (v != null && v.parent !== list) {
            v = v.parent as? View
        }
        return if (v != null) list.getChildAdapterPosition(v) else RecyclerView.NO_POSITION
    }

    private fun isInside(view: View, container: View): Boolean {
        var current: View? = view
        while (current != null) {
            if (current === container) return true
            current = current.parent as? View
        }
        return false
    }

    // ------------------------------------------------------------------
    // 설정 대화상자
    // ------------------------------------------------------------------

    private fun showSettings() {
        if (settingsDialog?.isShowing == true) return

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_settings)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        val urlInput = dialog.findViewById<EditText>(R.id.urlInput)
        val autoplayCheck = dialog.findViewById<CheckBox>(R.id.autoplayCheck)
        val autoSkipCheck = dialog.findViewById<CheckBox>(R.id.autoSkipCheck)
        val statusText = dialog.findViewById<TextView>(R.id.settingsStatus)
        val restoreButton = dialog.findViewById<Button>(R.id.restoreDefaultButton)
        val refreshButtonInDialog = dialog.findViewById<Button>(R.id.refreshNowButton)
        val dialogExitButton = dialog.findViewById<Button>(R.id.exitButton)
        val closeButton = dialog.findViewById<Button>(R.id.closeButton)
        val saveButton = dialog.findViewById<Button>(R.id.saveButton)
        val favToggleButton = dialog.findViewById<Button>(R.id.favToggleButton)
        val updateCheckButton = dialog.findViewById<Button>(R.id.updateCheckButton)

        urlInput.setText(prefs.playlistUrl)
        autoplayCheck.isChecked = prefs.autoplayLast
        autoSkipCheck.isChecked = prefs.autoSkipOnError
        statusText.text = getString(R.string.settings_status_current, channels.size)

        // 시청 중 채널 즐겨찾기 추가/해제 (리모컨으로 길게 누르기가 어려운 분들을 위한 버튼)
        settingsFavButton = favToggleButton
        updateSettingsFavButton()
        favToggleButton.setOnClickListener {
            val idx = currentIndex
            if (idx in channels.indices) {
                toggleFavorite(idx)
                updateSettingsFavButton()
            } else {
                Toast.makeText(this, R.string.fav_no_channel, Toast.LENGTH_SHORT).show()
            }
        }
        // 앱 업데이트 수동 확인
        updateCheckButton.setOnClickListener {
            dialog.dismiss()
            checkForUpdate(manual = true)
        }

        // 리모컨 기종과 무관하게 '뒤로 가기'·'ESC' 키로 설정창을 즉시 닫는다 (포커스 위치와 무관).
        dialog.setOnKeyListener { d, keyCode, event ->
            if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) &&
                event.action == KeyEvent.ACTION_UP
            ) {
                d.dismiss()
                true
            } else {
                false
            }
        }

        // TV 리모컨: URL 입력칸에 포커스가 들어가 있어도 ▼를 누르면 즉시 '자동 재생' 체크박스로 빠져나온다.
        urlInput.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                autoplayCheck.requestFocus()
                true
            } else {
                false
            }
        }

        restoreButton.setOnClickListener {
            urlInput.setText(PlaylistStore.DEFAULT_URL)
            urlInput.setSelection(urlInput.text.length)
            statusText.text = getString(R.string.settings_restored)
        }
        closeButton.setOnClickListener { dialog.dismiss() }
        saveButton.setOnClickListener {
            val newUrl = urlInput.text.toString().trim()
            if (newUrl.isEmpty()) {
                statusText.text = getString(R.string.settings_url_required)
                return@setOnClickListener
            }
            val changed = newUrl != prefs.playlistUrl
            prefs.playlistUrl = newUrl
            prefs.autoplayLast = autoplayCheck.isChecked
            prefs.autoSkipOnError = autoSkipCheck.isChecked
            if (!autoSkipCheck.isChecked) resetAutoSkipState()
            dialog.dismiss()
            if (changed) {
                manualRefresh()
            } else {
                showOsdMessage(getString(R.string.settings_saved_same))
            }
        }
        refreshButtonInDialog.setOnClickListener {
            val newUrl = urlInput.text.toString().trim()
            if (newUrl.isEmpty()) {
                statusText.text = getString(R.string.settings_url_required)
                return@setOnClickListener
            }
            prefs.playlistUrl = newUrl
            prefs.autoplayLast = autoplayCheck.isChecked
            prefs.autoSkipOnError = autoSkipCheck.isChecked
            if (!autoSkipCheck.isChecked) resetAutoSkipState()
            dialog.dismiss()
            manualRefresh()
        }
        dialogExitButton.setOnClickListener {
            dialog.dismiss()
            showExitConfirmDialog()
        }

        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val width = minOf((resources.displayMetrics.widthPixels * 0.92f).toInt(), dp(640))
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.CENTER)
            // TV에서 설정창을 열 때 소프트 키보드가 자동으로 올라오지 않게 한다
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
        dialog.setOnShowListener {
            // 첫 포커스를 URL 입력칸(EditText)에 두면 리모컨 방향키가 글자 커서를 움직여서
            // 설정창이 멈춘 것처럼 느껴지므로, '닫기' 버튼에 포커스를 고정한다.
            // (실수로 설정창이 열렸어도 OK 한 번이면 바로 닫힌다.)
            urlInput.clearFocus()
            closeButton.requestFocus()
            // 일부 TV에서 창이 활성화된 직후 첫 포커스를 다시 입력칸으로 가져가는 경우를 한 번 더 막는다
            closeButton.post {
                if (dialog.isShowing && dialog.currentFocus === urlInput) {
                    urlInput.clearFocus()
                    closeButton.requestFocus()
                }
            }
        }
        dialog.setOnDismissListener {
            if (settingsDialog === dialog) {
                settingsDialog = null
                settingsFavButton = null
            }
            if (!drawerOpen && !errorVisible) root.requestFocus()
            maybeShowUpdateDialog()
        }
        settingsDialog = dialog
        dialog.show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // ------------------------------------------------------------------
    // 리모컨 키 처리 (전체 화면)
    // ------------------------------------------------------------------

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A -> {
                if (!drawerOpen) {
                    if (errorVisible) {
                        if (event.repeatCount == 0) retryCurrentChannel()
                        return true
                    }
                    if (event.repeatCount == 0) {
                        okDown = true
                        okLongPressed = false
                        event.startTracking()
                    }
                    return true
                }
            }

            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (!drawerOpen) {
                    openDrawer(DrawerFocus.COUNTRY)
                    return true
                }
            }

            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (!drawerOpen) {
                    openDrawer(DrawerFocus.CHANNEL)
                    return true
                }
            }

            KeyEvent.KEYCODE_DPAD_UP -> {
                if (!drawerOpen) {
                    zap(-1)
                    return true
                }
            }

            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (!drawerOpen) {
                    zap(1)
                    return true
                }
            }

            KeyEvent.KEYCODE_CHANNEL_UP -> {
                if (!drawerOpen) {
                    zap(1)
                    return true
                }
            }

            KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (!drawerOpen) {
                    zap(-1)
                    return true
                }
            }

            KeyEvent.KEYCODE_INFO,
            KeyEvent.KEYCODE_GUIDE -> {
                // 리모컨 INFO(간편정보)·GUIDE 키: 지금 보는(또는 포커스된) 채널의 오늘 전체 편성표
                if (event.repeatCount == 0) openScheduleDialog(scheduleTargetIndex())
                return true
            }

            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_SETTINGS -> {
                showSettings()
                return true
            }

            KeyEvent.KEYCODE_BOOKMARK,
            KeyEvent.KEYCODE_STAR,
            KeyEvent.KEYCODE_PROG_YELLOW -> {
                if (!drawerOpen && event.repeatCount == 0 && currentIndex in channels.indices) {
                    toggleFavorite(currentIndex)
                    return true
                }
            }

            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_SPACE -> {
                togglePlayPause()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        if (isOkKey(keyCode) && !drawerOpen && !errorVisible) {
            okDown = false
            okLongPressed = true
            showSettings()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isOkKey(keyCode) && okDown) {
            okDown = false
            if (!okLongPressed && !drawerOpen && !errorVisible) {
                openDrawer(DrawerFocus.CHANNEL)
            }
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun isOkKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A
    }

    /**
     * 종료 확인 대화상자. '취소'에 먼저 포커스를 두어 실수로 OK를 눌러도 바로 꺼지지 않는다.
     * 드로어의 '종료' 버튼, 설정의 '앱 종료' 버튼, 드로어에서 뒤로 가기 → 모두 이 대화상자를 띄운다.
     */
    private fun showExitConfirmDialog() {
        if (exitDialog?.isShowing == true) return
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.exit_confirm_title)
            .setMessage(R.string.exit_confirm_message)
            .setNegativeButton(R.string.cancel) { d, _ -> d.dismiss() }
            .setPositiveButton(R.string.action_exit) { _, _ -> exitApp() }
            .create()
        dialog.setOnShowListener {
            val cancelButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
            cancelButton?.requestFocus()
            cancelButton?.post {
                if (dialog.isShowing && dialog.currentFocus !== cancelButton) cancelButton.requestFocus()
            }
        }
        dialog.setOnDismissListener {
            if (exitDialog === dialog) exitDialog = null
            if (drawerOpen && settingsDialog?.isShowing != true) exitButton.requestFocus()
            else if (!drawerOpen) root.requestFocus()
        }
        exitDialog = dialog
        dialog.show()
    }

    private fun exitApp() {
        exitDialog?.dismiss()
        exitDialog = null
        settingsDialog?.dismiss()
        settingsDialog = null
        finish()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        when {
            exitDialog?.isShowing == true -> exitDialog?.dismiss()
            settingsDialog?.isShowing == true -> settingsDialog?.dismiss()
            // 드로어에서 뒤로: 바로 끄지 않고 종료할지 먼저 물어본다
            drawerOpen -> showExitConfirmDialog()
            else -> {
                // 전체 화면에서 뒤로: 바로 종료하지 않고 드로어를 연다. 한 번 더 누르면 종료 확인.
                openDrawer(DrawerFocus.CHANNEL)
                Toast.makeText(this, R.string.exit_confirm_toast, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ------------------------------------------------------------------
    // 앱 내 업데이트 (GitHub Release tv-latest 확인 → APK 다운로드 → 시스템 설치 화면)
    // ------------------------------------------------------------------

    private fun currentVersionCode(): Int {
        return try {
            val info = packageManager.getPackageInfo(packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        } catch (e: Exception) {
            0
        }
    }

    private fun currentVersionName(): String {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    /** GitHub Release(tv-latest)에서 최신 버전을 확인한다. manual=true 면 확인 중·최신·실패를 Toast 로 알린다. */
    private fun checkForUpdate(manual: Boolean) {
        if (manual) Toast.makeText(this, R.string.update_checking, Toast.LENGTH_SHORT).show()
        UpdateChecker.check { info, error ->
            if (isFinishing || isDestroyed) return@check
            if (info == null) {
                if (manual) {
                    Toast.makeText(
                        this,
                        getString(R.string.update_check_failed, error ?: "unknown"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@check
            }
            val curCode = currentVersionCode()
            val curName = currentVersionName()
            if (!UpdateChecker.isNewer(info, curCode, curName)) {
                pendingRelease = null
                if (manual) {
                    Toast.makeText(this, getString(R.string.update_latest, curName), Toast.LENGTH_SHORT).show()
                }
                return@check
            }
            pendingRelease = info
            if (manual) {
                // 수동 확인이면 '나중에'로 닫아 둔 상태라도 다시 물어본다
                updateDismissedThisSession = false
                settingsDialog?.dismiss()
            }
            maybeShowUpdateDialog()
        }
    }

    /** 새 버전이 있고 이번 세션에서 '나중에'를 누르지 않았으면 업데이트 대화상자를 띄운다. */
    private fun maybeShowUpdateDialog() {
        val info = pendingRelease ?: return
        if (updateDismissedThisSession) return
        if (isFinishing || isDestroyed) return
        if (drawerOpen || settingsDialog?.isShowing == true || exitDialog?.isShowing == true) return
        if (scheduleDialog?.isShowing == true) return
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
            // 뒤로 가기로 닫아도 '나중에'와 같게 처리한다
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
            Toast.makeText(this, R.string.update_no_apk, Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingRelease = info
            waitingInstallPermission = true
            Toast.makeText(this, R.string.update_need_permission_toast, Toast.LENGTH_LONG).show()
            val permDialog = AlertDialog.Builder(this)
                .setTitle(R.string.update_permission_title)
                .setMessage(R.string.update_permission_message)
                .setNegativeButton(R.string.cancel) { d, _ ->
                    waitingInstallPermission = false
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
            startActivity(intent)
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } catch (e2: Exception) {
                waitingInstallPermission = false
                Toast.makeText(this, R.string.update_permission_open_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** APK를 cacheDir/update 로 내려받으며 진행률 대화상자를 보여준다 (뒤로 가기·취소 버튼으로 취소). */
    private fun beginDownload(info: UpdateChecker.ReleaseInfo) {
        pendingRelease = null
        val dest = File(File(cacheDir, "update"), "korea-tv-player.apk")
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
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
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
                Toast.makeText(this, R.string.update_download_cancelled, Toast.LENGTH_SHORT).show()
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
                downloadDialog?.dismiss()
                installApk(file)
            },
            onError = { message ->
                downloadTask = null
                val wasShowing = downloadDialog?.isShowing == true
                downloadDialog?.dismiss()
                if (wasShowing) {
                    Toast.makeText(this, getString(R.string.update_download_failed, message), Toast.LENGTH_LONG).show()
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
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.update_install_failed, e.message ?: e.javaClass.simpleName),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // ------------------------------------------------------------------
    // 생명주기
    // ------------------------------------------------------------------

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // 홈 버튼 등으로 앱을 떠나는 순간 즉시 소리를 멈춘다 (onStop이 늦게 오거나 건너뛰는 기기 대응)
        handler.removeCallbacks(retryRunnable)
        wasPlayingBeforePause = wasPlayingBeforePause || player.playWhenReady
        player.playWhenReady = false
        player.pause()
    }

    override fun onPause() {
        super.onPause()
        isActivityPaused = true
        resetOkKeyState()
        handler.removeCallbacks(retryRunnable)
        wasPlayingBeforePause = wasPlayingBeforePause || player.playWhenReady
        player.playWhenReady = false
        player.pause()
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(retryRunnable)
        wasPlayingBeforePause = wasPlayingBeforePause || player.playWhenReady
        player.playWhenReady = false
        // 백그라운드에서 스트림 디코더·오디오를 완전히 정지해 소리·데이터 누수를 막는다
        player.stop()
    }

    override fun onResume() {
        super.onResume()
        isActivityPaused = false
        // '알 수 없는 앱 설치' 설정 화면에서 돌아왔을 때: 허용됐으면 바로 다운로드를 시작한다
        if (waitingInstallPermission) {
            val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()
            if (canInstall) {
                waitingInstallPermission = false
                val info = pendingRelease
                if (info != null) beginDownload(info)
            }
        }
        if (wasPlayingBeforePause) {
            wasPlayingBeforePause = false
            if (currentIndex in channels.indices) {
                if (player.playbackState == Player.STATE_IDLE) {
                    playChannel(currentIndex, showOsd = false)
                } else {
                    player.playWhenReady = true
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        } else {
            // 대화상자가 열리거나 창 포커스를 잃는 순간 누르고 있던 OK 추적 상태를 비운다
            resetOkKeyState()
        }
    }

    /** 누르고 있던 OK 키 추적 상태 초기화 — Key Up 이 오지 않은 채 상황이 바뀌어도 다음 키가 막히지 않게. */
    private fun resetOkKeyState() {
        okDown = false
        okLongPressed = false
        channelOkDownPos = -1
        channelOkLongHandled = false
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        EpgRepository.removeListener(epgListener)
        scheduleDialog?.dismiss()
        scheduleDialog = null
        downloadTask?.cancel()
        downloadTask = null
        downloadDialog?.dismiss()
        downloadDialog = null
        updateDialog?.dismiss()
        updateDialog = null
        exitDialog?.dismiss()
        exitDialog = null
        settingsDialog?.dismiss()
        settingsDialog = null
        player.removeListener(playerListener)
        player.release()
        super.onDestroy()
    }

    companion object {
        private const val DEFAULT_PLAYER_USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"
        private const val MAX_AUTO_RETRIES = 2
        private const val MAX_AUTO_SKIPS = 8
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val OSD_DURATION_MS = 3_000L
        private const val OSD_DURATION_MS_EPG = 5_000L
        private const val OSD_EPG_TICK_MS = 5_000L
    }
}
