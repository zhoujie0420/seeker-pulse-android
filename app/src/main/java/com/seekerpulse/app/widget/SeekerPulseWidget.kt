package com.seekerpulse.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.seekerpulse.app.MainActivity
import com.seekerpulse.app.R
import com.seekerpulse.app.data.WatchlistStore
import com.seekerpulse.app.domain.RiskScorer
import com.seekerpulse.app.domain.RiskTier
import com.seekerpulse.app.hardware.RiskNotificationHelper

class SeekerPulseWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, SeekerPulseWidget::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val item = WatchlistStore(context).getPinned()
            val views = RemoteViews(context.packageName, R.layout.widget_seeker_pulse)

            views.setTextViewText(R.id.widget_symbol, item.pairName)
            views.setTextViewText(R.id.widget_price, RiskScorer.formatPriceUsd(item.priceUsd))
            views.setTextViewText(
                R.id.widget_change,
                "${RiskScorer.formatPct(item.priceChange24hPct)} (24h)",
            )
            views.setTextColor(
                R.id.widget_change,
                if (item.priceChange24hPct >= 0.0) Color.parseColor("#14F195")
                else Color.parseColor("#F87171"),
            )
            views.setTextViewText(
                R.id.widget_risk_badge,
                "${item.riskTier.label} • ${item.riskScore}/100",
            )
            val tierColor = when (item.riskTier) {
                RiskTier.SAFE -> Color.parseColor("#14F195")
                RiskTier.WATCH -> Color.parseColor("#F59E0B")
                RiskTier.HIGH_RISK -> Color.parseColor("#EF4444")
            }
            views.setTextColor(R.id.widget_risk_badge, tierColor)
            views.setTextViewText(
                R.id.widget_source,
                "${item.sourceBadge} • Powered by CoinGecko API",
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(RiskNotificationHelper.EXTRA_TOKEN_MINT, item.mintAddress)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
