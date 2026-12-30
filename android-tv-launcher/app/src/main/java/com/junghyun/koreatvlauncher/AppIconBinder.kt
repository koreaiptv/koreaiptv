package com.junghyun.koreatvlauncher

import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView

/**
 * 앱 타일(내 앱 독 · 전체 앱 그리드)에 아이콘을 잘림 없이 그린다 (v1.2).
 *
 * 왜: Android TV 앱 상당수는 16:9 배너(320×180)만 제공하는데, v1.1 은 그 배너를 정사각 타일에
 * CENTER_CROP 으로 채워 넣어 좌우 글자가 잘렸다(‘한국T 플레이…’, ‘yngFlix’, ‘TizenTu’).
 *
 * 규칙
 *  - 16:9 처럼 넓은 배너(aspect > 1.2)  → 어두운 라운드 컨테이너(#1A2033) 위에 FIT_CENTER.
 *                                          글자 한 개도 잘리지 않는다.
 *  - 정사각에 가까운 배너(0.8 ~ 1.2)     → 타일 가득 CENTER_CROP + 라운드 클립 (TV Bro 처럼 꽉 찬 느낌).
 *  - 세로로 긴 배너 / 배너 없음            → 정사각 런처 아이콘(60dp)을 가운데 FIT_CENTER.
 */
object AppIconBinder {

    private const val WIDE_RATIO = 1.2f
    private const val SQUARE_MIN_RATIO = 0.8f
    private const val ICON_DP = 60

    private fun aspect(d: Drawable?): Float {
        if (d == null) return 0f
        val w = d.intrinsicWidth
        val h = d.intrinsicHeight
        if (w <= 0 || h <= 0) return 0f
        return w.toFloat() / h.toFloat()
    }

    /** 내 앱 독 타일(112×104dp 둥근 카드) 안의 아이콘. */
    fun bindDock(imageView: ImageView, app: AppEntry) {
        val banner = app.banner
        val ratio = aspect(banner)
        when {
            banner == null -> bindCentered(imageView, app.icon)
            ratio > WIDE_RATIO || ratio < SQUARE_MIN_RATIO -> bindContained(imageView, banner)
            else -> bindFullBleed(imageView, banner)
        }
    }

    /** 전체 앱 / 고르기 그리드 타일(높이 78dp 프레임) 안의 아이콘. */
    fun bindGrid(imageView: ImageView, app: AppEntry) {
        val banner = app.banner
        if (banner != null && aspect(banner) > WIDE_RATIO) {
            bindContained(imageView, banner)
        } else {
            bindCentered(imageView, app.icon)
        }
    }

    /** 넓은 배너: 어두운 라운드 컨테이너 가득 + FIT_CENTER → 좌우·위아래 어디도 안 잘림. */
    private fun bindContained(imageView: ImageView, drawable: Drawable) {
        imageView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        imageView.scaleType = ImageView.ScaleType.FIT_CENTER
        imageView.setBackgroundResource(R.drawable.bg_icon_frame)
        imageView.clipToOutline = true
        imageView.setImageDrawable(drawable)
    }

    /** 정사각에 가까운 배너: 타일 가득 채우고 라운드로 클립. */
    private fun bindFullBleed(imageView: ImageView, drawable: Drawable) {
        imageView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        imageView.scaleType = ImageView.ScaleType.CENTER_CROP
        imageView.setBackgroundResource(R.drawable.bg_dock_icon_clip)
        imageView.clipToOutline = true
        imageView.setImageDrawable(drawable)
    }

    /** 배너가 없는 앱: 정사각 런처 아이콘을 가운데에 60dp FIT_CENTER. */
    private fun bindCentered(imageView: ImageView, drawable: Drawable?) {
        val size = (ICON_DP * imageView.resources.displayMetrics.density + 0.5f).toInt()
        imageView.layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
        imageView.scaleType = ImageView.ScaleType.FIT_CENTER
        imageView.background = null
        imageView.clipToOutline = false
        imageView.setImageDrawable(drawable)
    }
}
