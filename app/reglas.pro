# El código es público: los nombres se dejan como están para entender los errores.
-dontobfuscate
# Cada aplicación busca por su nombre lo que solo tiene ella.
-keep class app.suite.Propio { *; }
-dontwarn java.awt.**
-dontwarn java.beans.**
-dontwarn javax.security.**
-dontwarn org.yaml.snakeyaml.**
