package com.junghyun.koreatvplayer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

/** 채널 드로어의 채널 목록 어댑터. [Item.index] 는 전체 채널 목록 기준 인덱스. */
class ChannelAdapter(
    private val onSelected: (Int) -> Unit,
    private val isFavorite: (Channel) -> Boolean = { false },
    private val onLongPressed: (Int) -> Unit = {}
) : RecyclerView.Adapter<ChannelAdapter.Holder>() {

    data class Item(val channel: Channel, val index: Int)

    var items: List<Item> = emptyList()
        set(value) {
            field = value
            notifyDataSetChanged()
        }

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
