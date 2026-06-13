package com.collegealert.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.collegealert.app.R
import com.collegealert.app.adapters.EventAdapter
import com.collegealert.app.databinding.ActivityMainBinding
import com.collegealert.app.models.CollegeEvent
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.messaging.FirebaseMessaging
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var database: FirebaseDatabase
    private lateinit var eventAdapter: EventAdapter
    private var allEvents = mutableListOf<CollegeEvent>()
    private var currentSearchQuery = ""

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        auth = FirebaseAuth.getInstance()
        database = FirebaseDatabase.getInstance()

        FirebaseMessaging.getInstance().subscribeToTopic("all_campus")

        askNotificationPermission()
        setupRecyclerView()
        checkUserRole()
        loadEvents()
        setupFilters()
        setupSearch()

        binding.fabAdd.setOnClickListener {
            startActivity(Intent(this, AddEventActivity::class.java))
        }

        binding.swipeRefresh.setOnRefreshListener {
            loadEvents()
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun setupRecyclerView() {
        eventAdapter = EventAdapter(
            events = allEvents,
            onInterestedClick = { event -> toggleInterest(event) },
            onEditClick = { event -> 
                val intent = Intent(this, AddEventActivity::class.java)
                intent.putExtra("EVENT_ID", event.id)
                startActivity(intent)
            },
            onDeleteClick = { event -> confirmDeleteEvent(event) }
        )
        binding.rvEvents.layoutManager = LinearLayoutManager(this)
        binding.rvEvents.adapter = eventAdapter
    }
    
    private fun confirmDeleteEvent(event: CollegeEvent) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer")
            .setMessage(getString(R.string.delete_event_confirm))
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                database.getReference("events").child(event.id).removeValue()
                Toast.makeText(this, "Événement supprimé", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getString(R.string.no), null)
            .show()
    }

    private fun toggleInterest(event: CollegeEvent) {
        val uid = auth.currentUser?.uid ?: return
        val eventRef = database.getReference("events").child(event.id)
        
        eventRef.get().addOnSuccessListener { snapshot ->
            val currentEvent = snapshot.getValue(CollegeEvent::class.java) ?: return@addOnSuccessListener
            val isInterested = currentEvent.interestedUsers.containsKey(uid)
            
            val newCount = if (isInterested) currentEvent.interestedCount - 1 else currentEvent.interestedCount + 1
            val newUsers = currentEvent.interestedUsers.toMutableMap()
            
            if (isInterested) {
                newUsers.remove(uid)
            } else {
                newUsers[uid] = true
            }
            
            eventRef.child("interestedCount").setValue(maxOf(0, newCount))
            eventRef.child("interestedUsers").setValue(newUsers)
        }
    }

    private fun checkUserRole() {
        val uid = auth.currentUser?.uid ?: return
        database.getReference("users").child(uid).addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    val role = snapshot.child("role").getValue(String::class.java)
                    if (role == "admin") {
                        binding.fabAdd.visibility = View.VISIBLE
                    } else {
                        binding.fabAdd.visibility = View.GONE
                    }
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun loadEvents() {
        binding.swipeRefresh.isRefreshing = true
        database.getReference("events")
            .orderByChild("date")
            .addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    allEvents.clear()
                    for (doc in snapshot.children) {
                        val event = doc.getValue(CollegeEvent::class.java)
                        event?.let { allEvents.add(it) }
                    }
                    allEvents.reverse()
                    binding.swipeRefresh.isRefreshing = false
                    applyFilters()
                }

                override fun onCancelled(error: DatabaseError) {
                    binding.swipeRefresh.isRefreshing = false
                }
            })
    }

    private fun setupFilters() {
        binding.chipGroupFilters.setOnCheckedChangeListener { _, _ ->
            applyFilters()
        }
    }

    private fun setupSearch() {
        binding.searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                currentSearchQuery = query ?: ""
                applyFilters()
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                currentSearchQuery = newText ?: ""
                applyFilters()
                return true
            }
        })
    }

    private fun applyFilters() {
        val checkedId = binding.chipGroupFilters.checkedChipId
        var filtered = when (checkedId) {
            R.id.chipSeminar -> allEvents.filter { it.category == "Seminar" || it.category == "Séminaires" }
            R.id.chipExam -> allEvents.filter { it.category == "Exam" || it.category == "Examens" }
            R.id.chipFest -> allEvents.filter { it.category == "Fest" || it.category == "Festivals" }
            R.id.chipNotice -> allEvents.filter { it.category == "Notice" || it.category == "Avis Importants" }
            else -> allEvents
        }
        
        if (currentSearchQuery.isNotEmpty()) {
            val query = currentSearchQuery.lowercase(Locale.getDefault())
            filtered = filtered.filter { 
                it.title.lowercase(Locale.getDefault()).contains(query) || 
                it.description.lowercase(Locale.getDefault()).contains(query)
            }
        }
        
        if (filtered.isEmpty()) {
            binding.layoutEmptyState.visibility = View.VISIBLE
            binding.rvEvents.visibility = View.GONE
        } else {
            binding.layoutEmptyState.visibility = View.GONE
            binding.rvEvents.visibility = View.VISIBLE
        }
        
        eventAdapter.updateData(filtered)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menu?.add(0, 2, 0, getString(R.string.my_profile))?.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu?.add(0, 1, 1, getString(R.string.logout))?.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            2 -> {
                startActivity(Intent(this, ProfileActivity::class.java))
                true
            }
            1 -> {
                auth.signOut()
                startActivity(Intent(this, AuthActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
