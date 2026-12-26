# kotlinx.serialization, Ktor, Supabase, dan AdMob membawa aturan R8 sendiri.
-dontwarn org.slf4j.**

# AdMob membawa WorkManager 2.7 dan Room 2.2, yang aturannya tidak menyebut konstruktor. R8 terbaru lalu
# menghapusnya, padahal dipanggil lewat refleksi saat aplikasi dibuka: aplikasi rilis langsung crash.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
