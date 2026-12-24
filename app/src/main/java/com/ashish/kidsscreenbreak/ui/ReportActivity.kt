package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.ReportLogic
import com.ashish.kidsscreenbreak.core.SessionKind
import com.ashish.kidsscreenbreak.core.TimeFmt

class ReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_report)
        findViewById<Button>(R.id.btnReportBack).setOnClickListener { finish() }
        bind()
        findViewById<Button>(R.id.btnReportBack).requestFocus()
    }

    override fun onResume() {
        super.onResume()
        bind()
    }

    private fun bind() {
        val controller = AppController.get(this)
        val report = controller.state.report
        val tz = controller.tz()
        val apps = controller.todayReportApps()
        findViewById<TextView>(R.id.reportTotal).text =
            TimeFmt.couchDuration(ReportLogic.sessionWatchSeconds(report, controller.now()))

        val appList = findViewById<LinearLayout>(R.id.reportAppList)
        appList.removeAllViews()
        val inflater = LayoutInflater.from(this)
        if (apps.isEmpty()) {
            appList.addView(emptyLabel())
        } else {
            val max = apps.maxOf { it.third }.coerceAtLeast(1)
            apps.forEach { (_, label, seconds) ->
                val row = inflater.inflate(R.layout.item_report_app, appList, false)
                row.findViewById<TextView>(R.id.appName).text = label
                row.findViewById<TextView>(R.id.appDuration).text = TimeFmt.couchDuration(seconds)
                row.findViewById<ProgressBar>(R.id.appBar).progress = (seconds * 100) / max
                appList.addView(row)
            }
        }

        val sessionList = findViewById<LinearLayout>(R.id.reportSessionList)
        sessionList.removeAllViews()
        if (report.sessions.isEmpty()) {
            sessionList.addView(emptyLabel())
        } else {
            report.sessions.forEach { session ->
                val row = inflater.inflate(R.layout.item_report_session, sessionList, false)
                row.findViewById<TextView>(R.id.sessionKind).text = if (session.kind == SessionKind.BREAK) {
                    getString(R.string.report_break_prefix)
                } else {
                    getString(R.string.report_watch_prefix)
                }
                row.findViewById<TextView>(R.id.sessionRange).text =
                    TimeFmt.rangeLabel(session.startMs, session.endMs, tz)
                sessionList.addView(row)
            }
        }
    }

    private fun emptyLabel(): TextView {
        return TextView(this).apply {
            text = getString(R.string.report_none)
            setTextColor(resources.getColor(R.color.muted))
            textSize = 18f
        }
    }
}
