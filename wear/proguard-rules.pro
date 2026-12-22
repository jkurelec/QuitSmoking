# Keep rules for the watch's release build (R8). The libraries ship their own; nothing extra is
# needed so far.

# Keep line numbers in crash reports, without the source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
