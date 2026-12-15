package org.lsposed.lsprivilege.data

import io.github.nickji2019.kernelsymbolextractor.KernelExtractors
import io.github.nickji2019.kernelsymbolextractor.KernelResources
import io.github.nickji2019.kernelsymbolextractor.api.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Test-only prospective caller. It never updates the bundled catalog or writes a profile. */
internal class GhostLockKseCallerSimulator(
    private val analyzerCall: (AnalysisRequest, List<KernelResource>) -> ExtractionOutcome<CombinedFactReport> =
        { request, resources ->
            val textOffsets = resources.filterIsInstance<Arm64Image>()
                .associateWith { UInt64.fromBits(0) }
            KernelExtractors.analyzer().analyzePrepared(request, resources, textOffsets, emptyList())
        },
    private val profileLoader: (File) -> Map<*, *>,
    private val priv1BytesForValidation: (ByteArray) -> ByteArray = { it },
) {
    data class Input(val id: String, val image: File, val productionProfile: File,
        val expectedImageSha256: String, val includeInitializedCred: Boolean,
        val loggerSlotDelta: Long = 0x10L)
    data class Field(val path: String, val key: String, val state: String, val complete: Boolean,
        val candidateCount: Int, val value: Long?, val evidence: String)
    data class Result(val input: Input, val imageSha256: String, val conversionTerminal: String,
        val analyzerTerminal: String, val accepted: Boolean, val fields: List<Field>, val hocon: String?,
        val nativeDocumentSha256: String?, val nativeDocumentBytes: ByteArray?)

    private data class Requested(val path: String, val key: String, val query: FactQuery<out FactValue>)
    private val verification = VerificationPolicy.RequireIndependentFamilies(1)

    fun run(input: Input): Result {
        require(input.image.isFile) { "missing exact image ${input.image}" }
        val source = FileSource(input.image)
        try {
            val before = try {
                source.sha256()
            } catch (_: java.io.IOException) {
                return identityFailure(input, "UNREADABLE", "NOT_RUN")
            }
            if (before != input.expectedImageSha256) {
                return identityFailure(input, before, "NOT_RUN")
            }
            val result = extract(input, source, before)
            val after = try {
                source.sha256()
            } catch (_: java.io.IOException) {
                return identityFailure(input, "UNREADABLE", result.analyzerTerminal)
            }
            if (after != input.expectedImageSha256) {
                return identityFailure(input, after, result.analyzerTerminal)
            }
            return result.copy(imageSha256 = after)
        } finally {
            source.close()
        }
    }

    private fun extract(input: Input, source: FileSource, imageSha256: String): Result {
        val requests = requests(input.includeInitializedCred)
        val analysisRequest = AnalysisRequest(requests.map { it.query })
        val outcome = when (val preparation = KernelResources.prepare(KernelSource.androidBoot(source))) {
            is PreparationOutcome.Ready -> preparation.resources().use { owner ->
                analyzerCall(analysisRequest, owner.resources())
            }
            is PreparationOutcome.Rejected -> ExtractionOutcome.Rejected(preparation.stage(), preparation.failure())
            is PreparationOutcome.Failed -> ExtractionOutcome.Failed(preparation.stage(), preparation.failure())
            is PreparationOutcome.Cancelled -> ExtractionOutcome.Cancelled(preparation.reason())
            else -> error("Unknown preparation terminal: $preparation")
        }
        if (outcome !is ExtractionOutcome.Completed) {
            return Result(input, imageSha256, "BUILT_IN", outcome.javaClass.simpleName,
                false, emptyList(), null, null, null)
        }
        val report = outcome.report()
        val fields = requests.map { requested ->
            @Suppress("UNCHECKED_CAST")
            val query = requested.query as FactQuery<FactValue>
            val result = report.result(query)
            val only = result.candidates().singleOrNull()
            val value = if (result.usable() && only != null && only.policySatisfied()) number(only.value()) else null
            Field(requested.path, requested.key, result.state().name, result.complete(),
                result.candidates().size, value, result.attempts().joinToString { it.state().name })
        }.toMutableList()
        listOf("waiter_pi_tree" to listOf("pi_tree", "pi_tree_entry"),
            "waiter_tree" to listOf("tree", "tree_entry")).forEach { (rustName, aliases) ->
            val raw = aliases.map { alias -> fields.single { it.key == "rust.struct_fields.$rustName.$alias" } }
            val usable = raw.filter { it.state == FactState.VALUE.name && it.complete && it.candidateCount == 1 && it.value != null }
            val values = usable.mapNotNull { it.value }.distinct()
            val canonical = when {
                usable.size == 2 && values.size > 1 -> Field(
                    "rust.struct_fields.$rustName", "rust.struct_fields.$rustName", "CONFLICT", true, 2,
                    null, "alias conflict: ${raw.joinToString { "${it.key}=${it.state}/${it.complete}/${it.candidateCount}/${it.value}" }}")
                usable.isNotEmpty() -> usable.first().copy(
                    path = "rust.struct_fields.$rustName", key = "rust.struct_fields.$rustName",
                    evidence = (if (usable.size == 2) "agreeing complete aliases value=${usable.first().value}; "
                    else "selected unique complete alias ${usable.first().key}; ") +
                        raw.joinToString { "${it.key}=${it.state}/${it.complete}/${it.candidateCount}/${it.value}" })
                else -> Field("rust.struct_fields.$rustName", "rust.struct_fields.$rustName",
                    raw.first().state, raw.all { it.complete }, raw.sumOf { it.candidateCount }, null,
                    "no complete unique alias: ${raw.joinToString { "${it.key}=${it.state}/${it.complete}/${it.candidateCount}" }}")
            }
            fields += canonical
        }
        val loggers = fields.single { it.path == "rust.slide_loggers_base" }
        val loggersSlot = loggers.value?.let { runCatching { Math.addExact(it, input.loggerSlotDelta) }.getOrNull() }
        val loggerEvidence = when (input.loggerSlotDelta) {
            0x10L -> "KSE_TEXT_RELATIVE_loggers_plus_0x10; Rust unique(loggers)+0x10 then subtract text base"
            8L -> "KSE_TEXT_RELATIVE_loggers_plus_8; Sony PR578 profile and same-image PR721 extraction"
            else -> "KSE_TEXT_RELATIVE_loggers_plus_${input.loggerSlotDelta}; test caller policy"
        }
        fields += Field("rust.symbols.off_slide_loggers_0_1", "derived.rust.symbols.off_slide_loggers_0_1",
            if (loggersSlot == null) loggers.state else "VALUE", loggers.complete,
            if (loggersSlot == null) loggers.candidateCount else 1, loggersSlot,
            loggerEvidence)
        if (input.includeInitializedCred) {
            val size = fields.single { it.path == "btf.cred.size" }
            fields += Field("cred.copy_size", "derived.cred.copy_size", size.state, size.complete,
                size.candidateCount, size.value, "derived-from-btf-type-size")
        }
        if (input.includeInitializedCred) {
            val objectQuery = requests.single { it.path == "cred.initialized" }.query as FactQuery<FactValue.InitializedObjectValue>
            val objectResult = report.result(objectQuery)
            val objectValue = objectResult.candidates().singleOrNull()?.value() as? FactValue.InitializedObjectValue
            val derived = objectValue?.let { deriveCred(it.value()) }.orEmpty()
            listOf("caps_offset", "caps_count", "caps_value", "ref0_offset", "ref1_offset", "ref2_offset",
                "ref3_offset", "ref0_image", "ref1_image", "ref2_image", "ref3_image", "ref_count")
                .forEach { key ->
                    val value = derived[key]
                    fields += Field("cred.$key", "derived.cred.$key",
                        if (value == null) "UNAVAILABLE" else "VALUE", value != null,
                        if (value == null) 0 else 1, value, "initialized-object")
                }
        }
        val accepted = fields.none { it.state == "CONFLICT" } && fields.filterNot { it.path.startsWith("rust.") }.all {
            it.state == FactState.VALUE.name && it.complete && it.candidateCount == 1 &&
                (it.path == "cred.initialized" || it.value != null)
        }
        // TypeSize is an observed BTF fact. It is deliberately not projected
        // into cred.copy_size, which is a caller policy field on 6.x.
        val projected = fields.filter { !it.path.startsWith("rust.") && it.path != "cred.initialized" && it.path != "btf.cred.size" && it.value != null }
            .associate { it.path to it.value!! }
        val production = profileLoader(input.productionProfile)
        val appValues = flatten(production).toMutableMap().apply { putAll(projected) }
        val activeRoute = (production["route"] as? Map<*, *>)?.keys?.singleOrNull()?.toString()
        when (activeRoute) {
            "tcp_zerocopy" -> {
                appValues["route.tcp_zerocopy.compact_waiter"]?.let { appValues["compact_waiter"] = it }
            }
            "multicast_waiter" -> {
                listOf("waiter_off", "buffer_size", "task_offset", "lock_offset").forEach { key ->
                    appValues["route.multicast_waiter.$key"]?.let { appValues["mcast.$key"] = it }
                }
                appValues["route.multicast_waiter.compact_waiter"]?.let { appValues["compact_waiter"] = it }
            }
            "select_stack" -> {
                appValues["route.select_stack.waiter_shift"]?.let { appValues["pselect_waiter_shift"] = it }
                appValues["route.select_stack.compact_waiter"]?.let { appValues["compact_waiter"] = it }
            }
        }
        val candidateTree = nested(appValues)
        var hocon: String? = null
        var nativeSha: String? = null
        var nativeBytes: ByteArray? = null
        if (accepted) {
            try {
                val rendered = HoconSupport.render(candidateTree)
                val parsed = HoconSupport.parseValue(rendered)
                check(parsed is Map<*, *>) { "projected HOCON did not parse as an object" }
                val parsedMap = flatten(parsed)
                check(parsedMap.filterKeys { it in projected.keys } == projected)
                val routeMap = production["route"] as? Map<*, *> ?: error("production profile route missing")
                val route = routeMap.keys.single().toString()
                val fallbackMap = production["fallback"] as? Map<*, *>
                val fallback = fallbackMap?.get("to") as? String
                val profile = Profile.fromValueMap(
                    release = production["release"] as String,
                    route = org.lsposed.lsprivilege.data.route.RouteKind.fromToken(route),
                    fallbackTo = org.lsposed.lsprivilege.data.route.RouteKind.fromToken(fallback),
                    value = { appValues[it] },
                ) ?: error("existing Profile/native document path rejected candidate")
                val bytes = priv1BytesForValidation(profile.toBinary())
                check(Profile.fromBinary(bytes)?.toBinary()?.contentEquals(bytes) == true) {
                    "existing native-document parser did not round trip candidate"
                }
                hocon = rendered
                nativeSha = sha256(bytes)
                nativeBytes = bytes.copyOf()
            } catch (_: RuntimeException) {
                return Result(input, imageSha256, "PROFILE_VALIDATION_REJECTED", "Completed",
                    false, fields, null, null, null)
            }
        }
        return Result(input, imageSha256, "BUILT_IN", "Completed", accepted, fields, hocon, nativeSha, nativeBytes)
    }

    private fun identityFailure(input: Input, observedSha256: String, analyzerTerminal: String): Result =
        Result(input, observedSha256, "INPUT_IDENTITY_MISMATCH", analyzerTerminal,
            false, emptyList(), null, null, null)

    private fun requests(includeObject: Boolean): List<Requested> = buildList {
        val members = listOf("prio", "normal_prio", "sched_task_group", "pi_lock", "pi_waiters",
            "pi_top_task", "pi_blocked_on", "pid", "tgid", "atomic_flags", "real_cred", "cred",
            "comm", "tasks", "seccomp")
        members.forEach { member ->
            val path = "task_struct.$member"
            add(Requested(path, "member.$member", FactQuery.memberOffset("task_struct", listOf(member), verification)))
        }
        // The historical Rust JSON also emits the remaining struct-offset
        // facts below. Keep them as real KSE requests, keyed to the Rust JSON
        // field name, instead of treating the oracle rows as covered by the
        // smaller prospective profile projection above.
        val rustStructFields = listOf(
            "cred_uid" to ("cred" to "uid"),
            "cred_securebits" to ("cred" to "securebits"),
            "cred_caps" to ("cred" to "cap_inheritable"),
            "cred_security" to ("cred" to "security"),
            "seccomp_mode" to ("seccomp" to "mode"),
            "seccomp_filter_count" to ("seccomp" to "filter_count"),
            "seccomp_filter" to ("seccomp" to "filter"),
            "waiter_pi_tree" to ("rt_mutex_waiter" to "pi_tree"),
            "waiter_tree" to ("rt_mutex_waiter" to "tree"),
            "waiter_wake_state" to ("rt_mutex_waiter" to "wake_state"),
            "waiter_ww_ctx" to ("rt_mutex_waiter" to "ww_ctx"),
        )
        rustStructFields.forEach { (rustName, typeMember) ->
            if (rustName == "waiter_pi_tree" || rustName == "waiter_tree") {
                val aliases = if (rustName == "waiter_pi_tree") listOf("pi_tree", "pi_tree_entry") else listOf("tree", "tree_entry")
                aliases.forEach { alias ->
                    add(Requested("rust.struct_fields.$rustName.attempt.$alias", "rust.struct_fields.$rustName.$alias",
                        FactQuery.memberOffset(typeMember.first, listOf(alias), verification)))
                }
            } else {
                add(Requested("rust.struct_fields.$rustName", "rust.struct_fields.$rustName",
                    FactQuery.memberOffset(typeMember.first, listOf(typeMember.second), verification)))
            }
        }
        val rustTypeSizes = listOf("struct_page_size" to "page", "struct_mm_struct" to "mm_struct")
        rustTypeSizes.forEach { (rustName, typeName) ->
            add(Requested("rust.struct_fields.$rustName", "rust.struct_fields.$rustName",
                FactQuery.typeSize(typeName, verification)))
        }
        listOf(
            "struct_page_compound_head" to ("page" to "compound_head"),
            "struct_page_type" to ("page" to "page_type"),
            "struct_slab_cache" to ("slab" to "slab_cache"),
        ).forEach { (rustName, typeMember) ->
            add(Requested("rust.struct_fields.$rustName", "rust.struct_fields.$rustName",
                FactQuery.memberOffset(typeMember.first, listOf(typeMember.second), verification)))
        }
        if (includeObject) {
            add(Requested("route.multicast_waiter.task_offset", "route.task_offset", FactQuery.memberOffset(
                "rt_mutex_waiter", listOf("task"), verification)))
            add(Requested("route.multicast_waiter.lock_offset", "route.lock_offset", FactQuery.memberOffset(
                "rt_mutex_waiter", listOf("lock"), verification)))
        } else {
            add(Requested("rust.struct_fields.waiter_task", "rust.struct_fields.waiter_task", FactQuery.memberOffset(
                "rt_mutex_waiter", listOf("task"), verification)))
            add(Requested("rust.struct_fields.waiter_lock", "rust.struct_fields.waiter_lock", FactQuery.memberOffset(
                "rt_mutex_waiter", listOf("lock"), verification)))
        }
        add(Requested("btf.cred.size", "type.cred.size", FactQuery.typeSize("cred", verification)))
        if (includeObject) add(Requested("cred.initialized", "object.cred",
            FactQuery.initializedObject("init_cred", "cred", verification)))
        val symbols = linkedMapOf(
            "init_task" to "init_task", "init_cred" to "init_cred", "empty_zero_page" to "empty_zero_page",
            "root_task_group" to "root_task_group", "selinux_enforcing" to "selinux_state",
            "selinux_blob_sizes" to "selinux_blob_sizes", "security_hook_heads" to "security_hook_heads",
            "slide_nfulnl_logger" to "nfulnl_logger", "slide_boot_id" to "sysctl_bootid",
            "rust.slide_loggers_base" to "loggers",
        )
        symbols.forEach { (path, symbol) ->
            val outputPath = if (path.startsWith("rust.")) path else "offset.$path"
            add(Requested(outputPath, "symbol.$path", FactQuery.symbol(
                symbol, AddressSpace.TEXT_RELATIVE, verification)))
        }
        add(Requested("rust.kimage_text_base", "symbol._text.static_virtual", FactQuery.symbol(
            "_text", AddressSpace.STATIC_VIRTUAL, verification)))
    }

    private fun deriveCred(cred: InitializedValue.StructValue): Map<String, Long> = runCatching {
        fun member(name: String): MemberResult = cred.members().single { it.layout().name() == name }
        fun read(name: String): InitializedValue = (member(name).read() as MemberResult.Value).value()
        val caps = listOf("cap_inheritable", "cap_permitted", "cap_effective", "cap_bset", "cap_ambient")
            .map { member(it) }
        val values = caps.map { bits((it.read() as MemberResult.Value).value()) }
        val firstNonZero = values.indexOfFirst { it != 0L }
        check(firstNonZero >= 0)
        val capValue = values[firstNonZero]
        val repeated = values.drop(firstNonZero).takeWhile { it == capValue }
        val refs = listOf("user", "user_ns", "ucounts", "group_info").map { member(it) }
        buildMap {
            put("caps_offset", caps[firstNonZero].layout().byteOffset().toBits())
            put("caps_count", repeated.size.toLong())
            put("caps_value", capValue)
            refs.forEachIndexed { index, ref ->
                put("ref${index}_offset", ref.layout().byteOffset().toBits())
                put("ref${index}_image", bits((ref.read() as MemberResult.Value).value()))
            }
            put("ref_count", refs.size.toLong())
        }
    }.getOrDefault(emptyMap())

    private fun bits(value: InitializedValue): Long = when (value) {
        is InitializedValue.PointerValue -> value.bits().toBits()
        is InitializedValue.IntegerValue -> value.bits().toBits()
        is InitializedValue.StructValue -> {
            val array = ((value.members().single().read() as MemberResult.Value).value() as InitializedValue.ArrayValue)
            require(array.elements().size == 2)
            array.elements().foldIndexed(0L) { index, acc, item ->
                acc or ((item as InitializedValue.IntegerValue).bits().toBits() shl (index * 32))
            }
        }
        else -> error("unusable initialized value")
    }

    private fun number(value: FactValue): Long? = when (value) {
        is FactValue.OffsetValue -> value.value().toBits()
        is FactValue.AddressValue -> value.value().toBits()
        is FactValue.SignedValue -> value.value()
        is FactValue.UnsignedValue -> value.value().toBits()
        else -> null
    }

    private fun nested(flat: Map<String, Long>): Map<String, Any?> {
        val root = linkedMapOf<String, Any?>()
        for ((path, value) in flat) {
            val parts = path.split('.')
            var target: MutableMap<String, Any?> = root
            for (part in parts.dropLast(1)) {
                @Suppress("UNCHECKED_CAST")
                target = target.getOrPut(part) { linkedMapOf<String, Any?>() } as MutableMap<String, Any?>
            }
            target[parts.last()] = value
        }
        return root
    }

    private fun flatten(map: Map<*, *>, prefix: String = ""): Map<String, Long> = buildMap {
        for ((key, value) in map) {
            val path = if (prefix.isEmpty()) key.toString() else "$prefix.$key"
            when (value) {
                is Map<*, *> -> putAll(flatten(value, path))
                is Number -> put(path, value.toLong())
            }
        }
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    private class FileSource(file: File) : ArtifactSource, AutoCloseable {
        private val input = RandomAccessFile(file, "r")
        private val fixedSize = input.length()
        @Volatile private var closed = false

        override fun openRead(): ArtifactSource.ReadLease {
            if (closed) throw java.io.IOException("source is closed")
            return object : ArtifactSource.ReadLease {
                @Volatile private var leaseClosed = false

                override fun size(): Long = fixedSize
                override fun readFully(offset: Long, length: Int): ByteChunk {
                    require(offset >= 0 && length in 1..ByteChunk.MAX_BYTES && offset <= fixedSize - length)
                    if (leaseClosed) throw java.io.IOException("read lease is closed")
                    val bytes = ByteArray(length)
                    readAt(offset, ByteBuffer.wrap(bytes))
                    return ByteChunk.copyOf(ByteBuffer.wrap(bytes).asReadOnlyBuffer())
                }

                override fun close() {
                    leaseClosed = true
                }
            }
        }

        fun sha256(): String {
            synchronized(input) {
                if (closed) throw java.io.IOException("source is closed")
                val currentSize = input.length()
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteBuffer.allocate(64 * 1024)
                var offset = 0L
                while (offset < currentSize) {
                    val length = minOf(buffer.capacity().toLong(), currentSize - offset).toInt()
                    buffer.clear()
                    buffer.limit(length)
                    readAt(offset, buffer)
                    digest.update(buffer.array(), 0, length)
                    offset += length
                }
                if (input.length() != currentSize) {
                    throw java.io.IOException("image size changed during streaming SHA-256")
                }
                return digest.digest().joinToString("") { "%02x".format(it) }
            }
        }

        private fun readAt(offset: Long, destination: ByteBuffer) {
            synchronized(input) {
                if (closed) throw java.io.IOException("source is closed")
                var position = offset
                while (destination.hasRemaining()) {
                    val count = input.channel.read(destination, position)
                    if (count < 0) throw java.io.EOFException("image changed or shortened during positional read")
                    if (count == 0) continue
                    position += count
                }
            }
        }

        override fun close() {
            synchronized(input) {
                if (!closed) {
                    closed = true
                    input.close()
                }
            }
        }
    }
}
