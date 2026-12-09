package com.seekerpulse.app.hardware

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.seekerpulse.app.MainActivity
import com.seekerpulse.app.R
import com.seekerpulse.app.domain.RiskAssessment
import com.seekerpulse.app.domain.RiskScorer
import com.seekerpulse.app.domain.RiskTier
import com.seekerpulse.app.domain.TokenPoolMetrics

object RiskNotificationHelper {
    const val CHANNEL_ID = "seekerpulse_risk_alerts"
    const val EXTRA_TOKEN_MINT = "extra_token_mint"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postRiskAlert(
        context: Context,
        metrics: TokenPoolMetrics,
        assessment: RiskAssessment,
    ): Boolean {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TOKEN_MINT, metrics.mintAddress)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            metrics.mintAddress.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when (assessment.tier) {
            RiskTier.HIGH_RISK -> "HIGH RISK Alert: ${metrics.symbol} (${assessment.score}/100)"
            RiskTier.WATCH -> "Watch Alert: ${metrics.symbol} (${assessment.score}/100)"
            RiskTier.SAFE -> "Price Pulse: ${metrics.symbol} (${assessment.score}/100)"
        }
        val body = "${RiskScorer.formatPriceUsd(metrics.priceUsd)} (${RiskScorer.formatPct(metrics.priceChange24hPct)} 24h) • " +
            (assessment.findings.firstOrNull() ?: assessment.summary)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(metrics.mintAddress.hashCode(), notification)
        return true
    }
}
