package com.junghyun.koreatvlauncher

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import java.text.Collator
import java.util.Locale

/**
 * 설치된 런처 앱(Android TV LEANBACK + 일반 LAUNCHER)을 모두 읽어
 * 패키지 기준으로 중복을 제거하고 한글/영문 이름순으로 정렬해 돌려준다.
 * (TV 런처 인텐트를 먼저 조회하므로 TV 전용 액티비티가 우선 선택된다.)
 */
object AppRepository {

    fun loadInstalledApps(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val found = LinkedHashMap<String, AppEntry>()

        val queries = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        )

        for (query in queries) {
            val resolved: List<ResolveInfo> = try {
                pm.queryIntentActivities(query, 0)
            } catch (t: Throwable) {
                emptyList()
            }
            for (info in resolved) {
                val activityInfo = info.activityInfo ?: continue
                val pkg = activityInfo.packageName ?: continue
                if (pkg == context.packageName) continue
                if (found.containsKey(pkg)) continue

                val label: String = try {
                    info.loadLabel(pm)?.toString()?.trim().orEmpty()
                } catch (t: Throwable) {
                    ""
                }
                val icon = try {
                    info.loadIcon(pm)
                } catch (t: Throwable) {
                    null
                } ?: pm.defaultActivityIcon
                val banner = try {
                    activityInfo.loadBanner(pm)
                } catch (t: Throwable) {
                    null
                }

                found[pkg] = AppEntry(
                    packageName = pkg,
                    activityName = activityInfo.name ?: "",
                    label = label.ifEmpty { pkg },
                    icon = icon,
                    banner = banner
                )
            }
        }

        val collator = Collator.getInstance(Locale.KOREAN)
        val list = ArrayList(found.values)
        list.sortWith(Comparator<AppEntry> { a, b -> collator.compare(a.label, b.label) })
        return list
    }
}
