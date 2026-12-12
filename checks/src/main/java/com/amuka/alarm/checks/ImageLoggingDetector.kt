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
 * T-0105: camera frames (ImageProxy/Image/Bitmap/InputImage) must never be
 * logged — they're huge payloads and may contain the user's face.
 */
class ImageLoggingDetector : Detector(), SourceCodeScanner {

    override fun getApplicableMethodNames() = listOf(
        "v", "d", "i", "w", "e", "wtf", "log",
    )

    override fun visitMethodCall(
        context: JavaContext,
        node: UCallExpression,
        method: PsiMethod,
    ) {
        val evaluator = context.evaluator
        val isLogger = LOG_OWNERS.any { evaluator.isMemberInClass(method, it) }
        if (!isLogger) return

        for (arg in node.valueArguments) {
            val type = arg.getExpressionType() ?: continue
            val qn = evaluator.getTypeClass(type)?.qualifiedName ?: continue
            if (qn in IMAGE_TYPES) {
                context.report(
                    ISSUE,
                    arg,
                    context.getLocation(arg),
                    "Do not log $qn — camera frames are heavy payloads and may contain a face",
                )
            }
        }
    }

    companion object {
        private val LOG_OWNERS = setOf(
            "timber.log.Timber",
            "android.util.Log",
        )
        private val IMAGE_TYPES = setOf(
            "android.graphics.Bitmap",
            "android.media.Image",
            "androidx.camera.core.ImageProxy",
            "com.google.mlkit.vision.common.InputImage",
        )

        val ISSUE = Issue.create(
            "ImagePayloadLogged",
            "Image/frame object passed to a logger",
            "Logging a Bitmap/Image/ImageProxy/InputImage dumps frame data into " +
                "logcat — heavy, and a privacy leak for face/QR frames. Log " +
                "dimensions or counts instead.",
            Category.SECURITY,
            8,
            Severity.ERROR,
            Implementation(ImageLoggingDetector::class.java, Scope.JAVA_FILE_SCOPE),
        )
    }
}
