# Rules of R8 for the release build. It removes unused code and renames the rest.

# Saved data is found by the names of its fields: Firestore documents, the workout that waits on the phone,
# the rest timer and the exported file. SavedNamesTest checks that no saved class is missing here.
-keep class com.liftlogic.app.core.model.** { *; }
-keep class com.liftlogic.app.core.export.DataReport { *; }
-keep class com.liftlogic.app.core.engine.NextWorkout { *; }
-keep class com.liftlogic.app.core.engine.RestClock { *; }
-keep class com.liftlogic.app.core.nutrition.NutritionDay { *; }
-keep class com.liftlogic.app.core.readiness.CheckIn { *; }
-keep class com.liftlogic.app.data.DayLog { *; }
-keep class com.liftlogic.app.data.Group { *; }
-keep class com.liftlogic.app.data.GroupMember { *; }
-keep class com.liftlogic.app.data.PlanRevision { *; }

# Firestore and Gson read what is inside a List or a Map from the generic signature.
-keepattributes Signature,RuntimeVisibleAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod

# WorkManager makes its database by name. The rule inside the library keeps the class but not its
# constructor, and since Android Gradle plugin 9 that means a crash at the first start.
-keep class * extends androidx.room.RoomDatabase { void <init>(); }

# A crash report then has line numbers, and mapping.txt turns the names back.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
