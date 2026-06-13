package com.collegealert.app.adapters

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.collegealert.app.databinding.ItemEventBinding
import com.collegealert.app.models.CollegeEvent
import com.google.firebase.auth.FirebaseAuth
import java.util.Date

class EventAdapter(
    private var events: List<CollegeEvent>,
    private val onInterestedClick: (CollegeEvent) -> Unit,
    private val onEditClick: (CollegeEvent) -> Unit,
    private val onDeleteClick: (CollegeEvent) -> Unit
) : RecyclerView.Adapter<EventAdapter.EventViewHolder>() {

    // Cache for author profiles to avoid redundant Firebase database calls
    private val authorCache = mutableMapOf<String, Pair<String, String>>() // uid -> Pair(name, avatarUrl)

    class EventViewHolder(val binding: ItemEventBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventViewHolder {
        val binding = ItemEventBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return EventViewHolder(binding)
    }

    override fun onBindViewHolder(holder: EventViewHolder, position: Int) {
        val event = events[position]
        val context = holder.itemView.context
        val currentUserUid = FirebaseAuth.getInstance().currentUser?.uid
        
        holder.binding.tvTitle.text = event.title
        holder.binding.tvDescription.text = event.description
        holder.binding.tvCategory.text = event.category
        holder.binding.tvLocation.text = "📍 Lieu: ${event.location}"
        holder.binding.btnInterested.text = "👍 Intéressé(e) (${event.interestedCount})"
        
        // Initial setup with static event data
        holder.binding.tvAuthorName.text = if (event.authorName.isNotEmpty()) "Par: ${event.authorName}" else "Admin"
        if (event.authorAvatarUrl.isNotEmpty()) {
            try {
                val bytes = android.util.Base64.decode(event.authorAvatarUrl, android.util.Base64.DEFAULT)
                holder.binding.ivAuthorAvatar.load(bytes) {
                    crossfade(true)
                    placeholder(com.collegealert.app.R.drawable.ic_user)
                    error(com.collegealert.app.R.drawable.ic_user)
                    transformations(CircleCropTransformation())
                }
            } catch (e: Exception) {
                holder.binding.ivAuthorAvatar.load(event.authorAvatarUrl) {
                    placeholder(com.collegealert.app.R.drawable.ic_user)
                    error(com.collegealert.app.R.drawable.ic_user)
                    transformations(CircleCropTransformation())
                }
            }
        } else {
            holder.binding.ivAuthorAvatar.load(com.collegealert.app.R.drawable.ic_user) {
                transformations(CircleCropTransformation())
            }
        }

        // Dynamically fetch latest profile if createdBy is available
        // Tag the holder root with event id to detect recycled views
        holder.binding.root.tag = event.id
        if (event.createdBy.isNotEmpty()) {
            val cached = authorCache[event.createdBy]
            if (cached != null) {
                val (name, avatarUrl) = cached
                holder.binding.tvAuthorName.text = "Par: $name"
                if (avatarUrl.isNotEmpty()) {
                    try {
                        val bytes = android.util.Base64.decode(avatarUrl, android.util.Base64.DEFAULT)
                        holder.binding.ivAuthorAvatar.load(bytes) {
                            crossfade(true)
                            placeholder(com.collegealert.app.R.drawable.ic_user)
                            error(com.collegealert.app.R.drawable.ic_user)
                            transformations(CircleCropTransformation())
                        }
                    } catch (e: Exception) {
                        holder.binding.ivAuthorAvatar.load(avatarUrl) {
                            placeholder(com.collegealert.app.R.drawable.ic_user)
                            error(com.collegealert.app.R.drawable.ic_user)
                            transformations(CircleCropTransformation())
                        }
                    }
                } else {
                    holder.binding.ivAuthorAvatar.load(com.collegealert.app.R.drawable.ic_user) {
                        transformations(CircleCropTransformation())
                    }
                }
            } else {
                val database = com.google.firebase.database.FirebaseDatabase.getInstance()
                val eventIdSnapshot = event.id
                database.getReference("users").child(event.createdBy).get()
                    .addOnSuccessListener { snapshot ->
                        if (snapshot.exists()) {
                            val name = snapshot.child("name").getValue(String::class.java) ?: "Admin"
                            val avatarUrl = snapshot.child("avatarUrl").getValue(String::class.java) ?: ""
                            
                            // Cache the result
                            authorCache[event.createdBy] = Pair(name, avatarUrl)
                            
                            // Only update if this holder is still showing the same event
                            if (holder.binding.root.tag == eventIdSnapshot) {
                                holder.binding.tvAuthorName.text = "Par: $name"
                                if (avatarUrl.isNotEmpty()) {
                                    try {
                                        val bytes = android.util.Base64.decode(avatarUrl, android.util.Base64.DEFAULT)
                                        holder.binding.ivAuthorAvatar.load(bytes) {
                                            crossfade(true)
                                            placeholder(com.collegealert.app.R.drawable.ic_user)
                                            error(com.collegealert.app.R.drawable.ic_user)
                                            transformations(CircleCropTransformation())
                                        }
                                    } catch (e: Exception) {
                                        holder.binding.ivAuthorAvatar.load(avatarUrl) {
                                            placeholder(com.collegealert.app.R.drawable.ic_user)
                                            error(com.collegealert.app.R.drawable.ic_user)
                                            transformations(CircleCropTransformation())
                                        }
                                    }
                                } else {
                                    holder.binding.ivAuthorAvatar.load(com.collegealert.app.R.drawable.ic_user) {
                                        transformations(CircleCropTransformation())
                                    }
                                }
                            }
                        }
                    }
            }
        }
        
        // Image de l'Événement
        if (event.imageUrl.isNotEmpty()) {
            holder.binding.ivEventImage.visibility = View.VISIBLE
            try {
                val bytes = android.util.Base64.decode(event.imageUrl, android.util.Base64.DEFAULT)
                holder.binding.ivEventImage.load(bytes) {
                    crossfade(true)
                }
            } catch (e: Exception) {
                holder.binding.ivEventImage.load(event.imageUrl)
            }
        } else {
            holder.binding.ivEventImage.visibility = View.GONE
        }
        
        // Boutons Edit/Delete si auteur
        if (currentUserUid == event.createdBy) {
            holder.binding.btnEditEvent.visibility = View.VISIBLE
            holder.binding.btnDeleteEvent.visibility = View.VISIBLE
            
            holder.binding.btnEditEvent.setOnClickListener { onEditClick(event) }
            holder.binding.btnDeleteEvent.setOnClickListener { onDeleteClick(event) }
        } else {
            holder.binding.btnEditEvent.visibility = View.GONE
            holder.binding.btnDeleteEvent.visibility = View.GONE
        }
        
        if (event.isUrgent) {
            holder.binding.tvUrgentBadge.visibility = View.VISIBLE
        } else {
            holder.binding.tvUrgentBadge.visibility = View.GONE
        }
        
        // Countdown for Exam
        if (event.category == "Exam" || event.category == "Examens") {
            val diff = event.date - System.currentTimeMillis()
            if (diff > 0) {
                val days = diff / (1000 * 60 * 60 * 24)
                holder.binding.tvCountdown.visibility = View.VISIBLE
                holder.binding.tvCountdown.text = "⏳ Il reste: $days jours avant l'épreuve"
            } else {
                holder.binding.tvCountdown.visibility = View.GONE
            }
        } else {
            holder.binding.tvCountdown.visibility = View.GONE
        }
        
        val dateString = DateFormat.format("dd MMM yyyy, HH:mm", Date(event.date)).toString()
        holder.binding.tvDate.text = dateString
        
        // Interested Button Logic
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
        val isInterested = uid != null && event.interestedUsers.containsKey(uid)
        
        holder.binding.btnInterested.text = if (isInterested) "✓ Intéressé(e)" else "Ça m'intéresse"
        val tintColor = if (isInterested) 
            android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#22C55E"))
        else 
            android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#8142FF"))
        holder.binding.btnInterested.setTextColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE))
        holder.binding.btnInterested.backgroundTintList = tintColor

        holder.binding.btnInterested.setOnClickListener {
            // Animation rebond Emil Kowalski
            it.animate().scaleX(0.9f).scaleY(0.9f).setDuration(100).withEndAction {
                it.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
            }.start()
            onInterestedClick(event)
        }
        
        // Intents...
        holder.binding.btnShare.setOnClickListener {
            val shareText = "📢 Alerte Campus !\n\n*${event.title}*\nCatégorie: ${event.category}\nDate: $dateString\nLieu: ${event.location}\n\nNe manquez pas cet événement !"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Partager l'événement"))
        }
        
        holder.binding.btnCalendar.setOnClickListener {
            val intent = Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, event.title)
                .putExtra(CalendarContract.Events.DESCRIPTION, event.description)
                .putExtra(CalendarContract.Events.EVENT_LOCATION, event.location)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.date)
            try { context.startActivity(intent) } catch (e: Exception) {}
        }
        
        holder.binding.btnMap.setOnClickListener {
            val uri = Uri.parse("geo:0,0?q=${Uri.encode(event.location + " campus")}")
            val mapIntent = Intent(Intent.ACTION_VIEW, uri)
            try { context.startActivity(mapIntent) } catch (e: Exception) {}
        }
        
        holder.binding.btnSummary.setOnClickListener {
            val summary = "✨ Résumé Express :\n\n- Quoi : ${event.title}\n- Quand : $dateString\n- Où : ${event.location}\n- Priorité : ${if(event.isUrgent) "Haute" else "Normale"}"
            AlertDialog.Builder(context)
                .setTitle("Résumé par l'IA")
                .setMessage(summary)
                .setPositiveButton("Fermer", null)
                .show()
        }
    }

    override fun getItemCount() = events.size
    
    fun updateData(newEvents: List<CollegeEvent>) {
        this.events = newEvents
        notifyDataSetChanged()
    }
}
