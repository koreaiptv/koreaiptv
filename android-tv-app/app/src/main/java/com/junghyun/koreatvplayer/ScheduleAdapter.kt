package com.junghyun.koreatvplayer

import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 오늘 전체 편성표 대화상자의 목록 어댑터 (v1.15).
 * 한 행 = 프로그램 하나. 시각은 기기 시간대(베트남 UTC+7 · 한국 UTC+9) 기준 HH:mm 로 표시한다.
 * - 지금 방송 중인 행: `● 지금` 배지 + 파란 활성 배경
 * - 이미 지난 행: 흐리게
 * - D-pad ▲▼ 는 행 사이를 직접 옮겨 다니며, RecyclerView 가 포커스 행을 따라 스크롤한다.
 */
class ScheduleAdapter : RecyclerView.Adapter<ScheduleAdapter.Holder>() {

    data class Row(val program: EpgRepository.Program, val live: Boolean, val past: Boolean)

    private var rows: List<Row> = emptyList()
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.US)

    @Suppress("NotifyDataSetChanged")
    fun submit(newRows: List<Row>) {
        rows = newRows
        notifyDataSetChanged()
    }

    fun rowCount(): Int = rows.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val time: TextView = view.findViewById(R.id.scheduleRowTime)
        val title: TextView = view.findViewById(R.id.scheduleRowTitle)
        val live: TextView = view.findViewById(R.id.scheduleRowLive)
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_schedule, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        val p = row.program
        holder.time.text = "%s–%s".format(Locale.US, timeFormat.format(Date(p.startSec * 1000L)), timeFormat.format(Date(p.endSec * 1000L)))
        holder.title.text = p.title
        holder.live.visibility = if (row.live) View.VISIBLE else View.GONE
        holder.itemView.isActivated = row.live
        holder.itemView.alpha = if (row.past) 0.45f else 1f
        holder.time.setTextColor(
            ContextCompat.getColor(holder.itemView.context, if (row.live) R.color.accent else R.color.text_secondary)
        )
        holder.title.setTextColor(
            ContextCompat.getColor(holder.itemView.context, if (row.past) R.color.text_hint else R.color.text_primary)
        )
        holder.itemView.setOnClickListener { /* 선택 동작 없음 — 재생을 끊지 않는다 */ }
        holder.itemView.setOnKeyListener { v, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_DOWN -> return@setOnKeyListener moveFocus(v, 1)
                    KeyEvent.KEYCODE_DPAD_UP -> return@setOnKeyListener moveFocus(v, -1)
                }
            }
            false
        }
    }

    /** [view] 가 놓인 행에서 delta 만큼 떨어진 행으로 포커스를 옮긴다. 끝에서는 그대로 머문다. */
    private fun moveFocus(view: View, delta: Int): Boolean {
        val rv = view.parent as? RecyclerView ?: return false
        val pos = rv.getChildAdapterPosition(view)
        if (pos == RecyclerView.NO_POSITION) return false
        val target = pos + delta
        if (target < 0 || target >= rows.size) return true
        val vh = rv.findViewHolderForAdapterPosition(target)
        if (vh != null) {
            vh.itemView.requestFocus()
        } else {
            rv.scrollToPosition(target)
            rv.post { rv.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus() }
        }
        return true
    }
}
