# Keep rules for the release build (R8). Most libraries ship their own; these cover what R8
# can't see.

# Sign-in requests and responses are (de)serialized by Gson by field name.
-keep class hr.senea.quitsmoking.data.auth.dto.** { <fields>; <init>(...); }

# Keep line numbers in crash reports, without the source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
