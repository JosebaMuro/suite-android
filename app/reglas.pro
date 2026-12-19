# El código es público: los nombres se dejan como están para entender los errores.
-dontobfuscate
# Cada aplicación busca por su nombre lo que solo tiene ella.
-keep class app.suite.Propio { *; }
# JavaMail y el motor de IA buscan clases por su nombre.
-keep class com.sun.mail.** { *; }
-keep class javax.mail.** { *; }
-keep class com.sun.activation.** { *; }
-keep class javax.activation.** { *; }
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn java.awt.**
-dontwarn java.beans.**
-dontwarn javax.security.**
-dontwarn org.yaml.snakeyaml.**
# Room, que llega con LiteRT, crea sus clases por el nombre.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
