# El motor de IA busca sus clases por el nombre, y Room, que llega con él, también.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class * extends androidx.room.RoomDatabase { <init>(); }
