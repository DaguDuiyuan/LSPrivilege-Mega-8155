package org.lsposed.lsprivilege.data.runhost.wire

import android.system.Os
import android.system.OsConstants
import android.system.StructStat
import java.io.FileDescriptor
import java.io.FileInputStream
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** Robolectric's host fstat omits Unix type bits; physical device tests retain the kernel check. */
@Implements(value = Os::class, callNativeMethodsByDefault = true)
internal class RegularFileFstatShadow {
    companion object {
        @JvmStatic
        @Implementation
        fun fstat(descriptor: FileDescriptor): StructStat {
            val stat = Shadow.directlyOn<StructStat, Os>(
                Os::class.java,
                "fstat",
                ClassParameter.from(FileDescriptor::class.java, descriptor),
            )
            var mode = stat.st_mode
            var size = stat.st_size
            if (mode and OsConstants.S_IFMT == 0) {
                runCatching { FileInputStream(descriptor).channel.size() }
                    .onSuccess { regularSize ->
                        mode = mode or OsConstants.S_IFREG
                        size = regularSize
                    }
            }
            return StructStat(
                stat.st_dev,
                stat.st_ino,
                mode,
                stat.st_nlink,
                stat.st_uid,
                stat.st_gid,
                stat.st_rdev,
                size,
                stat.st_atim,
                stat.st_mtim,
                stat.st_ctim,
                stat.st_blksize,
                stat.st_blocks,
            )
        }
    }
}
