package com.ghostlock.app.data.plugin

import android.content.res.AssetManager
import com.ghostlock.plugin.core.BuiltinPluginIndexRecord
import com.ghostlock.plugin.core.PluginCatalogProvenance
import com.ghostlock.plugin.core.PluginCatalogProvenanceKind
import com.ghostlock.plugin.core.PluginCatalogRecord
import com.ghostlock.plugin.core.PluginCatalogSnapshot
import com.ghostlock.plugin.core.PluginMetadataCodec
import java.io.InputStream
import java.io.FileNotFoundException
import java.security.MessageDigest

/** Asset access seam; APK assets and tests both enter the same verifier/store path. */
internal fun interface BuiltinPluginAssets {
    fun open(path: String): InputStream
}

internal class AndroidBuiltinPluginAssets(
    private val assets: AssetManager,
) : BuiltinPluginAssets {
    override fun open(path: String): InputStream = assets.open(path, AssetManager.ACCESS_STREAMING)
}

/** Result retained only for bootstrap composition; the catalog snapshot remains membership authority. */
internal data class BuiltinPluginSeedResult(
    val snapshot: PluginCatalogSnapshot,
    val defaultBackendKey: String?,
    val indexSha256: String,
)

/** Installs and activates required APK seeds through the same verified object catalog. */
internal class BuiltinPluginSeeder(
    private val assets: BuiltinPluginAssets,
    private val store: AndroidPluginCatalogStore,
    private val apkVersionCode: Long,
) {
    init {
        require(apkVersionCode > 0) { "APK versionCode must be positive" }
    }

    fun reconcile(): BuiltinPluginSeedResult = store.transaction {
        val rawIndex = try {
            assets.open(BUILTIN_INDEX_PATH).use(InputStream::readBytes)
        } catch (_: FileNotFoundException) {
            val current = store.readVerifiedSnapshot()
            val remainingRecords = current.activeRecords.filter {
                it.provenance.kind != PluginCatalogProvenanceKind.BUILTIN_SEED
            }
            val next = if (remainingRecords.size == current.activeRecords.size) {
                current
            } else {
                current.copy(
                    revision = current.revision + 1,
                    activeRecords = remainingRecords,
                )
            }
            if (next != current) store.commit(next)
            val published = store.readVerifiedSnapshot()
            store.deleteUnreferencedObjects(published)
            return@transaction BuiltinPluginSeedResult(
                snapshot = published,
                defaultBackendKey = null,
                indexSha256 = sha256(ByteArray(0)),
            )
        }
        val indexSha256 = sha256(rawIndex)
        val index = PluginMetadataCodec.decodeBuiltinIndex(rawIndex.decodeToString())
        val current = store.readVerifiedSnapshot()
        var next = current
        index.records.forEach { indexRecord ->
            val installed = assets.open(indexRecord.assetPath).use { source ->
                store.installObject(source)
            }
            requireMatchesIndex(installed, indexRecord)
            val candidate = PluginCatalogRecord(
                manifest = installed.verified.manifest,
                provenance = PluginCatalogProvenance(
                    kind = PluginCatalogProvenanceKind.BUILTIN_SEED,
                    apkVersionCode = apkVersionCode,
                    indexSha256 = indexSha256,
                ),
                enabled = true,
                removable = false,
            )
            next = next.activate(candidate)
        }
        index.defaultBackendKey?.let { defaultBackendKey ->
            require(
                next.activeRecords.flatMap { it.manifest.components }
                    .count { it.backendKey == defaultBackendKey } == 1,
            ) { "builtin defaultBackendKey does not identify exactly one active component" }
        }

        if (next != current) store.commit(next)
        val published = store.readVerifiedSnapshot()
        store.deleteUnreferencedObjects(published)
        BuiltinPluginSeedResult(
            snapshot = published,
            defaultBackendKey = index.defaultBackendKey,
            indexSha256 = indexSha256,
        )
    }

    private fun requireMatchesIndex(
        installed: StoredPluginObject,
        indexRecord: BuiltinPluginIndexRecord,
    ) {
        val manifest = installed.verified.manifest
        require(manifest.publisherId == indexRecord.publisherId) {
            "builtin manifest publisherId differs from index"
        }
        require(manifest.packageId == indexRecord.packageId) {
            "builtin manifest packageId differs from index"
        }
        require(manifest.versionCode == indexRecord.versionCode) {
            "builtin manifest versionCode differs from index"
        }
        require(manifest.variant == indexRecord.variant) {
            "builtin manifest variant differs from index"
        }
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString(separator = "") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }

    private companion object {
        const val BUILTIN_INDEX_PATH = "ghostlock-plugins/builtin-index.json"
    }
}
