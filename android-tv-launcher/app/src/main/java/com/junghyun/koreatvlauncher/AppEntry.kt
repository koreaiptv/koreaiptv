package com.junghyun.koreatvlauncher

import android.graphics.drawable.Drawable

/** 홈에 표시되는 설치된 앱 하나. banner 는 없을 수 있다(null 이면 icon 사용). */
data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable,
    val banner: Drawable?
)
