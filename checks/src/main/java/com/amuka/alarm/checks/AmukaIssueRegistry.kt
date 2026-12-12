package com.amuka.alarm.checks

import com.android.tools.lint.client.api.IssueRegistry
import com.android.tools.lint.client.api.Vendor
import com.android.tools.lint.detector.api.CURRENT_API

class AmukaIssueRegistry : IssueRegistry() {
    override val issues = listOf(
        DestructiveMigrationDetector.ISSUE,
        ImageLoggingDetector.ISSUE,
    )
    override val api = CURRENT_API
    override val minApi = 14
    override val vendor = Vendor("Amuka")
}
