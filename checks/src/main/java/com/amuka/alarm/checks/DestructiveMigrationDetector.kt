package com.amuka.alarm.checks

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import com.intellij.psi.PsiMethod
import org.jetbrains.uast.UCallExpression

/**
 * T-0105: `fallbackToDestructiveMigration*` on a Room builder silently wipes the
 * user's alarms/routines/history on a schema bump. Amuka must always ship a real
 * migration — dropping alarm state mid-sleep is the worst possible failure.
 */
class DestructiveMigrationDetector : Detector(), SourceCodeScanner {

    override fun getApplicableMethodNames() = listOf(
        "fallbackToDestructiveMigration",
        "fallbackToDestructiveMigrationOnDowngrade",
        "fallbackToDestructiveMigrationFrom",
    )

    override fun visitMethodCall(
        context: JavaContext,
        node: UCallExpression,
        method: PsiMethod,
    ) {
        context.report(
            ISSUE,
            node,
            context.getLocation(node),
            "Destructive Room migration wipes alarms/routines — write a real migration instead",
        )
    }

    companion object {
        val ISSUE = Issue.create(
            "DestructiveRoomMigration",
            "Destructive Room migration fallback",
            "Never call `fallbackToDestructiveMigration*` — a schema bump must not " +
                "erase the user's alarms. Add a Migration to AmukaDatabase and bump " +
                "the version (see AGENTS.md → Room).",
            Category.CORRECTNESS,
            8,
            Severity.ERROR,
            Implementation(DestructiveMigrationDetector::class.java, Scope.JAVA_FILE_SCOPE),
        )
    }
}
