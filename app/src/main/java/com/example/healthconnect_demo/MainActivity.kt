package com.example.healthconnect_demo

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.health.connect.client.HealthConnectClient
import com.example.healthconnect_demo.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnConnect.setOnClickListener {
            val availabilityStatus = HealthConnectClient.getSdkStatus(this)
            when (availabilityStatus) {
                HealthConnectClient.SDK_UNAVAILABLE -> {
                    Toast.makeText(
                        this,
                        getString(R.string.error_not_available),
                        Toast.LENGTH_LONG
                    ).show()
                }
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                    // HealthConnect アプリのインストールを促す
                    val uriString = "market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"
                    startActivity(
                        Intent(Intent.ACTION_VIEW).apply {
                            setPackage("com.android.vending")
                            data = android.net.Uri.parse(uriString)
                        }
                    )
                }
                HealthConnectClient.SDK_AVAILABLE -> {
                    startActivity(Intent(this, HealthDataActivity::class.java))
                }
            }
        }
    }
}
