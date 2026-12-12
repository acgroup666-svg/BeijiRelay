# Workers are instantiated reflectively by WorkManager (consumer rules already cover this, kept for safety)
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
