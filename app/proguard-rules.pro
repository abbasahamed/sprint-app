# Sprint ProGuard / R8 Rules

# Room Database & Architecture Components
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Dao interface * { *; }
-keep @androidx.room.Entity class * { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Data models and entities serialized to JSON or stored in Room
-keep class com.sprint.health.data.local.entity.** { *; }
-keep class com.sprint.health.data.sync.SyncModels** { *; }
-keep class com.sprint.health.data.sync.** { *; }
-keep class com.sprint.health.data.auth.AuthModels** { *; }
-keep class com.sprint.health.data.auth.** { *; }
-keep class com.sprint.health.data.model.** { *; }
-keep class com.sprint.health.data.workout.** { *; }

# Jetpack Compose runtime keep rules
-keep class androidx.compose.runtime.** { *; }

# Health Connect
-keep class androidx.health.connect.client.** { *; }
-dontwarn androidx.health.connect.client.**

# WorkManager workers instantiated via reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
