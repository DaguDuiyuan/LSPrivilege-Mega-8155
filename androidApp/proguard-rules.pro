# Shizuku resolves the shell-UID RunHost component and generated typed AIDL boundary at runtime.
-keep class org.lsposed.lsprivilege.runhost.shizukushell.ShizukuShellRunHostService { *; }
-keep interface org.lsposed.lsprivilege.run.IRunHost { *; }
-keep class org.lsposed.lsprivilege.run.IRunHost$Stub { *; }
-keep class org.lsposed.lsprivilege.run.IRunHost$Stub$Proxy { *; }

# commons-compress references optional Zstd classes; the app does not use zstd.
-dontwarn com.github.luben.zstd.**

# Log4j Core includes optional desktop management, JNDI, script-engine, and OSGi integrations.
# Android does not provide these APIs, and the Host product chain does not configure those integrations.
-dontwarn java.lang.management.**
-dontwarn javax.management.**
-dontwarn javax.naming.**
-dontwarn javax.script.**
-dontwarn org.osgi.**
