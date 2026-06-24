package com.example.healthconnect_demo

import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.lifecycle.lifecycleScope
import com.example.healthconnect_demo.databinding.ActivityHealthDataBinding
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

class HealthDataActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHealthDataBinding
    private lateinit var healthConnectClient: HealthConnectClient
    private var permissionRequested = false

    private val PERMISSIONS = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
    )

    private val requestPermissionsLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted: Set<String> ->
        Log.d("HealthConnect", "Permission result: $granted")
        permissionRequested = false
        if (granted.isNotEmpty()) {
            fetchHealthData()
        } else {
            showError(getString(R.string.error_permission_denied))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHealthDataBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        healthConnectClient = HealthConnectClient.getOrCreate(this)
    }

    override fun onResume() {
        super.onResume()
        if (!permissionRequested) {
            checkPermissionsAndFetch()
        }
    }

    private fun checkPermissionsAndFetch() {
        lifecycleScope.launch {
            try {
                val granted = healthConnectClient.permissionController.getGrantedPermissions()
                Log.d("HealthConnect", "Granted permissions: $granted")
                val hasAny = PERMISSIONS.any { it in granted }
                if (hasAny) {
                    fetchHealthData()
                } else {
                    permissionRequested = true
                    requestPermissionsLauncher.launch(PERMISSIONS)
                }
            } catch (e: Exception) {
                Log.e("HealthConnect", "Permission check failed", e)
                showError(getString(R.string.error_fetch_failed, e.message))
            }
        }
    }

    private fun fetchHealthData() {
        showLoading(true)
        lifecycleScope.launch {
            try {
                runCatching { fetchSteps() }
                runCatching { fetchHeartRate() }
                runCatching { fetchSleep() }
                runCatching { fetchWeight() }
                showLoading(false)
                val anyVisible = listOf(
                    binding.cardSteps, binding.cardHeartRate,
                    binding.cardSleep, binding.cardWeight
                ).any { it.visibility == View.VISIBLE }
                if (!anyVisible) showError(getString(R.string.error_no_data))
            } catch (e: Exception) {
                showLoading(false)
                showError(getString(R.string.error_fetch_failed, e.message))
            }
        }
    }

    private suspend fun fetchSteps() {
        val now = Instant.now()
        val sevenDaysAgo = now.minus(7, ChronoUnit.DAYS)
        val response = healthConnectClient.readRecords(
            ReadRecordsRequest(
                recordType = StepsRecord::class,
                timeRangeFilter = TimeRangeFilter.between(sevenDaysAgo, now)
            )
        )
        val totalSteps = response.records.sumOf { it.count }
        if (totalSteps > 0) {
            binding.tvSteps.text = "%,d ${getString(R.string.unit_steps)}".format(totalSteps)
            binding.tvStepsPeriod.text = "過去7日間の合計"
            binding.cardSteps.visibility = View.VISIBLE
        }
    }

    private suspend fun fetchHeartRate() {
        val now = Instant.now()
        val oneDayAgo = now.minus(1, ChronoUnit.DAYS)
        val response = healthConnectClient.readRecords(
            ReadRecordsRequest(
                recordType = HeartRateRecord::class,
                timeRangeFilter = TimeRangeFilter.between(oneDayAgo, now)
            )
        )
        val latestRecord = response.records.lastOrNull()
        val latestSample = latestRecord?.samples?.lastOrNull()
        if (latestSample != null) {
            binding.tvHeartRate.text = "${latestSample.beatsPerMinute} ${getString(R.string.unit_bpm)}"
            val formatter = DateTimeFormatter.ofPattern("MM/dd HH:mm")
            val time = LocalDateTime.ofInstant(latestSample.time, ZoneId.systemDefault())
            binding.tvHeartRateTime.text = "計測時刻: ${formatter.format(time)}"
            binding.cardHeartRate.visibility = View.VISIBLE
        }
    }

    private suspend fun fetchSleep() {
        val now = Instant.now()
        val sevenDaysAgo = now.minus(7, ChronoUnit.DAYS)
        val response = healthConnectClient.readRecords(
            ReadRecordsRequest(
                recordType = SleepSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(sevenDaysAgo, now)
            )
        )
        val latestSession = response.records.lastOrNull()
        if (latestSession != null) {
            val durationMillis = latestSession.endTime.toEpochMilli() - latestSession.startTime.toEpochMilli()
            val hours = durationMillis / 3_600_000.0
            binding.tvSleep.text = "%.1f ${getString(R.string.unit_hours)}".format(hours)
            val formatter = DateTimeFormatter.ofPattern("MM/dd")
            val date = LocalDateTime.ofInstant(latestSession.startTime, ZoneId.systemDefault())
            binding.tvSleepPeriod.text = "${formatter.format(date)} の睡眠"
            binding.cardSleep.visibility = View.VISIBLE
        }
    }

    private suspend fun fetchWeight() {
        val now = Instant.now()
        val thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS)
        val response = healthConnectClient.readRecords(
            ReadRecordsRequest(
                recordType = WeightRecord::class,
                timeRangeFilter = TimeRangeFilter.between(thirtyDaysAgo, now)
            )
        )
        val latestRecord = response.records.lastOrNull()
        if (latestRecord != null) {
            val kg = (latestRecord.weight.inKilograms * 10).roundToInt() / 10.0
            binding.tvWeight.text = "$kg ${getString(R.string.unit_kg)}"
            val formatter = DateTimeFormatter.ofPattern("MM/dd HH:mm")
            val time = LocalDateTime.ofInstant(latestRecord.time, ZoneId.systemDefault())
            binding.tvWeightTime.text = "計測時刻: ${formatter.format(time)}"
            binding.cardWeight.visibility = View.VISIBLE
        }
    }

    private fun showLoading(show: Boolean) {
        binding.progressBar.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showError(message: String) {
        binding.tvError.text = message
        binding.tvError.visibility = View.VISIBLE
    }
}
