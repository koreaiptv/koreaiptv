package com.junghyun.koreatvlauncher

import android.graphics.Rect
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * 전체 앱 / 내 앱 고르기 오버레이의 그리드 어댑터.
 * - pickerMode=false (전체 앱): 담긴 앱에만 ✓ 배지 표시
 * - pickerMode=true (고르기): 모든 타일에 담김(✓) / 비어 있음(○) 배지 표시
 */
class AppGridAdapter(
    private val items: List<AppEntry>,
    private val isPinned: (String) -> Boolean,
    private val pickerMode: Boolean,
    private val onClick: (AppEntry, Int) -> Unit,
    private val onLongClick: (AppEntry, Int) -> Unit
) : RecyclerView.Adapter<AppGridAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.appIcon)
        val label: TextView = view.findViewById(R.id.appLabel)
        val badge: TextView = view.findViewById(R.id.appBadge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_tile, parent, false)
        return Holder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val app = items[position]
        // 16:9 TV 배너는 잘림 없는 FIT_CENTER(어두운 라운드 컨테이너), 나머지는 정사각 아이콘
        AppIconBinder.bindGrid(holder.icon, app)
        holder.label.text = app.label
        holder.itemView.isSelected = holder.itemView.hasFocus()

        val pinned = isPinned(app.packageName)
        if (pickerMode) {
            holder.badge.visibility = View.VISIBLE
            if (pinned) {
                holder.badge.setBackgroundResource(R.drawable.bg_pin_badge)
                holder.badge.text = holder.itemView.context.getString(R.string.badge_pin)
            } else {
                holder.badge.setBackgroundResource(R.drawable.bg_pin_badge_off)
                holder.badge.text = ""
            }
        } else if (pinned) {
            holder.badge.visibility = View.VISIBLE
            holder.badge.setBackgroundResource(R.drawable.bg_pin_badge)
            holder.badge.text = holder.itemView.context.getString(R.string.badge_pin)
        } else {
            holder.badge.visibility = View.GONE
        }

        holder.itemView.setOnClickListener { onClick(app, holder.bindingAdapterPosition) }
        holder.itemView.setOnLongClickListener {
            onLongClick(app, holder.bindingAdapterPosition)
            true
        }
        holder.itemView.setOnFocusChangeListener { v, hasFocus ->
            v.isSelected = hasFocus
            if (hasFocus) {
                v.post {
                    val parent = v.parent
                    if (parent is RecyclerView) {
                        parent.requestChildRectangleOnScreen(v, Rect(0, 0, v.width, v.height), false)
                    }
                }
            }
        }
    }
}
