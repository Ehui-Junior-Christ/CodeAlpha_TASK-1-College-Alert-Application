package com.collegealert.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.collegealert.app.R
import com.collegealert.app.databinding.ActivityAddEventBinding
import com.collegealert.app.models.CollegeEvent
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import java.io.ByteArrayOutputStream

class AddEventActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddEventBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var database: FirebaseDatabase
    
    private var selectedImageUri: Uri? = null
    private var eventIdToEdit: String? = null
    private var existingImageUrl: String = ""

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            selectedImageUri = result.data?.data
            if (selectedImageUri != null) {
                binding.ivPreview.setImageURI(selectedImageUri)
                binding.layoutPickImage.visibility = View.GONE
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddEventBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        database = FirebaseDatabase.getInstance()

        binding.toolbar.setNavigationOnClickListener { finish() }

        val categories = arrayOf(
            getString(R.string.category_notice),
            getString(R.string.category_seminar),
            getString(R.string.category_exam),
            getString(R.string.category_fest)
        )
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categories)
        binding.spinnerCategory.adapter = adapter

        eventIdToEdit = intent.getStringExtra("EVENT_ID")
        if (eventIdToEdit != null) {
            binding.toolbar.title = getString(R.string.edit_alert)
            binding.btnPublish.text = getString(R.string.save_changes)
            loadEventData(eventIdToEdit!!)
        }

        binding.cardImagePick.setOnClickListener {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            pickImageLauncher.launch(intent)
        }

        binding.btnPublish.setOnClickListener { publishEvent() }
    }

    private fun loadEventData(id: String) {
        database.getReference("events").child(id).get().addOnSuccessListener { snapshot ->
            val event = snapshot.getValue(CollegeEvent::class.java)
            if (event != null) {
                binding.etTitle.setText(event.title)
                binding.etDescription.setText(event.description)
                binding.etLocation.setText(event.location)
                binding.switchUrgent.isChecked = event.isUrgent
                existingImageUrl = event.imageUrl

                val categories = arrayOf(
                    getString(R.string.category_notice),
                    getString(R.string.category_seminar),
                    getString(R.string.category_exam),
                    getString(R.string.category_fest)
                )
                val index = categories.indexOfFirst { it == event.category }
                if (index >= 0) binding.spinnerCategory.setSelection(index)

                if (event.imageUrl.isNotEmpty()) {
                    binding.layoutPickImage.visibility = View.GONE
                    try {
                        val bytes = Base64.decode(event.imageUrl, Base64.DEFAULT)
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        binding.ivPreview.setImageBitmap(bmp)
                    } catch(e: Exception){}
                }
            }
        }
    }

    private fun publishEvent() {
        val title = binding.etTitle.text.toString()
        val desc = binding.etDescription.text.toString()
        val loc = binding.etLocation.text.toString()
        val cat = binding.spinnerCategory.selectedItem.toString()
        val urgent = binding.switchUrgent.isChecked

        if (title.isEmpty() || desc.isEmpty() || loc.isEmpty()) {
            Toast.makeText(this, "Veuillez remplir tous les champs", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnPublish.isEnabled = false
        binding.btnPublish.text = "Compression..."

        Thread {
            val base64Image = if (selectedImageUri != null) uriToBase64(selectedImageUri!!) else existingImageUrl
            
            runOnUiThread {
                saveEventToDatabase(title, desc, loc, cat, urgent, base64Image ?: "")
            }
        }.start()
    }

    private fun saveEventToDatabase(title: String, desc: String, loc: String, cat: String, urgent: Boolean, imgUrl: String) {
        val currentUserUid = auth.currentUser?.uid ?: return
        
        database.getReference("users").child(currentUserUid).get().addOnSuccessListener { snapshot ->
            val authorName = snapshot.child("name").getValue(String::class.java) ?: "Admin"
            val authorAvatarUrl = snapshot.child("avatarUrl").getValue(String::class.java) ?: ""
            val eventId = eventIdToEdit ?: database.getReference("events").push().key ?: return@addOnSuccessListener
            
            val event = CollegeEvent(
                id = eventId, title = title, description = desc, date = System.currentTimeMillis(),
                location = loc, category = cat, createdBy = currentUserUid,
                authorName = authorName, authorAvatarUrl = authorAvatarUrl,
                imageUrl = imgUrl, isUrgent = urgent
            )

            database.getReference("events").child(eventId).setValue(event)
                .addOnSuccessListener {
                    Toast.makeText(this, "Événement publié !", Toast.LENGTH_SHORT).show()
                    finish()
                }.addOnFailureListener {
                    binding.btnPublish.isEnabled = true
                    binding.btnPublish.text = getString(R.string.publish_alert)
                }
        }
    }

    private fun uriToBase64(uri: Uri): String? {
        return try {
            val inputStream = contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            var width = bitmap.width
            var height = bitmap.height
            val maxSize = 800 
            if (width > maxSize || height > maxSize) {
                val ratio = width.toFloat() / height.toFloat()
                if (width > height) { width = maxSize; height = (width / ratio).toInt() } 
                else { height = maxSize; width = (height * ratio).toInt() }
            }
            val scaledBitmap = Bitmap.createScaledBitmap(bitmap, width, height, true)
            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 50, outputStream)
            Base64.encodeToString(outputStream.toByteArray(), Base64.DEFAULT)
        } catch (e: Exception) { null }
    }
}
