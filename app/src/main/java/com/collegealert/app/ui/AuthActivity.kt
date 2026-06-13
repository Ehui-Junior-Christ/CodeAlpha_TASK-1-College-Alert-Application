package com.collegealert.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.collegealert.app.databinding.ActivityAuthBinding
import com.collegealert.app.models.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var database: FirebaseDatabase
    private var isLoginMode = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        database = FirebaseDatabase.getInstance()

        if (auth.currentUser != null) {
            navigateToMain()
            return
        }

        setupSpinner()

        binding.tvToggleMode.setOnClickListener {
            isLoginMode = !isLoginMode
            updateUI()
        }

        binding.btnSubmit.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please fill in all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            setLoading(true)

            if (isLoginMode) {
                loginUser(email, password)
            } else {
                val name = binding.etName.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show()
                    setLoading(false)
                    return@setOnClickListener
                }
                registerUser(name, email, password)
            }
        }
    }

    private fun setupSpinner() {
        val roles = arrayOf("Student", "Admin")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, roles)
        binding.spinnerRole.adapter = adapter
    }

    private fun updateUI() {
        if (isLoginMode) {
            binding.tvTitle.text = "LOGIN"
            binding.tvSubtitle.text = "Login to College Alerts"
            binding.btnSubmit.text = "LOGIN"
            binding.tvToggleMode.text = "Don't have an account? Click to register"
            binding.etName.visibility = View.GONE
            binding.layoutName.visibility = View.GONE
            binding.tvLabelName.visibility = View.GONE
            binding.spinnerRole.visibility = View.GONE
            binding.layoutSpinnerRole.visibility = View.GONE
            binding.tvLabelRole.visibility = View.GONE
        } else {
            binding.tvTitle.text = "REGISTER"
            binding.tvSubtitle.text = "Create your account"
            binding.btnSubmit.text = "REGISTER"
            binding.tvToggleMode.text = "Already have an account? Click to login"
            binding.etName.visibility = View.VISIBLE
            binding.layoutName.visibility = View.VISIBLE
            binding.tvLabelName.visibility = View.VISIBLE
            binding.spinnerRole.visibility = View.VISIBLE
            binding.layoutSpinnerRole.visibility = View.VISIBLE
            binding.tvLabelRole.visibility = View.VISIBLE
        }
    }

    private fun setLoading(isLoading: Boolean) {
        binding.btnSubmit.isEnabled = !isLoading
        binding.btnSubmit.text = if (isLoading) "Veuillez patienter..." else if (isLoginMode) "LOGIN" else "REGISTER"
    }

    private fun loginUser(email: String, pass: String) {
        auth.signInWithEmailAndPassword(email, pass).addOnCompleteListener { task ->
            if (task.isSuccessful) {
                navigateToMain()
            } else {
                setLoading(false)
                Toast.makeText(this, "Login failed: ${task.exception?.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun registerUser(name: String, email: String, pass: String) {
        auth.createUserWithEmailAndPassword(email, pass).addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val user = auth.currentUser
                val roleSelection = binding.spinnerRole.selectedItem.toString().lowercase()
                
                val userProfile = UserProfile(
                    uid = user?.uid ?: "",
                    name = name,
                    email = email,
                    role = roleSelection
                )

                user?.uid?.let { uid ->
                    database.getReference("users").child(uid).setValue(userProfile)
                        .addOnSuccessListener {
                            Toast.makeText(this, "Registration Successful", Toast.LENGTH_SHORT).show()
                            navigateToMain()
                        }
                        .addOnFailureListener { e ->
                            setLoading(false)
                            Toast.makeText(this, "Error database: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                }
            } else {
                setLoading(false)
                Toast.makeText(this, "Registration failed: ${task.exception?.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun navigateToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
