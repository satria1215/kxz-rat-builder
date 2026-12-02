package com.ff.modmenu.pro.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.ff.modmenu.pro.R
import com.ff.modmenu.pro.models.ChatModel

class ChatAdapter(private val chatList: List<ChatModel>) : RecyclerView.Adapter<ChatAdapter.ChatViewHolder>() {

    class ChatViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: android.widget.ImageView = view.findViewById(R.id.ivAvatar)
        val tvName: TextView = view.findViewById(R.id.tvChatName)
        val tvMessage: TextView = view.findViewById(R.id.tvLastMessage)
        val tvTime: TextView = view.findViewById(R.id.tvChatTime)
        val tvUnread: TextView = view.findViewById(R.id.tvUnreadCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChatViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_chat, parent, false)
        return ChatViewHolder(view)
    }

    override fun onBindViewHolder(holder: ChatViewHolder, position: Int) {
        val chat = chatList[position]
        holder.tvName.text = chat.name
        holder.tvMessage.text = chat.lastMessage
        holder.tvTime.text = chat.time
        
        // Handle Avatar type
        if (chat.avatarType == 1) {
            // Photo - Ideally we switch between several photos if we had them.
            // For now using the generated one.
            holder.ivAvatar.setImageResource(R.drawable.panel) 
            // NOTE: In a real app we'd use a Library to load the PNG from assets or similar.
            // Since I only have one PNG and restricted drawable access, I'll use placeholders that WA users recognize.
        } else {
            // Default placeholder (Simulated with a gray icon)
            holder.ivAvatar.setImageResource(android.R.drawable.ic_menu_myplaces)
            holder.ivAvatar.setBackgroundColor(android.graphics.Color.parseColor("#E0E0E0"))
        }

        if (chat.unreadCount > 0) {
            holder.tvUnread.visibility = View.VISIBLE
            holder.tvUnread.text = chat.unreadCount.toString()
            holder.tvTime.setTextColor(android.graphics.Color.parseColor("#25D366"))
        } else {
            holder.tvUnread.visibility = View.GONE
            holder.tvTime.setTextColor(android.graphics.Color.parseColor("#666666"))
        }
    }

    override fun getItemCount() = chatList.size
}
