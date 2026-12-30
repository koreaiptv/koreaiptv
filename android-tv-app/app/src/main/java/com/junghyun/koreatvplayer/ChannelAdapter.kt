package com.junghyun.koreatvplayer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

/**
 * 채널 드로어의 채널 목록 어댑터. [Item.index] 는 전체 채널 목록 기준 인덱스.
 *
 * v1.11 — 포커스 먹통 버그 수정:
 * 목록을 통째로 `notifyDataSetChanged()` 하면 모든 행이 FLAG_INVALID 가 되어
 * RecyclerView 가 포커스된 행 뷰를 아예 제거(removeViewAt)해 버리고, 그 순간 창의 포커스가
 * 사라져 D-pad 키가 전부 먹통이 됐다. 그래서
 *  - 같은 채널은 항상 같은 stable ID → 행 뷰를 새로 만들지 않고 재사용한다.
 *  - 목록 변경은 [submit] (DiffUtil) 으로 바뀐 행만 갱신한다.
 */
class ChannelAdapter(
    private val onSelected: (Int) -> Unit,
    private val isFavorite: (Channel) -> Boolean = { false },
    private val onLongPressed: (Int) -> Unit = {}
) : RecyclerView.Adapter<ChannelAdapter.Holder>() {

    data class Item(val channel: Channel, val index: Int)

    var items: List<Item> = emptyList()
        private set

    init {
        // 같은 채널(전체 목록 인덱스)은 언제나 같은 ID
        setHasStableIds(true)
    }

    /**
     * 목록을 바꾼다. 바뀐 행만 갱신하므로(통째 notifyDataSetChanged 금지) 포커스된 행이
     * 제거·재활용되어 포커스가 사라지는 일이 없다.
     */
    fun submit(newItems: List<Item>) {
        val old = items
        if (old === newItems) {
            notifyItemRangeChanged(0, newItems.size)
            return
        }
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = old.size
            override fun getNewListSize(): Int = newItems.size

            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean {
                val a = old[oldPos]
                val b = newItems[newPos]
                return a.index == b.index && a.channel.favKey == b.channel.favKey
            }

            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean {
                val a = old[oldPos]
                val b = newItems[newPos]
                return a.index == b.index &&
                    a.channel.name == b.channel.name &&
                    a.channel.group == b.channel.group &&
                    a.channel.url == b.channel.url
            }
        }, true)
        items = newItems
        diff.dispatchUpdatesTo(this)
    }

    override fun getItemId(position: Int): Long = items[position].index.toLong()

    /** 현재 재생 중인 채널의 전체 목록 인덱스 */
    var activeIndex: Int = -1

    fun positionOf(fullIndex: Int): Int = items.indexOfFirst { it.index == fullIndex }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val number: TextView = view.findViewById(R.id.itemNumber)
        val name: TextView = view.findViewById(R.id.itemName)
        val group: TextView = view.findViewById(R.id.itemGroup)
        val badge: TextView = view.findViewById(R.id.itemBadge)
        val star: TextView = view.findViewById(R.id.itemStar)
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val active = item.index == activeIndex
        holder.number.text = String.format(Locale.US, "%02d", item.index + 1)
        holder.name.text = item.channel.name
        holder.group.text = item.channel.group
        holder.badge.text = if (active) "▶" else ""
        val fav = isFavorite(item.channel)
        holder.star.text = if (fav) "★" else "☆"
        holder.star.isSelected = fav
        holder.itemView.isActivated = active
        holder.itemView.setOnClickListener { onSelected(item.index) }
        holder.itemView.setOnLongClickListener {
            onLongPressed(item.index)
            true
        }
    }
}
