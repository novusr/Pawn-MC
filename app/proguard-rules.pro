# PawnMC ProGuard Rules

# Keep all JNI native methods in Runner
# `Runner` lives under `apps_data.data_compiler`; the name is plain, so this rule is
# the literal JVM package of the class.
-keep class com.rvdjv.pawnmc.apps_data.data_compiler.Runner {
    private native <methods>;
}

# Keep Activities (referenced in AndroidManifest.xml)
# `interface` is a Kotlin keyword and a hyphen is not a legal package identifier, so
# the package is `user_interface`.
-keep class com.rvdjv.pawnmc.user_interface.main.MainActivity
-keep class com.rvdjv.pawnmc.user_interface.settings.SettingsActivity

# Loaded by generated Kotlin file-class name from PocketSampGateway.
-keep class com.pocketsamp.server.PocketSampRuntimeMarkerKt { *; }

# Keep CompilerConfig enums (used for SharedPreferences serialization)
-keep class com.rvdjv.pawnmc.apps_data.data_config.CompilerConfig$CompilerVersion { *; }
-keep class com.rvdjv.pawnmc.apps_data.data_config.CompilerConfig$DebugLevel { *; }

# Material Icons Extended generates one ImageVector getter per icon. Do not add
# package-wide keep rules: unreachable generated getters must remain shrinkable.

# MariaDB JDBC is loaded by name (Class.forName) and self-registers with
# DriverManager from its static initialiser. R8 would strip or rename the whole
# driver otherwise, leaving the Database Developer Portal dead in a release build.
-keep class org.mariadb.jdbc.Driver { *; }

# The driver resolves codecs, plugins and authentication handlers by class name at
# runtime, so those names must stay stable. Only names are kept: bodies, fields and
# other members remain shrinkable and the unused ones disappear.
-keepnames class org.mariadb.jdbc.**

# MariaDB JDBC (pocketsamp) references platform APIs Android does not ship. They are
# only reached by features this app never uses: JMX pool monitoring, LDAP hostname
# verification, GSSAPI/Kerberos and AWS IAM authentication, XA transactions. Suppress
# the absence instead of pulling those libraries in, which would be far larger than
# the driver itself.
#
# The driver's own POM marks these as optional/provided (slf4j-api, bcpkix, waffle,
# JNA, AWS SDK), so they are only referenced by authentication mechanisms this app
# never selects: the local root connection uses the standard mysql_native_password
# flow. They are also Windows-only (JNA SSPI / Waffle) or desktop-only (BouncyCastle
# Ed25519 for Parsec, slf4j binding).
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.sql.SQLType
-dontwarn javax.management.**
-dontwarn javax.naming.**
-dontwarn javax.security.auth.login.**
-dontwarn javax.sql.XAConnection
-dontwarn org.ietf.jgss.**
-dontwarn software.amazon.awssdk.**

# Optional driver dependencies referenced by classes the driver loads lazily; none
# are on the classpath for Android, and the features they back are never used.
-dontwarn org.slf4j.**
-dontwarn org.bouncycastle.**
-dontwarn com.sun.jna.**
-dontwarn waffle.**

# Preserve line numbers for crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile