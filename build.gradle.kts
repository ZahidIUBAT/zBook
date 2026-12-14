// Root build file. The only plugin in the project is the Android application plugin:
// zBook is plain Java on top of the framework WebView, with no Kotlin, no Compose and
// no Material Components. One external dependency (androidx.webkit) is used only to get
// document-start script injection, which is what makes blocking happen before the first
// frame instead of after it.
plugins {
    alias(libs.plugins.android.application) apply false
}
