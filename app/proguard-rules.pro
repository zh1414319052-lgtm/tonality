# Tonality Release R8 / ProGuard Rules

-keepattributes SourceFile,LineNumberTable
-keep class net.currit.tonality.updates.** { *; }
-keep class mn.tck.semitone.** { *; }
-keepclassmembers class net.currit.tonality.TonalityPianoView {
    public void *(android.view.View);
}
