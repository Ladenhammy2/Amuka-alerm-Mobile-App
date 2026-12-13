# Project-specific ProGuard rules.
# Rules for Room, ML Kit, CameraX and Kotlin serialization are added by
# their respective AARs; add app-specific keep rules here as needed.

# ML Kit vision (pose bundled + face/barcode thin): the native/JNI bridge
# and module registration rely on reflection — keep the whole surface so
# R8 can't strip or rename what libxeno/dynamite call back into.
-keep class com.google.mlkit.** { *; }
-keep class com.google.mlkit.vision.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_mediapipe.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_face.** { *; }
