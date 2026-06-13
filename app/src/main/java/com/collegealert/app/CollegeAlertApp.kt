package com.collegealert.app

import android.app.Application
import com.google.firebase.database.FirebaseDatabase

class CollegeAlertApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Activation de la persistance hors-ligne de Firebase (Cache local)
        try {
            FirebaseDatabase.getInstance().setPersistenceEnabled(true)
        } catch (e: Exception) {
            // Déjà activé
        }
    }
}
