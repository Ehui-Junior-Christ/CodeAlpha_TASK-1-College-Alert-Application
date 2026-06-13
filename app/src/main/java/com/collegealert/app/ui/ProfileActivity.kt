package com.collegealert.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import coil.load
import coil.transform.CircleCropTransformation
import com.collegealert.app.R
import com.collegealert.app.databinding.ActivityProfileBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import java.io.ByteArrayOutputStream

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var database: FirebaseDatabase
    private var selectedImageUri: Uri? = null

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) openGallery()
        else Toast.makeText(this, "Permission refusée.", Toast.LENGTH_LONG).show()
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            selectedImageUri = result.data?.data
            if (selectedImageUri != null) {
                binding.ivProfilePicture.load(selectedImageUri) {
                    crossfade(true)
                    transformations(CircleCropTransformation())
                }
                Toast.makeText(this, "Photo sélectionnée ✓ Appuyez sur Enregistrer", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        auth = FirebaseAuth.getInstance()
        database = FirebaseDatabase.getInstance()

        loadUserProfile()

        binding.fabChangePhoto.setOnClickListener { checkPermissionAndOpenGallery() }
        binding.btnSaveProfile.setOnClickListener { saveProfile() }

        binding.btnLogoutProfile.setOnClickListener {
            auth.signOut()
            startActivity(Intent(this, AuthActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
        }
    }

    private fun checkPermissionAndOpenGallery() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED) openGallery()
            else requestPermissionLauncher.launch(Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) openGallery()
            else requestPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun openGallery() {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        intent.type = "image/*"
        pickImageLauncher.launch(intent)
    }

    private fun loadUserProfile() {
        val uid = auth.currentUser?.uid ?: return
        binding.tvProfileEmail.text = auth.currentUser?.email ?: ""

        database.getReference("users").child(uid).get().addOnSuccessListener { snapshot ->
            val name = snapshot.child("name").getValue(String::class.java) ?: "Utilisateur"
            val role = snapshot.child("role").getValue(String::class.java) ?: "student"
            val avatarUrl = snapshot.child("avatarUrl").getValue(String::class.java) ?: ""

            binding.etEditName.setText(name)
            binding.tvProfileName.text = name
            binding.tvProfileRole.text = if (role == "admin") "👑 Administrateur" else "🎓 Étudiant"

            if (avatarUrl.isNotEmpty()) {
                try {
                    val bytes = Base64.decode(avatarUrl, Base64.DEFAULT)
                    binding.ivProfilePicture.load(bytes) {
                        crossfade(true)
                        transformations(CircleCropTransformation())
                    }
                } catch (e: Exception) {
                    binding.ivProfilePicture.load(avatarUrl) { transformations(CircleCropTransformation()) }
                }
            }
        }
    }

    private fun saveProfile() {
        val uid = auth.currentUser?.uid ?: return
        val newName = binding.etEditName.text.toString().trim()
        if (newName.isEmpty()) return

        binding.btnSaveProfile.isEnabled = false
        binding.btnSaveProfile.text = "Compression et Sauvegarde..."

        Thread {
            val base64Image = if (selectedImageUri != null) uriToBase64(selectedImageUri!!) else null
            
            runOnUiThread {
                val updates = mutableMapOf<String, Any>("name" to newName)
                if (base64Image != null) updates["avatarUrl"] = base64Image

                database.getReference("users").child(uid).updateChildren(updates)
                    .addOnSuccessListener {
                        Toast.makeText(this, "✅ Profil mis à jour !", Toast.LENGTH_SHORT).show()
                        binding.tvProfileName.text = newName
                        binding.btnSaveProfile.isEnabled = true
                        binding.btnSaveProfile.text = getString(R.string.save_changes)
                    }
            }
        }.start()
    }

    private fun uriToBase64(uri: Uri): String? {
        return try {
            val inputStream = contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            
            // Compression forte pour la base de données
            var width = bitmap.width
            var height = bitmap.height
            val maxSize = 400 // Avatar n'a pas besoin d'être grand
            if (width > maxSize || height > maxSize) {
                val ratio = width.toFloat() / height.toFloat()
                if (width > height) { width = maxSize; height = (width / ratio).toInt() } 
                else { height = maxSize; width = (height * ratio).toInt() }
            }
            val scaledBitmap = Bitmap.createScaledBitmap(bitmap, width, height, true)
            
            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 60, outputStream)
            Base64.encodeToString(outputStream.toByteArray(), Base64.DEFAULT)
        } catch (e: Exception) { null }
    }
}
