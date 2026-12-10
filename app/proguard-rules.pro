# El JavaScript del renderizador llama a estos métodos por su nombre (window.VisorAndroid.*):
# R8 no debe quitarlos ni renombrarlos.
-keepclassmembers class com.kbzonzito.markdownvisor.ViewerActivity$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Las pilas de errores en los logs, con número de línea.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
