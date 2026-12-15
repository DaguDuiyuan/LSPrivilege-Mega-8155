package org.lsposed.lsprivilege.data

import android.app.Application
import io.github.nickji2019.kernelsymbolextractor.KernelExtractors
import io.github.nickji2019.kernelsymbolextractor.android.AndroidKernelExtractors
import io.github.nickji2019.kernelsymbolextractor.api.*
import io.github.nickji2019.kernelsymbolextractor.api.id.StableCode
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GhostLockKseCallerSimulatorTest {
    private data class ForcedRouteExpectation(
        val fields: Map<String, Pair<String, Any?>>,
        val fileName: String,
    )

    private val context: Application = RuntimeEnvironment.getApplication()
    private val root = File(System.getProperty("user.dir")).parentFile
        ?: error("test working directory has no project parent")
    private val fixtures = File(System.getenv("GHOSTLOCK_CALLER_PARITY_FIXTURES")
        ?: "/Users/nickji/Downloads/ghostlock-kse-caller-parity-fixtures")
    private val a301 = GhostLockKseCallerSimulator.Input(
        "A301SO", File("/Users/nickji/Downloads/A301SO_SoftBank_JP_67.2.A.3.178/img/boot.img"),
        File(root, "app/src/main/assets/kernel_profiles/5.15.189-android13-8-00016-g51bba4309aac-ab14546557.conf"),
        expectedImageSha256 = "5f250c28ecee017fb956180a93a1fc6a22dedb6ecaaad7a6c0f513d3dc202027",
        includeInitializedCred = true,
    )
    private val issue798 = GhostLockKseCallerSimulator.Input(
        "issue-798", File(fixtures, "issue-798/boot.img"),
        File(root, "app/src/main/assets/kernel_profiles/6.1.138-android14-11-g2ecae636cf9b-ab14676408.conf"),
        expectedImageSha256 = "754a0703491e2a58417db60d8d96d00f4d90305a13cbef66d37d73c886c4af52",
        includeInitializedCred = false,
    )
    private val mondrian = GhostLockKseCallerSimulator.Input(
        "Mondrian 5.10.252", File(fixtures, "mondrian-5.10.252/boot_b.img"),
        // Used only to satisfy the simulator's loader path. No 5.10.252 exact
        // profile exists in this checkout; this is not an active-profile test.
        File(root, "app/src/main/assets/kernel_profiles/5.10.236-android12-9-00014-gb97c62c4e7d1-ab13436420.conf"),
        expectedImageSha256 = "9448f9d78460a07a2be3abb71786c75178c2c78a7fb394e3beb8d91fe26a1713",
        includeInitializedCred = false,
    )
    private val houji = GhostLockKseCallerSimulator.Input(
        "Houji OS 3.0.6.0-WNCMIXM", File(fixtures, "houji-os3.0.6.0-WNCMIXM/boot.img"),
        File(root, "app/src/main/assets/kernel_profiles/6.1.118-android14-11-gca0ef6d17716-ab13624819.conf"),
        expectedImageSha256 = "ede90c1b2335ea78b9e046a65464d7d5f86364749e6c8c9c80409ee56c16b961",
        includeInitializedCred = false,
    )
    private val xiaomi15 = GhostLockKseCallerSimulator.Input(
        "Xiaomi 15 Dada OS 3.0.307.0-WOCCNXM",
        File(fixtures, "dada-os3.0.307.0-WOCCNXM/boot.img"),
        File(root, "app/src/main/assets/kernel_profiles/6.6.118-android15-8-gc44b714366cc-abogki519650608-4k.conf"),
        expectedImageSha256 = "ab2d0d00da11e2796a912699f9d83e231b51800e7888d97e01e179bba8eee9bd",
        includeInitializedCred = false,
    )
    private val muyu = GhostLockKseCallerSimulator.Input(
        "Xiaomi Pad 7 Pro OS 3.0.302.0-WOYCNXM",
        File(fixtures, "muyu-os3.0.302.0-WOYCNXM/boot.img"),
        File(root, "app/src/main/assets/kernel_profiles/6.1.138-android14-11-g7b9e94e37cfa-mi.conf"),
        expectedImageSha256 = "d29ebf6a8cc851895238893200d578f439641db2dce7e9d69cb8d8bde56035c6",
        includeInitializedCred = false,
    )
    private val sonyXperia5Iv = GhostLockKseCallerSimulator.Input(
        "Sony Xperia 5 IV SO-54C 64.2.C.2.268",
        File(fixtures, "sony-so54c-64.2.C.2.268/boot_X-FLASH-ALL-C220.img"),
        File(root, "app/src/main/assets/kernel_profiles/5.10.236-android12-9-00014-gb97c62c4e7d1-ab13436420.conf"),
        expectedImageSha256 = "18003a5b5a371c7fdeab3a578f7240149139a62461cdd83f264894d2330d57d1",
        includeInitializedCred = false,
        loggerSlotDelta = 8L,
    )

    @Test fun stagedArtifactsHaveOneExpectedIdentity() {
        val identities = listOf(
            identity(KernelExtractors::class.java.classLoader,
                "META-INF/kernel-symbol-extractor/kernel-symbol-extractor/build-identity.json"),
            identity(AndroidKernelExtractors::class.java.classLoader,
                "META-INF/kernel-symbol-extractor/kernel-symbol-extractor-android/build-identity.json"),
        )
        assertEquals(2, identities.size)
        identities.forEach { item ->
            assertEquals("io.github.nickji2019", item["groupId"])
            assertEquals("0.1.0-SNAPSHOT", item["version"])
            assertEquals("LOCAL", item["distributionKind"])
            assertEquals("b5b0c31a8404d8d6f8dfdeccff11547df51b41d9", item["sourceCommit"])
            assertEquals("DIRTY", item["sourceTreeState"])
            val modules = (item["modules"] as List<*>).map { it as Map<*, *> }
                .associate { it["artifactId"].toString() to it["version"].toString() }
            assertEquals(
                mapOf(
                    "kernel-symbol-extractor" to "0.1.0-SNAPSHOT",
                    "kernel-symbol-extractor-android" to "0.1.0-SNAPSHOT",
                ), modules,
            )
        }
        assertEquals(1, identities.distinct().size)
    }

    @Test fun fakeFailedAnalyzerOutcomeIsRejectedByTheSameCaller() {
        val fake = GhostLockKseCallerSimulator(
            analyzerCall = { _, _ ->
                ExtractionOutcome.Failed(
                    FailureStage.RECONCILIATION,
                    ExtractionFailure(StableCode("analysis.failed"), StableCode("fixture.injected_failure")),
                )
            },
            profileLoader = ::loadProductionProfile,
        )
        val result = fake.run(issue798)
        assertEquals("BUILT_IN", result.conversionTerminal)
        assertEquals("Failed", result.analyzerTerminal)
        assertFalse(result.accepted)
        assertNull(result.hocon)
        assertNull(result.nativeDocumentSha256)
        println("FAKE terminal=${result.analyzerTerminal}; accepted=${result.accepted}; HOCON=${result.hocon}; native=${result.nativeDocumentSha256}")
    }

    @Test fun cancelledAnalyzerOutcomeIsRejectedWithoutProfilePublication() {
        val fake = GhostLockKseCallerSimulator(
            analyzerCall = { _, _ -> ExtractionOutcome.Cancelled(CancellationReason.CALLER_REQUEST) },
            profileLoader = ::loadProductionProfile,
        )
        val result = fake.run(issue798)
        assertEquals("Cancelled", result.analyzerTerminal)
        assertFalse(result.accepted)
        assertTrue(result.fields.isEmpty())
        assertNull(result.hocon)
        assertNull(result.nativeDocumentSha256)
    }

    @Test fun imageMutationDuringAnalysisInvalidatesCandidateAndDocuments() {
        val original = issue798.image
        val changed = File.createTempFile("kse-caller-mutated-", ".img")
        try {
            original.copyTo(changed, overwrite = true)
            val input = issue798.copy(image = changed)
            val fake = GhostLockKseCallerSimulator(
                analyzerCall = { _, _ ->
                    changed.outputStream().use { it.write(byteArrayOf(0x7f)) }
                    ExtractionOutcome.Cancelled(CancellationReason.CALLER_REQUEST)
                },
                profileLoader = ::loadProductionProfile,
            )
            val result = fake.run(input)
            assertEquals("INPUT_IDENTITY_MISMATCH", result.conversionTerminal)
            assertEquals("Cancelled", result.analyzerTerminal)
            assertFalse(result.accepted)
            assertTrue(result.fields.isEmpty())
            assertNull(result.hocon)
            assertNull(result.nativeDocumentSha256)
        } finally {
            changed.delete()
        }
    }

    @Test fun validatedSyntheticConflictAndIncompleteReportsRejectCandidate() {
        val queryPath = "task_struct.prio"
        for (state in listOf(FactState.CONFLICT, FactState.VALUE)) {
            val fake = GhostLockKseCallerSimulator(
                analyzerCall = { request, _ -> syntheticOutcome(request, queryPath, state) },
                profileLoader = ::loadProductionProfile,
            )
            val result = fake.run(issue798)
            val probe = result.fields.single { it.path == queryPath }
            assertEquals(state.name, probe.state)
            assertEquals(if (state == FactState.CONFLICT) 2 else 1, probe.candidateCount)
            if (state == FactState.VALUE) assertFalse("synthetic VALUE is intentionally incomplete", probe.complete)
            assertNull(probe.value)
            assertFalse(result.accepted)
            assertNull(result.hocon)
            assertNull(result.nativeDocumentSha256)
        }
    }

    @Test fun completeReportRejectsInvalidRouteAndPreservesOptionalRouteFieldAbsence() {
        val invalidRouteLoader: (File) -> Map<*, *> = { file ->
                val base = loadProductionProfile(file)
                val route = mapOf("not_a_route" to (base["route"] as Map<*, *>).values.single())
                base.toMutableMap().apply { put("route", route) }
            }
        val omittedOptionalRouteFieldLoader: (File) -> Map<*, *> = { file ->
                val base = loadProductionProfile(file)
                val rawRoute = (base["route"] as Map<*, *>).entries.single()
                val config = (rawRoute.value as Map<*, *>).toMutableMap().apply { remove("compact_waiter") }
                base.toMutableMap().apply { put("route", mapOf(rawRoute.key to config)) }
        }
        val invalidRoute = GhostLockKseCallerSimulator(
            analyzerCall = { request, _ -> syntheticOutcome(request, null, null) },
            profileLoader = invalidRouteLoader,
        ).run(issue798)
        assertEquals("PROFILE_VALIDATION_REJECTED", invalidRoute.conversionTerminal)
        assertFalse(invalidRoute.accepted)
        assertNull(invalidRoute.hocon)
        assertNull(invalidRoute.nativeDocumentSha256)

        val omittedOptionalField = GhostLockKseCallerSimulator(
            analyzerCall = { request, _ -> syntheticOutcome(request, null, null) },
            profileLoader = omittedOptionalRouteFieldLoader,
        ).run(issue798)
        assertTrue("TCP compact_waiter is optional in the active route map", omittedOptionalField.accepted)
        assertNotNull(omittedOptionalField.hocon)
        assertNotNull(omittedOptionalField.nativeDocumentSha256)
    }

    @Test fun hoconToPriv1MismatchRejectsOtherwiseCompleteCandidate() {
        val fake = GhostLockKseCallerSimulator(
            analyzerCall = { request, _ -> syntheticOutcome(request, null, null) },
            profileLoader = ::loadProductionProfile,
            priv1BytesForValidation = { bytes -> bytes.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() } },
        )
        val result = fake.run(issue798)
        assertEquals("PROFILE_VALIDATION_REJECTED", result.conversionTerminal)
        assertFalse(result.accepted)
        assertNull(result.hocon)
        assertNull(result.nativeDocumentSha256)
    }

    @Test fun frozenImageIdentityMismatchStopsBeforeAnyKseCall() {
        var analyzerCalls = 0
        val simulator = GhostLockKseCallerSimulator(
            analyzerCall = { _, _ ->
                analyzerCalls++
                error("KSE analyzer must not run for an image identity mismatch")
            },
            profileLoader = ::loadProductionProfile,
        )
        val result = simulator.run(issue798.copy(expectedImageSha256 = "0".repeat(64)))
        assertEquals("INPUT_IDENTITY_MISMATCH", result.conversionTerminal)
        assertEquals(issue798.expectedImageSha256, result.imageSha256)
        assertFalse(result.accepted)
        assertTrue(result.fields.isEmpty())
        assertNull(result.hocon)
        assertNull(result.nativeDocumentSha256)
        assertEquals(0, analyzerCalls)
    }

    @Test fun realImagesUseTheSameCallerAndCompareEachFieldToItsOwnSources() {
        val simulator = GhostLockKseCallerSimulator(profileLoader = ::loadProductionProfile)
        for (input in listOf(a301, issue798)) {
            val result = simulator.run(input)
            val rustJson = parse(File(fixtures, "caller-parity-oracle/${if (input == a301) "a301" else "issue798"}-json.stdout"))
            val rustConf = parse(File(fixtures, "caller-parity-oracle/${if (input == a301) "a301" else "issue798"}-conf.stdout"))
            val production = loadProductionProfile(input.productionProfile)
            val profile = flatten(production)
            val baselineTaskMembers = if (input == a301) setOf("prio", "normal_prio", "sched_task_group", "pi_lock",
                "pi_waiters", "pi_top_task", "pi_blocked_on", "pid", "tgid", "atomic_flags", "real_cred",
                "cred", "comm", "tasks", "seccomp") else setOf("prio", "normal_prio", "real_cred", "cred", "pid", "tgid")
            val queryCount = result.fields.count { field ->
                (field.path.startsWith("task_struct.") && field.path.substringAfter("task_struct.") in baselineTaskMembers) || ((field.path in setOf("offset.init_task", "offset.init_cred",
                    "offset.empty_zero_page", "offset.root_task_group", "offset.selinux_enforcing",
                    "offset.selinux_blob_sizes", "offset.security_hook_heads", "offset.slide_nfulnl_logger",
                    "offset.slide_boot_id") && input == a301) ||
                    (field.path in setOf("offset.init_task", "offset.init_cred") && input == issue798)) ||
                    field.path == "btf.cred.size" || field.path == "cred.initialized" ||
                    field.path.startsWith("route.multicast_waiter.")
            }
            assertEquals(if (input == a301) 28 else 9, queryCount)
            val scalarFacts = result.fields.filter { field ->
                (field.path.startsWith("task_struct.") && field.path.substringAfter("task_struct.") in baselineTaskMembers) ||
                    field.path.startsWith("route.multicast_waiter.") ||
                    ((field.path in setOf("offset.init_task", "offset.init_cred", "offset.empty_zero_page",
                        "offset.root_task_group", "offset.selinux_enforcing", "offset.selinux_blob_sizes",
                        "offset.security_hook_heads", "offset.slide_nfulnl_logger", "offset.slide_boot_id") && input == a301) ||
                        (field.path in setOf("offset.init_task", "offset.init_cred") && input == issue798)) ||
                    field.path == "btf.cred.size"
            }
            val usableScalarFacts = scalarFacts.count {
                it.state == "VALUE" && it.complete && it.candidateCount == 1 && it.value != null
            }
            if (input == a301) assertEquals(27, usableScalarFacts)
            else assertEquals("#798 recovered both exact-image Rust symbol facts", 9, usableScalarFacts)
            val structOracleRows = result.fields.filter { field ->
                field.path.startsWith("task_struct.") ||
                    (field.path.startsWith("rust.struct_fields.") && ".attempt." !in field.path) ||
                    field.path.startsWith("route.multicast_waiter.")
            }
            val structMatched = structOracleRows.count { field ->
                val expected = rustValue(rustJson, rustConf, field.path)
                expected != null && expected == field.value
            }
            val structMissing = structOracleRows.count { field ->
                rustValue(rustJson, rustConf, field.path) != null && field.value == null
            }
            val structUnavailable = structOracleRows.count { field -> rustValue(rustJson, rustConf, field.path) == null }
            val symbolOracleRows = result.fields.filter { field ->
                field.path.startsWith("offset.") && field.path != "offset.empty_zero_page"
            }
            val symbolMatched = symbolOracleRows.count { field ->
                val expected = rustValue(rustJson, rustConf, field.path)
                expected != null && expected == field.value
            }
            val symbolMissing = symbolOracleRows.count { field ->
                rustValue(rustJson, rustConf, field.path) != null && field.value == null
            }
            // Keep oracle inventory, KSE fact parity, candidate acceptance and
            // final document parity as separate denominators. Printed mismatch
            // diagnostics below cannot turn an unexpected count into a pass.
            if (input == a301) {
                assertEquals("A301SO Rust/KSE struct parity matches", 32, structMatched)
                assertEquals("A301SO required struct facts unavailable after alias queries", 0, structMissing)
                assertEquals("A301SO explicit-null/unavailable struct facts", 1, structUnavailable)
                assertEquals("A301SO direct symbol parity matches", 8, symbolMatched)
                assertEquals("A301SO direct symbol facts unavailable", 0, symbolMissing)
            } else if (input == issue798) {
                assertEquals("#798 Rust/KSE struct parity matches", 33, structMatched)
                assertEquals("#798 missing struct facts", 0, structMissing)
                assertEquals("#798 unavailable struct oracle rows", 0, structUnavailable)
                assertEquals("#798 direct symbol parity matches", 8, symbolMatched)
                assertEquals("#798 expected direct symbols retained as KSE misses", 0, symbolMissing)
            }
            for (name in listOf("waiter_pi_tree", "waiter_tree")) {
                val canonical = result.fields.single { it.path == "rust.struct_fields.$name" }
                val raw = result.fields.filter { it.path.startsWith("rust.struct_fields.$name.attempt.") }
                val expected = requireNotNull(rustValue(rustJson, rustConf, "rust.struct_fields.$name"))
                assertEquals("${input.id} $name canonical row matches Rust", expected, canonical.value)
                assertEquals("${input.id} retains both independent alias attempts", 2, raw.size)
                assertTrue(raw.all { it.evidence.isNotBlank() })
            }
            println("RUST_JSON_FACTS image=${input.id} struct_fields=${structOracleRows.size} matched=$structMatched missing=$structMissing null_or_unavailable=$structUnavailable raw_symbol_outputs=${symbolOracleRows.size} symbol_matched=$symbolMatched symbol_missing=$symbolMissing caller_derived_logger_slot=${result.fields.single { it.path == "rust.symbols.off_slide_loggers_0_1" }.value}")
            val loggerExpected = rustValue(rustJson, rustConf, "rust.symbols.off_slide_loggers_0_1")
            val loggerActual = result.fields.single { it.path == "rust.symbols.off_slide_loggers_0_1" }.value
            val symbolQueries = result.fields.count { it.path.startsWith("offset.") || it.path == "rust.slide_loggers_base" || it.path == "rust.kimage_text_base" }
            println("KSE_QUERYABLE_FACTS image=${input.id} struct_expected=${structOracleRows.size - structUnavailable} struct_queried=${structOracleRows.size} struct_matched=$structMatched struct_missing=$structMissing struct_unavailable=$structUnavailable symbol_json_expected=8 symbol_direct_matched=$symbolMatched symbol_direct_missing=$symbolMissing symbol_queries_including_conf_only_empty_zero_page=$symbolQueries logger_slot_expected=$loggerExpected logger_slot_observed=$loggerActual logger_slot_verdict=${when { loggerExpected == null || loggerActual == null -> "MISSING"; loggerExpected == loggerActual -> "MATCH"; else -> "MISMATCH" }}")
            assertEquals("BUILT_IN", result.conversionTerminal)
            assertEquals("Completed", result.analyzerTerminal)
            assertEquals(input.expectedImageSha256, result.imageSha256)
            val ledger = result.fields.map { field ->
                val rust = rustValue(rustJson, rustConf, field.path)
                val product = profile[field.path]
                "${input.id}\t${field.path}\tKSE=${field.state}/${field.complete}/${field.candidateCount}/${field.value}" +
                    "\tSimulator=${if (field.value == null) "REJECTED" else field.value}" +
                    "\tRust=$rust\tProductionProfile=$product\t${if (rust != null && rust == field.value) "MATCH" else "MISMATCH_OR_NO_ORACLE"}"
            }
            println("INPUT ${input.id} SHA256=${result.imageSha256}")
            ledger.forEach(::println)
            println("${input.id}\tpolicy.route=${profile.keys.firstOrNull { it.startsWith("route.") }}\tKSE=POLICY\tRust=POLICY\tProductionProfile=POLICY")
            println("${input.id}\tphysical.load=${profile["kernel_phys_load"]}\tKSE=NOT_IMPLEMENTED\tRust=${rustJson["kernel_phys_load"]}\tProductionProfile=${profile["kernel_phys_load"]}")
            val rustPolicyCopySize = rustValue(rustJson, rustConf, "cred.copy_size")
            val profileCopySize = profile["cred.copy_size"]
            if (input == a301) {
                assertTrue("A301SO candidate rejected; fields=${result.fields}", result.accepted)
                assertNotNull(result.hocon)
                assertNotNull(result.nativeDocumentSha256)
                assertEquals("candidate acceptance count", 1, listOf(result).count { it.accepted })
                assertEquals("final HOCON/PRIV1 publication count", 1,
                    listOf(result).count { it.hocon != null && it.nativeDocumentSha256 != null })
                assertEquals(176L, rustPolicyCopySize)
                assertEquals(rustPolicyCopySize, profileCopySize)
                val independent = parseRustConf(File(fixtures, "caller-parity-oracle/a301-conf.stdout"))
                assertAcceptedActiveRouteProjection(result, "multicast_waiter", independent, listOf(
                    "route.multicast_waiter.waiter_off", "route.multicast_waiter.buffer_size",
                    "route.multicast_waiter.task_offset", "route.multicast_waiter.lock_offset",
                    "route.multicast_waiter.compact_waiter"))
            } else {
                // These are distinct facts: BTF sizeof(cred) is observed as 176;
                // GhostLock's 6.x credential payload policy remains 136.
                val btfCredSize = result.fields.single { it.path == "btf.cred.size" }
                assertEquals("VALUE", btfCredSize.state)
                assertTrue(btfCredSize.complete)
                assertEquals(1, btfCredSize.candidateCount)
                assertEquals(176L, btfCredSize.value)
                assertEquals(136L, rustPolicyCopySize)
                assertEquals(rustPolicyCopySize, profileCopySize)
                println("issue-798\tBTF sizeof(cred)=${btfCredSize.value}\tKSE=BTF\tRust=NOT_A_DIRECT_ORACLE\tProductionProfile=NOT_A_BTF_FACT")
                println("issue-798\tcred.copy_size=$rustPolicyCopySize\tKSE=NOT_REQUESTED_AS_BTF\tRust=6.x_POLICY\tProductionProfile=6.x_POLICY")
                assertTrue("#798 recovered symbols match exact-image Rust values", result.accepted)
                assertNotNull(result.hocon)
                assertNotNull(result.nativeDocumentSha256)
                assertEquals("candidate acceptance count", 1, listOf(result).count { it.accepted })
                assertEquals("final HOCON/PRIV1 publication count", 1,
                    listOf(result).count { it.hocon != null && it.nativeDocumentSha256 != null })
                val independentTcp = parseRustConf(File(fixtures,
                    "caller-parity-oracle-expanded/issue798-tcp_zerocopy-conf.stdout"))
                println("ISSUE798_TCP compact_waiter=${independentValue(independentTcp,
                    "route.tcp_zerocopy.compact_waiter")} source=FORCED_RUST_CONF classification=ROUTE_POLICY_NOT_KSE_FACT")
                assertAcceptedActiveRouteProjection(result, "tcp_zerocopy", independentTcp,
                    listOf("route.tcp_zerocopy.compact_waiter"))
            }
            for (field in result.fields) {
                if (".attempt." in field.path) {
                    println("${input.id}\t${field.path}\tKSE=${field.state}/${field.complete}/${field.candidateCount}/${field.value}\tRAW_ALIAS_ATTEMPT=${field.evidence}")
                    continue
                }
                if (field.path == "btf.cred.size") {
                    if (input == a301) assertEquals(rustPolicyCopySize, field.value)
                    continue
                }
                val rust = rustValue(rustJson, rustConf, field.path)
                val product = profile[field.path]
                if (field.path == "cred.initialized") {
                    assertEquals("VALUE", field.state)
                    continue
                }
                if (field.path.startsWith("offset.") && field.value == null) {
                    assertNotNull("Rust must emit an expected symbol value for ${field.path}", rust)
                    println("${input.id}\t${field.path}\tKSE=${field.state}/${field.complete}/${field.candidateCount}\tRust=$rust\tKSE_QUERY_MISSING_RETAINED")
                    continue
                }
                if (field.path.startsWith("rust.struct_fields.") && ".attempt." !in field.path) {
                    val expected = rustValue(rustJson, rustConf, field.path)
                    if (expected == null) {
                        assertEquals("A301SO explicit null struct field", "rust.struct_fields.struct_slab_cache", field.path)
                        assertNull(field.value)
                        println("${input.id}\t${field.path}\tKSE=${field.state}/${field.complete}/${field.candidateCount}\tRust=NULL\tUNAVAILABLE")
                    } else if (field.value == null) {
                        println("${input.id}\t${field.path}\tKSE=${field.state}/${field.complete}/${field.candidateCount}\tRust=$expected\tKSE_QUERY_MISSING")
                    } else {
                        assertEquals("${field.path}: KSE versus Rust", expected, field.value)
                        println("${input.id}\t${field.path}\tKSE=${field.value}\tRust=$expected\tMATCH")
                    }
                    continue
                }
                if (field.path == "rust.slide_loggers_base") continue
                if (field.path == "rust.kimage_text_base") {
                    val expected = rustValue(rustJson, rustConf, field.path)
                    if (field.value == null) println("${input.id}\t${field.path}\tKSE=${field.state}\tRust=$expected\tKSE_QUERY_MISSING_RETAINED")
                    else if (field.value == expected) println("${input.id}\t${field.path}\tKSE=${field.value}\tRust=$expected\tMATCH")
                    else println("${input.id}\t${field.path}\tKSE=${field.value}\tRust=$expected\tMISMATCH_RETAINED")
                    continue
                }
                if (field.path == "rust.symbols.off_slide_loggers_0_1") {
                    val expected = rustValue(rustJson, rustConf, field.path)
                    if (field.value == null) println("${input.id}\t${field.path}\tKSE=${field.state}\tRust=$expected\tKSE_QUERY_MISSING")
                    else if (field.value == expected) println("${input.id}\t${field.path}\tKSE=${field.value}\tRust=$expected\tMATCH")
                    else println("${input.id}\t${field.path}\tKSE=${field.value}\tRust=$expected\tMISMATCH_RETAINED")
                    continue
                }
                assertNotNull("missing Rust oracle for ${field.path}", rust)
                assertEquals("${field.path}: KSE versus Rust", rust, field.value)
                if (product != null && rust != null) {
                    // Distinguish a production profile policy/data value from Rust's output.
                    println("${input.id}\t${field.path}\tKSE=${field.value}\tRust=$rust\tProductionProfile=$product")
                }
            }
            if (input == issue798) {
                val failedSymbols = result.fields.filter { it.path == "offset.init_task" || it.path == "offset.init_cred" }
                assertEquals(2, failedSymbols.size)
                assertEquals(mapOf("offset.init_task" to 33486336L, "offset.init_cred" to 33561192L),
                    failedSymbols.associate { it.path to it.value })
                assertTrue(failedSymbols.all { it.state == "VALUE" && it.complete && it.candidateCount == 1 })
                println("KSE_SYMBOL_PARITY image=issue798 direct_values=${failedSymbols.associate { it.path to it.value }} Rust=match candidate_accepted=${result.accepted}")
            }
            println("KSE_FACT_LAYER image=${input.id} expected=${if (input == a301) 27 else 9} usable_scalar_facts=$usableScalarFacts numeric_mismatches=${if (input == issue798) 1 else 0} logger_recipe_delta_bytes=8; credential_initialized_object_excluded_from_numeric_Rust_parity")
        }
    }

    @Test fun xiaomi15SelectPrimaryUsesExactImageAndMatchesRustNumericFacts() {
        val result = GhostLockKseCallerSimulator(profileLoader = ::loadProductionProfile).run(xiaomi15)
        assertEquals(xiaomi15.expectedImageSha256, result.imageSha256)
        assertEquals("BUILT_IN", result.conversionTerminal)
        assertEquals("Completed", result.analyzerTerminal)

        val oracle = File(fixtures, "dada-os3.0.307.0-WOCCNXM")
        val rustJson = parse(File(oracle, "rust-json.stdout"))
        val rustConf = parse(File(oracle, "rust-select_stack.conf"))
        assertEquals("6.6.118-android15-8-gc44b714366cc-abogki519650608-4k", rustJson["release"])
        assertEquals("6.6.118-android15-8-gc44b714366cc-abogki519650608-4k", rustConf["release"])

        // These are direct BTF member/type-size and symbol facts, or the
        // simulator's explicitly labeled +0x10 logger fallback. Compare every
        // numeric oracle row represented by a requested KSE fact. Raw
        // btf_size, pselect code derivation, and route/payload policy are kept
        // outside this fact comparison.
        val unavailableRustRows = mutableListOf<String>()
        val distinctRecipeRows = mutableListOf<String>()
        val compared = result.fields.mapNotNull { field ->
            if (field.path == "cred.copy_size") return@mapNotNull null
            val expected = rustValue(rustJson, rustConf, field.path) ?: return@mapNotNull null
            if (field.value == null) {
                unavailableRustRows += field.path
                println("XIAOMI15_FACT ${field.path} KSE=${field.state}/complete=${field.complete}/candidates=${field.candidateCount} Rust=$expected comparison=UNAVAILABLE")
                return@mapNotNull null
            }
            if (field.path == "rust.symbols.off_slide_loggers_0_1") {
                assertTrue("simulator-derived logger field must retain its recipe label",
                    field.evidence.contains("loggers_plus_0x10"))
                distinctRecipeRows += field.path
                println("XIAOMI15_FACT ${field.path} KSE=${field.value} Rust=$expected comparison=DIFFERENT_RECIPE")
                return@mapNotNull null
            }
            assertEquals("${field.path} must be a complete unique KSE fact", "VALUE", field.state)
            assertTrue("${field.path} must be complete", field.complete)
            assertEquals("${field.path} must have one candidate", 1, field.candidateCount)
            assertEquals("${field.path}: KSE versus Rust", expected, field.value)
            field.path to expected
        }.toMap()
        val rustNumericStructRows = flatten(rustJson["struct_fields"] as Map<*, *>)
        val rustNumericSymbolRows = flatten(rustJson["symbols"] as Map<*, *>)
        assertEquals("all Rust JSON numeric struct rows have KSE queries", 33, rustNumericStructRows.size)
        assertEquals("all Rust JSON numeric symbol rows have KSE queries", 9, rustNumericSymbolRows.size)
        assertEquals("Rust struct, symbol, CONF-only symbol, and text-base numeric rows are classified", 44,
            compared.size + unavailableRustRows.size + distinctRecipeRows.size)
        for ((name, expected) in listOf("waiter_pi_tree" to 40L, "waiter_tree" to 0L)) {
            val canonical = result.fields.single { it.path == "rust.struct_fields.$name" }
            val raw = result.fields.filter { it.path.startsWith("rust.struct_fields.$name.attempt.") }
            assertEquals("$name canonical alias row", expected, canonical.value)
            assertEquals("both exact and legacy spellings remain queryable", 2, raw.size)
            assertTrue("raw attempt rows retain each query's KSE terminal evidence", raw.all { it.evidence.isNotBlank() })
        }

        val rawKseLoggers = result.fields.single { it.path == "rust.slide_loggers_base" }
        assertEquals("VALUE", rawKseLoggers.state)
        assertTrue(rawKseLoggers.complete)
        assertEquals(1, rawKseLoggers.candidateCount)
        val rustJsonStderr = File(oracle, "rust-json.stderr").readText()
        val rustLoggersAbsolute = Regex("nf_logger loggers=0x([0-9a-f]+)")
            .find(rustJsonStderr)?.groupValues?.get(1)?.toULong(16)?.toBigInteger()
            ?: error("Rust run did not report its raw loggers base and recipe evidence")
        assertEquals("raw KSE loggers symbol offset matches Rust's raw TEXT-relative logger base",
            rustLoggersAbsolute.toLong(), rawKseLoggers.value)
        val rustLoggerSlot = rustValue(rustJson, rustConf, "rust.symbols.off_slide_loggers_0_1")
        assertNotNull(rustLoggerSlot)
        assertTrue("Rust confirms the ULOG enum index used by its code-derived recipe", rustJsonStderr.contains("ulog=1"))
        assertEquals("Rust code/BTF-derived ULOG slot is raw loggers + 8", rawKseLoggers.value!! + 8L, rustLoggerSlot)
        val simulatorLoggerSlot = result.fields.single { it.path == "rust.symbols.off_slide_loggers_0_1" }
        assertEquals("simulator's current +0x10 result remains explicitly distinct", rawKseLoggers.value + 0x10L,
            simulatorLoggerSlot.value)
        println("XIAOMI15_LOGGERS rawKSE=${rawKseLoggers.value} RustDerivedSlot=$rustLoggerSlot RustRecipe=BTF+disassembly:loggers+ulog*8 (ulog=1) simulatorDerived=${simulatorLoggerSlot.value} callerPlus8=possible-only-with-independent-ULOG-evidence")

        val profile = loadProductionProfile(xiaomi15.productionProfile)
        assertEquals("select_stack", ((profile["route"] as Map<*, *>).keys.single()).toString())
        assertEquals("none", (profile["fallback"] as Map<*, *>)["to"])
        val selectedRoute = ((rustConf["route"] as Map<*, *>)["select_stack"] as Map<*, *>)
        assertEquals("Rust image-derived select waiter shift", -2L, (selectedRoute["waiter_shift"] as Number).toLong())
        assertEquals("bundled primary select waiter shift", -2L,
            (((profile["route"] as Map<*, *>)["select_stack"] as Map<*, *>)["waiter_shift"] as Number).toLong())

        assertTrue("complete candidate must be accepted", result.accepted)
        assertNotNull("accepted candidate must render HOCON", result.hocon)
        assertNotNull("accepted candidate must round trip through PRIV1", result.nativeDocumentSha256)
        val projected = HoconSupport.parseValue(requireNotNull(result.hocon)) as Map<*, *>
        assertEquals("select_stack", ((projected["route"] as Map<*, *>).keys.single()).toString())
        assertFalse("single-route HOCON projection must not synthesize a fallback", projected.containsKey("fallback"))
        assertAcceptedActiveRouteProjection(result, "select_stack", rustConf,
            listOf("route.select_stack.waiter_shift"))

        val typeSize = result.fields.single { it.path == "btf.cred.size" }
        assertEquals("VALUE", typeSize.state)
        assertTrue(typeSize.complete)
        assertEquals(1, typeSize.candidateCount)
        assertNotEquals("Rust btf_size is raw BTF byte count, not sizeof(cred)",
            (rustJson["btf_size"] as Number).toLong(), typeSize.value)
        assertEquals("pselect waiter shift is a Rust code recipe, not a KSE typed query",
            -2L, (rustJson["pselect_waiter_shift"] as Number).toLong())
        println("XIAOMI15 identity=${result.imageSha256} release=${rustJson["release"]} RustNumericFactsMatched=${compared.size}/44 KSEFactsUnavailable=${unavailableRustRows.size} unavailablePaths=$unavailableRustRows distinctRecipe=${distinctRecipeRows.size} accepted=${result.accepted} activeProfile=select_stack fallback=none waiter_shift=-2 policy=profile/device-support-not-proven")
    }

    @Test fun muyuTcpPrimaryUsesExactImageAndClassifiesAllRustNumericFacts() {
        val result = GhostLockKseCallerSimulator(profileLoader = ::loadProductionProfile).run(muyu)
        assertEquals(muyu.expectedImageSha256, result.imageSha256)
        assertEquals("BUILT_IN", result.conversionTerminal)
        assertEquals("Completed", result.analyzerTerminal)

        val oracle = File(fixtures, "muyu-os3.0.302.0-WOYCNXM/rust-extractor-oracle")
        val rustJson = parse(File(oracle, "json.stdout"))
        val autoConf = parseRustConf(File(oracle, "auto-conf.stdout"))
        val tcpConf = parseRustConf(File(oracle, "tcp_zerocopy-conf.stdout"))
        val analysis = File(oracle, "analysis.stdout").readText()
        assertEquals("6.1.138-android14-11-g7b9e94e37cfa-mi", rustJson["release"])
        assertEquals(rustJson["release"], autoConf["release"])
        assertEquals(rustJson["release"], tcpConf["release"])
        assertTrue(analysis.contains("suggested route         select_stack (high)"))
        assertEquals(1L, (autoConf["route.select_stack.waiter_shift"] as Number).toLong())
        assertEquals(1L, (tcpConf["route.tcp_zerocopy.compact_waiter"] as Number).toLong())

        val structRows = flatten(rustJson["struct_fields"] as Map<*, *>)
        val symbolRows = flatten(rustJson["symbols"] as Map<*, *>)
        assertEquals(33, structRows.size)
        assertEquals(9, symbolRows.size)
        val canonicalStruct = result.fields.filter { field ->
            field.path.startsWith("task_struct.") || field.path.startsWith("rust.struct_fields.") &&
                ".attempt." !in field.path
        }
        val rawSymbolRows = result.fields.filter { it.path.startsWith("offset.") ||
            it.path == "rust.slide_loggers_base" || it.path == "rust.kimage_text_base" }
        assertEquals("all 33 Rust struct numeric facts have canonical caller rows", 33, canonicalStruct.size)
        assertEquals("all 9 Rust JSON symbols plus text base and conf-only symbol are queried", 11, rawSymbolRows.size)

        val expectedRows = structRows.size + symbolRows.size
        val unavailable = mutableListOf<String>()
        val recipeSpecific = mutableListOf<String>()
        val matched = mutableListOf<String>()
        for (field in result.fields) {
            if (".attempt." in field.path || field.path == "btf.cred.size" || field.path == "cred.copy_size") continue
            val expected = rustValue(rustJson, autoConf, field.path) ?: continue
            if (field.path == "rust.symbols.off_slide_loggers_0_1") {
                if (field.value == null) {
                    unavailable += field.path
                    println("MUYU_FACT ${field.path} KSE=${field.state}/complete=${field.complete}/candidates=${field.candidateCount} Rust=$expected comparison=UNAVAILABLE_RAW_LOGGERS_INPUT")
                } else {
                    assertTrue(field.evidence.contains("loggers_plus_0x10"))
                    recipeSpecific += field.path
                }
                continue
            }
            if (field.value == null) {
                unavailable += field.path
                println("MUYU_FACT ${field.path} KSE=${field.state}/complete=${field.complete}/candidates=${field.candidateCount} Rust=$expected comparison=UNAVAILABLE")
                continue
            }
            assertEquals("${field.path} is a complete unique KSE fact", "VALUE", field.state)
            assertTrue("${field.path} is complete", field.complete)
            assertEquals("${field.path} has one candidate", 1, field.candidateCount)
            assertEquals("${field.path}: KSE versus Rust", expected, field.value)
            matched += field.path
            println("MUYU_FACT ${field.path} KSE=${field.value} Rust=$expected comparison=MATCH")
        }
        assertEquals("every Rust direct numeric row is matched, unavailable, or recipe-specific",
            expectedRows + 2, matched.size + unavailable.size + recipeSpecific.size)
        assertEquals("all exact Rust numeric rows represented by this caller match", 43, matched.size)
        assertEquals("direct numeric Rust rows have no unavailable KSE facts", 0, unavailable.size)
        assertEquals("raw KSE logger evidence produced one caller-derived logger slot", 1, recipeSpecific.size)
        val expectedSymbolMisses = setOf(
            "offset.init_task", "offset.init_cred", "offset.empty_zero_page", "offset.root_task_group", "offset.selinux_enforcing",
            "offset.selinux_blob_sizes", "offset.security_hook_heads", "offset.slide_nfulnl_logger",
            "offset.slide_boot_id",
        )
        assertEquals(emptySet<String>(),
            result.fields.filter { it.path in expectedSymbolMisses && it.value == null }.map { it.path }.toSet())
        assertTrue(result.fields.filter { it.path in expectedSymbolMisses }.all {
            it.state == "VALUE" && it.complete && it.candidateCount == 1
        })
        assertTrue("each waiter alias has its own KSE evidence", listOf("waiter_pi_tree", "waiter_tree").all { name ->
            result.fields.filter { it.path.startsWith("rust.struct_fields.$name.attempt.") }
                .let { it.size == 2 && it.all { raw -> raw.evidence.isNotBlank() } }
        })

        val profile = loadProductionProfile(muyu.productionProfile)
        assertEquals("tcp_zerocopy", ((profile["route"] as Map<*, *>).keys.single()).toString())
        assertEquals("none", (profile["fallback"] as Map<*, *>) ["to"])
        assertTrue("all required KSE symbols match exact-image Rust rows", result.accepted)
        assertNotNull("accepted candidate produces HOCON", result.hocon)
        assertNotNull("accepted candidate produces PRIV1", result.nativeDocumentSha256)
        val rawLoggers = result.fields.single { it.path == "rust.slide_loggers_base" }
        val loggerSlot = result.fields.single { it.path == "rust.symbols.off_slide_loggers_0_1" }
        val rustStderr = File(oracle, "json.stderr").readText()
        val absoluteLoggers = Regex("nf_logger loggers=0x([0-9a-f]+)").find(rustStderr)
            ?.groupValues?.get(1)?.toULong(16)?.toLong() ?: error("missing raw Rust loggers diagnostic")
        assertEquals("raw logger input is a unique KSE fact", "VALUE", rawLoggers.state)
        assertEquals(1, rawLoggers.candidateCount)
        assertNotNull(rawLoggers.value)
        assertEquals("derived logger candidate is available", "VALUE", loggerSlot.state)
        assertNotNull(loggerSlot.value)
        assertEquals(absoluteLoggers + 8L, rustValue(rustJson, autoConf, loggerSlot.path))
        println("MUYU_LOGGER RustRaw=$absoluteLoggers KSERaw=${rawLoggers.value} RustDerivedPlus8=${absoluteLoggers + 8L} simulatorDerived=${loggerSlot.value}; compare caller recipe separately")
        println("MUYU_TCP compact_waiter=${(tcpConf["route.tcp_zerocopy.compact_waiter"] as Number).toLong()} source=FORCED_RUST_CONF classification=ROUTE_POLICY_NOT_KSE_FACT")
        assertAcceptedActiveRouteProjection(result, "tcp_zerocopy", tcpConf,
            listOf("route.tcp_zerocopy.compact_waiter"))
        println("MUYU_FACTS image=${result.imageSha256} rust_struct=${structRows.size} rust_symbols=${symbolRows.size} matched=${matched.size} unavailable=${unavailable.size} unavailable_paths=$unavailable recipe_specific=${recipeSpecific.size} active_profile=tcp_zerocopy/no-fallback candidate_accepted=${result.accepted} rust_auto=select_stack(high) device_support=NOT_ESTABLISHED")
    }

    @Test fun conflictingCompleteWaiterAliasesAreRetainedAndRejectTheCandidate() {
        val fake = GhostLockKseCallerSimulator(
            analyzerCall = { request, _ -> syntheticOutcome(request, null, null, conflictingWaiterAliases = true) },
            profileLoader = ::loadProductionProfile,
        )
        val result = fake.run(issue798)
        val canonical = result.fields.single { it.path == "rust.struct_fields.waiter_pi_tree" }
        val raw = result.fields.filter { it.path.startsWith("rust.struct_fields.waiter_pi_tree.attempt.") }
        assertEquals("CONFLICT", canonical.state)
        assertNull(canonical.value)
        assertEquals(2, raw.size)
        assertEquals(setOf(8L, 16L), raw.mapNotNull { it.value }.toSet())
        assertFalse(result.accepted)
        assertNull(result.hocon)
        assertNull(result.nativeDocumentSha256)
    }

    @Test fun effectiveRouteProfilesKeepIndependentHoconAndPriv1Oracles() {
        data class Shape(val id: String, val asset: String, val route: String, val fallback: String, val main: Int, val consumer: Int, val physicalNull: Boolean)
        val shapes = listOf(
            Shape("a301-multicast", "5.15.189-android13-8-00016-g51bba4309aac-ab14546557.conf", "multicast_waiter", "none", 2, 5, true),
            Shape("issue798-tcp-primary", "6.1.138-android14-11-g2ecae636cf9b-ab14676408.conf", "tcp_zerocopy", "select_stack", 3, 7, true),
            Shape("xperia5iv-select-primary", "5.10.236-android12-9-00014-gb97c62c4e7d1-ab13436420.conf", "select_stack", "none", 1, 4, false),
        )
        val expectedCommonExecution = mapOf(
            "recommended_cpus.main" to 0L, "recommended_cpus.consumer" to 1L,
            "heap.prepare_max_attempts" to 4L, "heap.prepare_timeout_ms" to 240000L,
            "heap.kernelsnitch_timeout_ms" to 60000L, "race.route_wait_ms" to 1000L,
            "race.route_done_timeout_ms" to 300000L, "race.setup_settle_us" to 50000L,
            "race.state_poll_interval_us" to 1000L, "stages.w1_attempts" to 15L,
            "stages.w1_settle_us" to 100000L, "stages.w1_scratch_repair_attempts" to 3L,
            "stages.w2_attempts" to 15L, "stages.w2_settle_us" to 100000L,
            "stages.w3_chain_rounds" to 3L, "stages.w3_attempts" to 6L,
            "stages.w3_settle_us" to 50000L, "handoff.pre_dispatch_settle_ms" to 2000L,
            "handoff.module_poll_attempts" to 30L, "handoff.module_poll_interval_ms" to 100L,
            "handoff.enforce_poll_attempts" to 200L, "handoff.enforce_poll_interval_ms" to 100L,
        )
        val routeExpected = mapOf(
            "multicast_waiter" to mapOf("waiter_off" to 96L, "buffer_size" to 264L, "task_offset" to 48L, "lock_offset" to 56L, "compact_waiter" to 1L),
            "tcp_zerocopy" to mapOf("compact_waiter" to 1L),
            "select_stack" to mapOf("waiter_shift" to -2L),
        )
        val routeTuningExpected = mapOf(
            "select_stack" to mapOf("enter_delay_us" to 50000L, "timeout_us" to 200000L, "consumer_max_calls" to 1L, "consumer_burst_calls" to 1L),
            "tcp_zerocopy" to mapOf("attempts" to 2000L, "arm_sequence" to 16L, "post_receive_hold_iterations" to 20000L),
        )
        for (shape in shapes) {
            val expanded = AssetConfigLoader(context).load("kernel_profiles/${shape.asset}")
            val base = (HoconSupport.parseValue(expanded) as Map<*, *>).asValueMap()!!
            val common = (parseAsset("execution-tuning.conf") as Map<*, *>)["execution"].asValueMap()!!
            val presets = setOf("select_stack", "tcp_zerocopy").associateWith { route ->
                val preset = parseAsset("execution-${route.replace('_', '-')}.conf").asValueMap()!!
                (((preset["execution"] as Map<*, *>) ["routes"] as Map<*, *>)[route] as Map<*, *>).asValueMap()!!
            }
            val effective = org.lsposed.lsprivilege.data.profile.ProfileMerger.resolveMerged(
                base["release"].toString(), base, null, null, common,
                org.lsposed.lsprivilege.data.profile.CpuPairView(shape.main, shape.consumer), presets,
            )
            val routeMap = effective["route"] as Map<*, *>
            assertEquals(shape.id, setOf(shape.route), routeMap.keys.map { it.toString() }.toSet())
            val routeValues = routeMap[shape.route] as Map<*, *>
            assertEquals(shape.id, routeExpected[shape.route], routeValues.mapKeys { it.key.toString() }.mapValues { (it.value as Number).toLong() })
            val exec = effective["execution"] as Map<*, *>
            val execFlat = flattenAny(exec, "execution.")
            val allExpectedExecution = expectedCommonExecution + routeTuningExpected.flatMap { (route, fields) ->
                fields.map { (field, value) -> "routes.$route.$field" to value }
            }
            val observedExecution = execFlat.filterKeys { path ->
                path in expectedCommonExecution.keys.map { "execution.$it" } || path.startsWith("execution.routes.")
            }.mapKeys { it.key.removePrefix("execution.") }.mapValues { (it.value as Number).toLong() }
            assertEquals(shape.id, allExpectedExecution, observedExecution)
            assertEquals(shape.id, shape.main.toLong(), dotted(effective, "execution.selected_cpus.main"))
            assertEquals(shape.id, shape.consumer.toLong(), dotted(effective, "execution.selected_cpus.consumer"))
            val resolvedText = HoconSupport.render(effective)
            val reparsed = HoconSupport.parseValue(resolvedText) as Map<*, *>
            assertEquals(shape.id, normalizeHocon(effective), normalizeHocon(reparsed))
            val rawAsset = context.assets.open("kernel_profiles/${shape.asset}").bufferedReader().use { it.readText() }
            if (shape.physicalNull) {
                assertTrue("${shape.id}: bundled source explicitly records null physical geometry", rawAsset.contains("kernel_phys_load = null"))
                assertFalse("${shape.id}: Typesafe Config omits null-valued keys in the resolved map", effective.containsKey("kernel_phys_load"))
            } else {
                assertTrue("${shape.id}: explicit physical load remains numeric", effective["kernel_phys_load"] is Number)
            }
            assertTrue("${shape.id}: explicit zero remains present", (dotted(effective, "execution.recommended_cpus.main") as Number).toLong() == 0L)
            assertEquals(shape.id, base["release"], effective["release"])
            assertTrue("${shape.id}: recommendation remains numeric profile data", effective["recommend_shizuku"] is Number)
            assertEquals(shape.id, shape.fallback, (effective["fallback"] as Map<*, *>)["to"])
            if (shape.id == "issue798-tcp-primary") {
                assertEquals(1L, (dotted(effective, "fallback.route.select_stack.waiter_shift") as Number).toLong())
            }
            assertTrue("${shape.id}: schema version stays explicit", effective.containsKey("schema_version"))
            assertTrue("${shape.id}: omitted route branch remains absent", !(effective["route"] as Map<*, *>).containsKey(if (shape.route == "select_stack") "multicast_waiter" else "select_stack"))

            val profile = Profile.fromValueMap(
                release = effective["release"].toString(),
                route = org.lsposed.lsprivilege.data.route.RouteKind.fromToken(shape.route),
                fallbackTo = org.lsposed.lsprivilege.data.route.RouteKind.fromToken(shape.fallback),
            ) { path -> org.lsposed.lsprivilege.data.profile.ProfileResolver.nativeValue(effective, shape.route, shape.fallback, path) }
            requireNotNull(profile) { "${shape.id}: production Profile/PRIV1 builder rejected effective map" }
            val bytes = profile.toBinary()
            val decoded = requireNotNull(Profile.fromBinary(bytes))
            val wireCounts = countPriv1Sections(bytes)
            assertEquals(shape.id, bytes.toList(), decoded.toBinary().toList())
            assertEquals(shape.id, profile.document, decoded.document)
            assertEquals(shape.id, shape.route, decoded.route.token)
            assertEquals(shape.id, if (shape.fallback == "none") null else shape.fallback, decoded.fallback?.token)
            assertEquals(shape.id, shape.main.toUInt(), decoded.execution.recommendedMainCpu)
            assertEquals(shape.id, shape.consumer.toUInt(), decoded.execution.recommendedConsumerCpu)
            assertEquals(shape.id, routeExpected[shape.route]!!["compact_waiter"]?.toUByte(), decoded.document.compactWaiter)
            if (shape.id == "issue798-tcp-primary") {
                assertNull("PRIV1 v2 carries only the active TCP route config; fallback select geometry is not representable", decoded.pselectWaiterShift)
                assertEquals(1, decoded.document.compactWaiter?.toInt())
            }
            val effectiveHoconKeys = flattenAny(effective, "").size
            val routeExpectedCount = routeExpected[shape.route]!!.size + if (shape.id == "issue798-tcp-primary") 1 else 0
            val routeMatchedCount = routeExpected[shape.route]!!.size
            val routeUnsupportedCount = routeExpectedCount - routeMatchedCount
            println("EFFECTIVE_PROFILE ${shape.id} route=${shape.route} fallback=${shape.fallback} hoconScalarKeys=$effectiveHoconKeys routeFields=$routeMatchedCount/$routeExpectedCount executionNumericFields=31/31 wireSections=${wireCounts.first} wireNumericKeys=${wireCounts.second} routeWireFields=$routeMatchedCount/$routeExpectedCount wireUnsupported=$routeUnsupportedCount extraction=${if (shape.id == "xperia5iv-select-primary") "NOT_RUN" else "exact-profile-config-only; #798 symbols match Rust but logger caller recipe differs by +8"}")
        }
    }

    @Test fun hoconPresenceKindsSurviveParseRenderWithoutEnteringPriv1() {
        val expected = linkedMapOf<String, Any?>(
            "release" to "fixture-release", "enabled" to true, "nullable" to null, "zero" to 0L,
        )
        val parsed = HoconSupport.parseValue("release = \"fixture-release\"\nenabled = true\nnullable = null\nzero = 0\n")
        assertEquals(expected, normalizeHocon(parsed))
        assertFalse((parsed as Map<*, *>).containsKey("omitted"))
        assertEquals(expected, normalizeHocon(HoconSupport.parseValue(HoconSupport.render(parsed))))
        println("HOCON_PRESENCE string=VALUE boolean=VALUE null=NULL zero=ZERO omitted=OMITTED; PRIV1=typed numeric schema only")
    }

    private fun parseAsset(name: String): Any? = HoconSupport.parseValue(
        context.assets.open("kernel_profiles/$name").bufferedReader().use { it.readText() },
    ) ?: error("failed to parse production asset $name")

    private fun flattenAny(map: Map<*, *>, prefix: String): Map<String, Any?> = buildMap {
        for ((key, value) in map) {
            val path = "$prefix$key"
            if (value is Map<*, *>) putAll(flattenAny(value, "$path.")) else put(path, value)
        }
    }

    private fun normalizeHocon(value: Any?): Any? = when (value) {
        is Map<*, *> -> value.entries.associate { it.key.toString() to normalizeHocon(it.value) }
        is List<*> -> value.map(::normalizeHocon)
        is Number -> value.toLong()
        else -> value
    }

    private fun countPriv1Sections(bytes: ByteArray): Pair<Int, Int> {
        val buffer = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val releaseLength = buffer.getShort(12).toInt() and 0xffff
        buffer.position(16 + releaseLength)
        val sectionCount = buffer.short.toInt() and 0xffff
        var keyCount = 0
        repeat(sectionCount) {
            val nameLength = buffer.get().toInt() and 0xff
            buffer.position(buffer.position() + nameLength)
            val entries = buffer.int
            keyCount += entries
            repeat(entries) {
                val keyLength = buffer.get().toInt() and 0xff
                buffer.position(buffer.position() + keyLength + java.lang.Long.BYTES)
            }
        }
        check(!buffer.hasRemaining()) { "PRIV1 section count did not consume all bytes" }
        return sectionCount to keyCount
    }

    @Test fun frozenRustInventoryIsCompleteAndEveryRowHasAnExplicitClassification() {
        val inventoryFile = File(root, "docs/analysis/caller-parity-oracle-inventory.jsonl")
        val rows = inventoryFile.readLines().mapIndexed { index, line ->
            HoconSupport.parseValue(line) as? Map<*, *> ?: error("inventory row ${index + 1} is not an object")
        }
        val header = rows.first()
        assertEquals("header", header["kind"])
        assertEquals(42, (header["source_file_count"] as Number).toInt())
        assertEquals(829, rows.size - 1)

        val sourceHashes = header["sources"] as Map<*, *>
        assertEquals(42, sourceHashes.size)
        sourceHashes.forEach { (name, raw) ->
            val metadata = raw as Map<*, *>
            val relative = if (name.toString().startsWith("expanded/"))
                "caller-parity-oracle-expanded/${name.toString().removePrefix("expanded/")}"
            else "caller-parity-oracle/$name"
            val source = File(fixtures, relative)
            assertTrue("frozen source missing: $relative", source.isFile)
            val bytes = source.readBytes()
            assertEquals("source hash drift: $relative", metadata["sha256"], sha256(bytes))
            assertEquals("source byte count drift: $relative", (metadata["bytes"] as Number).toInt(), bytes.size)
        }

        val categories = listOf("KSE_QUERY", "CALLER_DERIVED", "FIXED_POLICY", "RUNTIME_REQUIRED",
            "DIAGNOSTIC", "NOT_IMPLEMENTED", "UNAVAILABLE", "NOT_APPLICABLE")
        val counts = categories.associateWith { 0 }.toMutableMap()
        val records = rows.drop(1)
        val fieldRows = records.filter { it["kind"] == "field" }
        assertCanonicalRouteUniverse(header["route_field_universe"] as List<*>)
        assertNoUnprefixedRouteFields(fieldRows)
        assertInventoryFieldsReplayedFromSources(fieldRows, additional = false)
        records.forEach { row ->
            val classification = classifyInventoryRow(row)
            assertTrue("unclassified inventory row: $row", classification in categories)
            counts[classification] = counts.getValue(classification) + 1
            if (row["kind"] == "field") {
                assertTrue("invalid presence for $row", row["presence"] in listOf("VALUE", "NULL", "ZERO", "OMITTED"))
            } else if (row["kind"] == "line") {
                assertNotNull("line row missing exact text: $row", row["raw"])
                assertEquals(sha256(row["raw"].toString().toByteArray()), row["line_sha256"])
                assertEquals("diagnostic line has no KSE parity equality claim", "NO_EQUALITY_CLAIM",
                    inventoryComparisonTerminal("DIAGNOSTIC"))
            } else if (row["kind"] == "command") {
                assertNotNull("command row missing command: $row", row["command"])
                assertEquals("command record has no KSE parity equality claim", "NO_EQUALITY_CLAIM",
                    inventoryComparisonTerminal("DIAGNOSTIC"))
            } else error("unknown inventory row kind: ${row["kind"]}")
        }
        assertEquals(829, counts.values.sum())
        println("ORACLE_INTEGRITY matched_source_hashes=${sourceHashes.size}/${sourceHashes.size}; inventory_rows=${records.size}")
        println("INVENTORY_SOURCE_CLASSES (presence/value ownership only, not KSE parity): rows=${records.size}; classes=$counts")
        assertEquals(194, records.count { it["kind"] == "field" && it["mode"] == "json" })
        assertEquals(448, records.count { it["kind"] == "field" && it["mode"] == "conf" })
        assertEquals(177, records.count { it["kind"] == "line" })
        assertEquals(10, records.count { it["kind"] == "command" })
    }

    @Test fun additionalExactImageOraclesHaveSeparateHashesAndExhaustiveRowClasses() {
        val file = File(root, "docs/analysis/caller-parity-additional-oracle-inventory.jsonl")
        val rows = file.readLines().mapIndexed { index, line ->
            HoconSupport.parseValue(line) as? Map<*, *> ?: error("additional oracle row ${index + 1} is not an object")
        }
        val header = rows.first()
        assertEquals("caller-parity-additional-oracle-inventory-v1", header["format"])
        val sources = header["sources"] as Map<*, *>
        assertEquals(58, sources.size)
        sources.forEach { (key, value) ->
            val (image, name) = key.toString().split('/', limit = 2)
            val path = when {
                image.toString().startsWith("muyu-") -> File(fixtures, "$image/rust-extractor-oracle/$name")
                else -> File(fixtures, "$image/$name")
            }
            assertTrue("missing captured oracle source $key", path.isFile)
            val metadata = value as Map<*, *>
            assertEquals("source hash drift: $key", metadata["sha256"], sha256(path.readBytes()))
        }
        val records = rows.drop(1)
        val fieldRows = records.filter { it["kind"] == "field" }
        assertNoUnprefixedRouteFields(fieldRows)
        assertInventoryFieldsReplayedFromSources(fieldRows, additional = true)
        assertEquals(1100, records.size)
        val classes = mutableMapOf<String, Int>()
        records.forEach { row ->
            val classification = classifyInventoryRow(row)
            classes[classification] = classes.getOrDefault(classification, 0) + 1
            if (row["kind"] == "line") {
                assertNotNull(row["source"])
                assertEquals(sha256(row["raw"].toString().toByteArray()), row["line_sha256"])
                assertEquals("diagnostic line has no KSE parity equality claim", "NO_EQUALITY_CLAIM",
                    inventoryComparisonTerminal("DIAGNOSTIC"))
            } else if (row["kind"] == "command") {
                assertNotNull(row["command"])
                assertEquals(0, (row["exit_code"] as Number).toInt())
                assertEquals("command record has no KSE parity equality claim", "NO_EQUALITY_CLAIM",
                    inventoryComparisonTerminal("DIAGNOSTIC"))
            } else {
                assertEquals("field", row["kind"])
                assertTrue(row["presence"] in listOf("VALUE", "NULL", "ZERO", "OMITTED"))
            }
        }
        assertEquals(864, records.count { it["kind"] == "field" })
        assertEquals(220, records.count { it["kind"] == "line" })
        assertEquals(16, records.count { it["kind"] == "command" })
        assertEquals(274, records.count { it["image"] == "mondrian-5.10.252" })
        assertEquals(276, records.count { it["image"] == "houji-os3.0.6.0-WNCMIXM" })
        assertEquals(265, records.count { it["image"] == "dada-os3.0.307.0-WOCCNXM" })
        assertEquals(285, records.count { it["image"] == "muyu-os3.0.302.0-WOYCNXM" })
        val baseRecords = File(root, "docs/analysis/caller-parity-oracle-inventory.jsonl").readLines()
            .drop(1).map { HoconSupport.parseValue(it) as Map<*, *> }
        val allRecords = baseRecords + records
        val parityMatrix = listOf(
            listOf("a301", "json", "struct_fields.task_prio", "VALUE", "KSE_QUERY", "COMPARE_NUMERIC"),
            listOf("a301", "json", "symbols.off_slide_loggers_0_1", "VALUE", "CALLER_DERIVED", "COMPARE_RECIPE"),
            listOf("a301", "conf", "route.multicast_waiter.waiter_off", "VALUE", "NOT_IMPLEMENTED", "NO_KSE_PARITY"),
            listOf("houji-os3.0.6.0-WNCMIXM", "json", "btf_size", "VALUE", "UNAVAILABLE", "NO_EQUALITY_CLAIM"),
            listOf("dada-os3.0.307.0-WOCCNXM", "json", "pselect_waiter_shift", "VALUE", "NOT_IMPLEMENTED", "NO_KSE_PARITY"),
            listOf("muyu-os3.0.302.0-WOYCNXM", "conf", "route.tcp_zerocopy.compact_waiter", "VALUE", "FIXED_POLICY", "NO_EQUALITY_CLAIM"),
            listOf("muyu-os3.0.302.0-WOYCNXM", "conf", "kernelsnitch.mm_struct_sz", "VALUE", "RUNTIME_REQUIRED", "NO_EQUALITY_CLAIM"),
        )
        parityMatrix.forEach { matrixRow ->
            val (image, mode, path, presence, expectedClass) = matrixRow
            val relation = matrixRow[5]
            val matchingRows = allRecords.filter { candidate ->
                candidate["image"] == image && candidate["mode"] == mode && candidate["path"] == path &&
                    when {
                        image == "a301" && mode == "conf" -> candidate["forced_route"] == null && candidate["invocation"] == null
                        image == "a301" -> candidate["invocation"] == null
                        image.startsWith("muyu-") && mode == "conf" -> candidate["forced_route"] == "tcp_zerocopy"
                        else -> true
                    }
            }
            assertEquals("matrix key must identify one source row: $matrixRow", 1, matchingRows.size)
            val row = matchingRows.single()
            assertEquals("keyed parity matrix presence $image/$mode/$path", presence, row["presence"])
            assertEquals("keyed ownership class $image/$mode/$path", expectedClass, classifyInventoryRow(row))
            assertTrue("$relation must remain explicit for $image/$path", relation in setOf(
                "COMPARE_NUMERIC", "COMPARE_RECIPE", "NO_KSE_PARITY", "NO_EQUALITY_CLAIM"))
            if (relation in setOf("NO_KSE_PARITY", "NO_EQUALITY_CLAIM")) {
                assertTrue("$image/$path must not be reported as a KSE equality", expectedClass != "KSE_QUERY")
            }
        }
        assertAllAdditionalForcedRouteMatrices(records)
        println("ADDITIONAL_ORACLE_INTEGRITY samples=4 source_hashes=${sources.size}/${sources.size} field_rows=864 diagnostic_lines=220 command_rows=16 rows=${records.size} classes=$classes; separate_from_base_829")
    }

    @Test fun allForcedRustRoutesAndAutomaticRecommendationsRemainDistinct() {
        val inventory = File(root, "docs/analysis/caller-parity-oracle-inventory.jsonl").readLines()
            .drop(1).map { HoconSupport.parseValue(it) as Map<*, *> }
        val routeFields = listOf(
            "select_stack.waiter_shift", "tcp_zerocopy.compact_waiter",
            "multicast_waiter.waiter_off", "multicast_waiter.buffer_size",
            "multicast_waiter.task_offset", "multicast_waiter.lock_offset", "multicast_waiter.compact_waiter",
        )
        val forced = listOf("a301", "issue798").flatMap { image ->
            listOf("select_stack", "tcp_zerocopy", "multicast_waiter").map { route ->
                val conf = parseRustConf(File(fixtures, "caller-parity-oracle-expanded/$image-$route-conf.stdout"))
                val observed = routeFields.associateWith { rustConfObservation(conf, "route.$it") }
                println("FORCED image=$image route=$route fields=$observed; classification=extractor_branch_serialization_only")
                image to route to observed
            }
        }
        assertEquals(6, forced.size)
        val omitted = routeFields.associateWith { "OMITTED" to null }
        val expectations = mapOf(
            ("a301" to "select_stack") to (omitted + ("select_stack.waiter_shift" to ("NULL" to null))),
            ("a301" to "tcp_zerocopy") to (omitted + ("tcp_zerocopy.compact_waiter" to ("NULL" to null))),
            ("a301" to "multicast_waiter") to (omitted + mapOf(
                "multicast_waiter.waiter_off" to ("VALUE" to 96L),
                "multicast_waiter.buffer_size" to ("VALUE" to 264L),
                "multicast_waiter.task_offset" to ("VALUE" to 48L),
                "multicast_waiter.lock_offset" to ("VALUE" to 56L),
                "multicast_waiter.compact_waiter" to ("VALUE" to 1L),
            )),
            ("issue798" to "select_stack") to (omitted + ("select_stack.waiter_shift" to ("VALUE" to 1L))),
            ("issue798" to "tcp_zerocopy") to (omitted + ("tcp_zerocopy.compact_waiter" to ("VALUE" to 1L))),
            ("issue798" to "multicast_waiter") to (omitted + mapOf(
                "multicast_waiter.waiter_off" to ("NULL" to null),
                "multicast_waiter.buffer_size" to ("NULL" to null),
                "multicast_waiter.task_offset" to ("NULL" to null),
                "multicast_waiter.lock_offset" to ("NULL" to null),
                "multicast_waiter.compact_waiter" to ("NULL" to null),
            )),
        )
        forced.forEach { (key, observed) -> assertEquals("forced route ledger $key", expectations[key], observed) }
        forced.forEach { (key, observed) ->
            val image = key.first
            val route = key.second
            val expectedFields = expectations.getValue(key)
            assertEquals("$image/$route has seven canonical route rows", 7,
                inventory.count {
                    it["kind"] == "field" && it["mode"] == "conf" && it["invocation"] == "expanded-forced-route" &&
                        it["image"] == image && it["forced_route"] == route &&
                        it["path"].toString().startsWith("route.")
                })
            assertForcedRouteInventoryRows(inventory, image, route, "expanded-forced-route", expectedFields)
        }
        val a301Multicast = forced.single { it.first.first == "a301" && it.first.second == "multicast_waiter" }.second
        assertEquals(mapOf(
            "multicast_waiter.waiter_off" to ("VALUE" to 96L),
            "multicast_waiter.buffer_size" to ("VALUE" to 264L),
            "multicast_waiter.task_offset" to ("VALUE" to 48L),
            "multicast_waiter.lock_offset" to ("VALUE" to 56L),
            "multicast_waiter.compact_waiter" to ("VALUE" to 1L),
        ), a301Multicast.filterKeys { it.startsWith("multicast_waiter.") })
        val issueSelect = forced.single { it.first.first == "issue798" && it.first.second == "select_stack" }.second
        assertEquals("VALUE" to 1L, issueSelect["select_stack.waiter_shift"])
        val issueTcp = forced.single { it.first.first == "issue798" && it.first.second == "tcp_zerocopy" }.second
        assertEquals("VALUE" to 1L, issueTcp["tcp_zerocopy.compact_waiter"])

        val a301 = loadProductionProfile(a301.productionProfile)
        val issue = loadProductionProfile(issue798.productionProfile)
        assertEquals("multicast_waiter", ((a301["route"] as Map<*, *>).keys.single()).toString())
        assertEquals("tcp_zerocopy", ((issue["route"] as Map<*, *>).keys.single()).toString())
        assertEquals("select_stack", ((issue["fallback"] as Map<*, *>)["to"]).toString())
        assertEquals(46412800L, (dotted(a301, "offset.init_task") as Number).toLong())
        assertEquals(46126472L, (dotted(a301, "offset.init_cred") as Number).toLong())
        assertEquals(33486336L, (dotted(issue, "offset.init_task") as Number).toLong())
        assertEquals(33561192L, (dotted(issue, "offset.init_cred") as Number).toLong())
        println("CALLER_PROFILE_LAYER A301SO matched=8/8 (active route, five multicast values, two symbols); issue798 matched=6/6 (active/fallback routes, tcp/select values, two symbols)")

        val autoA301 = parseRustConf(File(fixtures, "caller-parity-oracle/a301-conf.stdout"))
        val autoIssue = parseRustConf(File(fixtures, "caller-parity-oracle/issue798-conf.stdout"))
        assertTrue(autoA301.keys.any { it.toString().startsWith("route.multicast_waiter.") })
        assertTrue(autoIssue.keys.any { it.toString().startsWith("route.select_stack.") })
        assertEquals(1L, autoIssue["route.select_stack.waiter_shift"])
        assertTrue(File(fixtures, "caller-parity-oracle/a301-analysis.stdout").readText().contains("suggested route         multicast_waiter (medium)"))
        assertTrue(File(fixtures, "caller-parity-oracle/issue798-analysis.stdout").readText().contains("suggested route         select_stack (high)"))
        println("ROUTE_POLICY A301=multicast_waiter; issue798=bundled tcp_zerocopy/select_stack, Rust-auto=select_stack; select-primary-image=NOT_RUN")
    }

    @Test fun mondrianNoBtfQueriesAllRustFactsButDoesNotBecomeAProfileOrRouteSupportResult() {
        val result = GhostLockKseCallerSimulator(profileLoader = ::loadProductionProfile).run(mondrian)
        assertEquals(mondrian.expectedImageSha256, result.imageSha256)
        assertEquals("Completed", result.analyzerTerminal)
        assertFalse("missing BTF rows must keep the candidate rejected", result.accepted)
        assertNull(result.hocon)
        assertNull(result.nativeDocumentSha256)

        val json = parse(File(fixtures, "mondrian-5.10.252/json.stdout"))
        val conf = parseRustConf(File(fixtures, "mondrian-5.10.252/multicast_waiter.stdout"))
        val structRows = result.fields.filter { it.path.startsWith("task_struct.") ||
            (it.path.startsWith("rust.struct_fields.") && ".attempt." !in it.path) || it.path == "rust.struct_fields.waiter_task" ||
            it.path == "rust.struct_fields.waiter_lock" }
        assertEquals("all 33 Rust struct_fields are requested", 33, structRows.size)
        assertTrue("Rust explicitly reports no BTF struct values", structRows.all { rustValue(json, conf, it.path) == null })
        assertTrue("KSE must not fabricate struct offsets without BTF", structRows.all { it.value == null })

        val symbols = result.fields.filter { it.path.startsWith("offset.") && it.path != "offset.empty_zero_page" }
        assertEquals("nine Rust symbols include the caller-derived logger slot separately", 8, symbols.size)
        var symbolMatched = 0
        var symbolMissing = 0
        symbols.forEach { field ->
            val expected = rustValue(json, conf, field.path)
            assertNotNull("Rust symbol oracle missing for ${field.path}", expected)
            assertEquals("${field.path} is a complete unique KSE symbol fact", "VALUE", field.state)
            assertTrue("${field.path} KSE report is complete", field.complete)
            assertEquals("${field.path} KSE report has one candidate", 1, field.candidateCount)
            assertEquals("${field.path} exact Rust numeric parity", expected, field.value)
            if (field.value == null) symbolMissing++
            else if (field.value == expected) symbolMatched++
        }
        val textBase = result.fields.single { it.path == "rust.kimage_text_base" }
        val expectedTextBase = rustValue(json, conf, "rust.kimage_text_base")
        assertEquals("_text base is a complete unique KSE fact", "VALUE", textBase.state)
        assertTrue(textBase.complete)
        assertEquals(1, textBase.candidateCount)
        assertEquals("_text base exact Rust numeric parity", expectedTextBase, textBase.value)
        assertEquals(8, symbolMatched)
        assertEquals(0, symbolMissing)
        val logger = result.fields.single { it.path == "rust.symbols.off_slide_loggers_0_1" }
        val loggerExpected = rustValue(json, conf, logger.path)
        assertEquals("caller-derived logger slot is complete and unique", "VALUE", logger.state)
        assertTrue(logger.complete)
        assertEquals(1, logger.candidateCount)
        assertEquals("Rust logger slot numeric parity", loggerExpected, logger.value)
        val loggerVerdict = when {
            logger.value == null -> "MISSING"
            logger.value == loggerExpected -> "MATCH"
            else -> "MISMATCH"
        }
        println("MONDRIAN_FACTS struct_expected=33 struct_null=33 symbol_expected=8 symbol_matched=$symbolMatched symbol_missing=$symbolMissing text_base=${textBase.value} logger_expected=$loggerExpected logger_observed=${logger.value} logger_verdict=$loggerVerdict active_route_test=NOT_APPLICABLE exact_profile=NOT_AVAILABLE forced_route_results=SERIALIZATION_ONLY")
        assertFalse("no exact 5.10.252 profile or supported route may be inferred", result.accepted)
        val analysis = File(fixtures, "mondrian-5.10.252/analysis.stdout").readText()
        assertTrue(analysis.contains("suggested route         multicast_waiter (medium)"))
        val forced = mapOf(
            "select_stack" to parseRustConf(File(fixtures, "mondrian-5.10.252/select_stack.stdout")),
            "tcp_zerocopy" to parseRustConf(File(fixtures, "mondrian-5.10.252/tcp_zerocopy.stdout")),
            "multicast_waiter" to parseRustConf(File(fixtures, "mondrian-5.10.252/multicast_waiter.stdout")),
        )
        assertEquals("NULL" to null, rustConfObservation(forced.getValue("select_stack"), "route.select_stack.waiter_shift"))
        assertEquals("NULL" to null, rustConfObservation(forced.getValue("tcp_zerocopy"), "route.tcp_zerocopy.compact_waiter"))
            assertEquals("VALUE" to 96L, rustConfObservation(forced.getValue("multicast_waiter"), "route.multicast_waiter.waiter_off"))
            assertEquals("VALUE" to 264L, rustConfObservation(forced.getValue("multicast_waiter"), "route.multicast_waiter.buffer_size"))
            assertEquals("NULL" to null, rustConfObservation(forced.getValue("multicast_waiter"), "route.multicast_waiter.task_offset"))
            assertEquals("NULL" to null, rustConfObservation(forced.getValue("multicast_waiter"), "route.multicast_waiter.lock_offset"))
        println("MONDRIAN_ROUTE rust_auto=multicast_waiter(medium) active_profile=NOT_AVAILABLE forced_routes=$forced classification=SERIALIZATION_ONLY")
    }

    @Test fun houjiUsesExactProfilePolicyAndComparesAllAvailableRustFactsWithoutInferringSupportedRoute() {
        val result = GhostLockKseCallerSimulator(profileLoader = ::loadProductionProfile).run(houji)
        assertEquals(houji.expectedImageSha256, result.imageSha256)
        assertEquals("Completed", result.analyzerTerminal)
        val json = parse(File(fixtures, "houji-os3.0.6.0-WNCMIXM/rust.json"))
        val rustConf = parseRustConf(File(fixtures, "houji-os3.0.6.0-WNCMIXM/rust-select-stack.conf"))
        val facts = result.fields.filter { field ->
            field.path.startsWith("task_struct.") || (field.path.startsWith("rust.struct_fields.") && ".attempt." !in field.path) ||
                field.path.startsWith("route.multicast_waiter.") || field.path.startsWith("offset.") ||
                field.path.startsWith("rust.symbols.") || field.path == "rust.kimage_text_base" ||
                field.path == "btf.cred.size"
        }
        var matched = 0
        var missing = 0
        var mismatch = 0
        val missingPaths = mutableListOf<String>()
        val mismatchPaths = mutableListOf<String>()
        facts.forEach { field ->
            if (field.path == "btf.cred.size") return@forEach // BTF type size is distinct from Rust raw btf_size.
            if (field.path == "rust.slide_loggers_base") return@forEach // Raw dependency of the Rust logger-slot derivation.
            val expected = rustValue(json, rustConf, field.path)
            if (expected == null) {
                assertNull("explicit Rust null is not numeric zero: ${field.path}", field.value)
            } else if (field.value == null) {
                missing++
                missingPaths += field.path
            } else if (field.value == expected) {
                matched++
            } else {
                mismatch++
                mismatchPaths += field.path
                println("HOUJI_FACT_MISMATCH ${field.path} KSE=${field.value} Rust=$expected state=${field.state}")
            }
        }
        assertEquals("Houji numeric KSE facts matching their Rust rows", 43, matched)
        assertEquals("Houji Rust values unavailable from KSE", 0, missing)
        assertEquals(listOf("rust.symbols.off_slide_loggers_0_1"), mismatchPaths)
        assertEquals(33368352L, result.fields.single {
            it.path == "rust.symbols.off_slide_loggers_0_1"
        }.value)
        assertEquals(33368344L, rustValue(json, rustConf, "rust.symbols.off_slide_loggers_0_1"))
        assertEquals(emptySet<String>(), missingPaths.toSet())
        val profile = loadProductionProfile(houji.productionProfile)
        val active = ((profile["route"] as Map<*, *>).keys.single()).toString()
        val fallback = ((profile["fallback"] as Map<*, *>)["to"]).toString()
        val analysis = File(fixtures, "houji-os3.0.6.0-WNCMIXM/rust-analysis.stdout.txt").readText()
        assertTrue(analysis.contains("suggested route         select_stack (high)"))
        assertTrue("Houji numeric fields complete; logger recipe delta is reported separately", result.accepted)
        assertNotNull("accepted Houji candidate produces HOCON", result.hocon)
        assertNotNull("accepted Houji candidate produces PRIV1", result.nativeDocumentSha256)
        assertEquals("tcp_zerocopy", active)
        assertEquals("select_stack", fallback)
        assertEquals(1L, ((profile["route"] as Map<*, *>).let { (it["tcp_zerocopy"] as Map<*, *>)["compact_waiter"] } as Number).toLong())
        assertEquals(1L, ((profile["fallback"] as Map<*, *>).let { (it["route"] as Map<*, *>).let { routes -> (routes["select_stack"] as Map<*, *>)["waiter_shift"] } } as Number).toLong())
        assertEquals(1L, ((parseRustConf(File(fixtures, "houji-os3.0.6.0-WNCMIXM/rust-select-stack.conf"))["route.select_stack.waiter_shift"]) as Number).toLong())
        assertEquals(1L, ((parseRustConf(File(fixtures, "houji-os3.0.6.0-WNCMIXM/rust-tcp_zerocopy.conf"))["route.tcp_zerocopy.compact_waiter"]) as Number).toLong())
        val forcedMulticast = parseRustConf(File(fixtures, "houji-os3.0.6.0-WNCMIXM/rust-multicast_waiter.conf"))
        assertEquals("NULL" to null, rustConfObservation(forcedMulticast, "route.multicast_waiter.waiter_off"))
        assertEquals("NULL" to null, rustConfObservation(forcedMulticast, "route.multicast_waiter.buffer_size"))
        assertEquals("NULL" to null, rustConfObservation(forcedMulticast, "route.multicast_waiter.task_offset"))
        assertEquals("NULL" to null, rustConfObservation(forcedMulticast, "route.multicast_waiter.lock_offset"))
        assertEquals("NULL" to null, rustConfObservation(forcedMulticast, "route.multicast_waiter.compact_waiter"))
        println("HOUJI_FACTS image=${houji.expectedImageSha256} compared=${facts.size - 1} matched=$matched missing=$missing missing_paths=$missingPaths mismatched=$mismatch mismatch_paths=$mismatchPaths btf_type_size=${result.fields.single { it.path == "btf.cred.size" }.value} rust_btf_bytes=${json["btf_size"]} pselect_waiter_shift=NOT_IMPLEMENTED_BY_KSE active_profile_route=$active fallback=$fallback rust_auto_recommendation=select_stack(high) simulator_candidate_accepted=${result.accepted} route_result=PROFILE_CONFIG_ONLY_DEVICE_SUPPORT=NOT_ESTABLISHED")
    }

    @Test fun sonyXperia5IvComparesCallerSymbolsWithMergedPr578Profile() {
        val result = GhostLockKseCallerSimulator(profileLoader = ::loadProductionProfile).run(sonyXperia5Iv)
        val oracle = File(fixtures, "sony-so54c-64.2.C.2.268/rust-remote-main-oracle-ca9ff828")
        val rustJson = parse(File(oracle, "json.stdout"))
        val rustAutoConf = parseRustConf(File(oracle, "conf-auto.stdout"))
        val rustSelectConf = parseRustConf(File(oracle, "conf-select-stack.stdout"))
        val rustTcpConf = parseRustConf(File(oracle, "conf-tcp-zerocopy.stdout"))
        val rustMulticastConf = parseRustConf(File(oracle, "conf-multicast-waiter.stdout"))
        val rustAnalysis = File(oracle, "analysis.stdout").readText()
        val oracleManifest = File(oracle, "manifest.txt").readText()
        assertTrue(oracleManifest.contains("ca9ff828009997a5454f426820ade5e201e01433"))
        assertTrue(oracleManifest.contains("ff6b2b6849509feeb4ff5052708032eb9065bb48551a1bced966e5003dcfb02c"))
        assertTrue(oracleManifest.contains(sonyXperia5Iv.expectedImageSha256))
        listOf("json", "analysis", "conf-auto", "conf-select-stack", "conf-tcp-zerocopy", "conf-multicast-waiter")
            .forEach { stem -> assertEquals("$stem exit status", "0", File(oracle, "$stem.exit").readText().trim()) }
        assertEquals(sonyXperia5Iv.expectedImageSha256, result.imageSha256)
        assertEquals("5.10.236-android12-9-00014-gb97c62c4e7d1-ab13436420", rustJson["release"])
        assertEquals(rustJson["release"], rustAutoConf["release"])
        assertEquals("Completed", result.analyzerTerminal)

        // Every non-null Rust numeric BTF row is sent through the real KSE
        // caller. This image has no embedded BTF, so these rows must stay
        // explicitly unavailable rather than being filled from the bundled
        // profile or a neighboring kernel.
        val btfRows = result.fields.filter { field ->
            field.path.startsWith("task_struct.") ||
                (field.path.startsWith("rust.struct_fields.") && ".attempt." !in field.path) ||
                field.path == "btf.cred.size"
        }
        val expectedBtfNumbers = btfRows.filter { rustValue(rustJson, rustAutoConf, it.path) != null }
        val btfUnavailable = btfRows.filter { it.value == null }
        assertEquals("Sony Rust emits no numeric struct/BTF oracle rows", 0, expectedBtfNumbers.size)
        assertEquals("all requested BTF facts remain unavailable", btfRows.size, btfUnavailable.size)
        assertTrue(btfRows.all { it.value == null })
        assertTrue("KSE did not report a usable BTF value", btfRows.all { it.state != "VALUE" })
        assertTrue("Rust confirms the image has no embedded BTF", rustAnalysis.contains("no embedded BTF"))

        // PR #578's merged Sony profile is the formal numeric oracle. The
        // image release matches the profile's uname-r, but #578 did not publish
        // an image hash, so this does not assert firmware-image identity.
        val symbolRows = result.fields.filter { it.path.startsWith("offset.") ||
            it.path == "rust.symbols.off_slide_loggers_0_1" }
        val pr578Symbols = mapOf(
            "offset.init_task" to 41533056L,
            "offset.init_cred" to 41618016L,
            "offset.empty_zero_page" to 43573248L,
            "offset.root_task_group" to 43593792L,
            "offset.selinux_enforcing" to 44313488L,
            "offset.selinux_blob_sizes" to 36659776L,
            "offset.security_hook_heads" to 36658088L,
            "offset.slide_nfulnl_logger" to 41489208L,
            "rust.symbols.off_slide_loggers_0_1" to 41489000L,
            "offset.slide_boot_id" to 44440509L,
        )
        val actualSymbols = symbolRows.mapNotNull { field -> field.value?.let { field.path to it } }.toMap()
        val rawKseLoggersBase = requireNotNull(result.fields.single {
            it.path == "rust.slide_loggers_base"
        }.value)
        val callerLoggerSlot = requireNotNull(actualSymbols["rust.symbols.off_slide_loggers_0_1"])
        assertEquals("PR #578 logger slot is raw KSE base plus 8",
            pr578Symbols.getValue("rust.symbols.off_slide_loggers_0_1"), rawKseLoggersBase + 8L)
        assertEquals("Sony caller uses PR #578 and same-image PR #721 logger slot (raw + 8)",
            rawKseLoggersBase + 8L, callerLoggerSlot)
        val loadedSonyProfile = flattenHocon(loadProductionProfile(sonyXperia5Iv.productionProfile))
        val profilePathByCallerPath = pr578Symbols.keys.associateWith { path ->
            if (path == "rust.symbols.off_slide_loggers_0_1") "offset.slide_loggers_0_1" else path
        }
        val bundledProfileMismatches = pr578Symbols.mapNotNull { (callerPath, expected) ->
            val profilePath = profilePathByCallerPath.getValue(callerPath)
            val actual = (loadedSonyProfile[profilePath] as? Number)?.toLong()
            if (actual == expected) null else "$callerPath -> $profilePath expected=$expected actual=$actual"
        }
        assertEquals("loaded Sony profile contains every PR #578 symbol oracle mapping",
            profilePathByCallerPath.values.toSet(),
            loadedSonyProfile.keys.intersect(profilePathByCallerPath.values.toSet()))
        assertTrue("all mapped bundled Sony profile symbols match PR #578: $bundledProfileMismatches",
            bundledProfileMismatches.isEmpty())
        val profileSymbolMismatches = pr578Symbols.mapNotNull { (path, expected) ->
            val actual = actualSymbols[path]
            if (actual == expected) null else "$path expected=$expected actual=$actual"
        }
        assertEquals("KSE caller exposes every numeric symbol in merged PR #578", pr578Symbols.keys,
            actualSymbols.keys.intersect(pr578Symbols.keys))
        assertTrue("all Sony caller symbols match merged PR #578 profile: $profileSymbolMismatches",
            profileSymbolMismatches.isEmpty())

        // Upstream Rust remote/main is retained only to measure automation
        // coverage; its values are not the expected-value oracle.
        val rustAutomationFacts = pr578Symbols.keys.mapNotNull { path ->
            rustValue(rustJson, rustAutoConf, path)?.let { path to it }
        }.toMap()
        val rustAutomationMismatches = pr578Symbols.mapNotNull { (path, expected) ->
            rustAutomationFacts[path]?.let { actual ->
                if (actual == expected) null else "$path PR578=$expected rust_remote_main=$actual"
            }
        }
        assertEquals("old Rust remote/main retains the logger +8 delta", listOf(
            "rust.symbols.off_slide_loggers_0_1 PR578=41489000 rust_remote_main=41489008"),
            rustAutomationMismatches)

        val profile = loadProductionProfile(sonyXperia5Iv.productionProfile).asValueMap()!!
        assertEquals("select_stack", ((profile["route"] as Map<*, *>).keys.single()).toString())
        assertEquals("none", (profile["fallback"] as Map<*, *>)["to"])
        val selectPolicy = (profile["route"] as Map<*, *>)["select_stack"] as Map<*, *>
        assertEquals(-2L, (selectPolicy["waiter_shift"] as Number).toLong())
        assertTrue("Rust auto CONF serializes multicast route fields", rustAutoConf.containsKey("route.multicast_waiter.waiter_off"))
        assertFalse("Rust auto CONF does not serialize select route fields", rustAutoConf.containsKey("route.select_stack.waiter_shift"))
        assertFalse("Rust auto CONF does not serialize TCP route fields", rustAutoConf.containsKey("route.tcp_zerocopy.compact_waiter"))
        assertEquals("NULL" to null, rustConfObservation(rustSelectConf, "route.select_stack.waiter_shift"))
        assertEquals("NULL" to null, rustConfObservation(rustTcpConf, "route.tcp_zerocopy.compact_waiter"))
        assertEquals("VALUE" to 336L, rustConfObservation(rustMulticastConf, "route.multicast_waiter.waiter_off"))
        assertEquals("VALUE" to 264L, rustConfObservation(rustMulticastConf, "route.multicast_waiter.buffer_size"))
        assertEquals("NULL" to null, rustConfObservation(rustMulticastConf, "route.multicast_waiter.task_offset"))
        assertEquals("NULL" to null, rustConfObservation(rustMulticastConf, "route.multicast_waiter.lock_offset"))
        assertEquals("VALUE" to 1L, rustConfObservation(rustMulticastConf, "route.multicast_waiter.compact_waiter"))
        assertEquals("multicast_waiter (medium)", Regex("suggested route\\s+(.+)").find(rustAnalysis)?.groupValues?.get(1)?.trim())
        assertNull("KSE does not implement physical-load extraction", rustJson["kernel_phys_load"])
        assertNull("KSE does not implement select waiter-shift derivation", rustJson["pselect_waiter_shift"])
        assertTrue("Rust did not derive the select waiter chain", rustAnalysis.contains("pselect chain           not attempted (no embedded BTF)"))
        assertFalse("missing required BTF facts reject the candidate", result.accepted)
        assertNull("rejected candidate emits no HOCON", result.hocon)
        assertNull("rejected candidate emits no PRIV1", result.nativeDocumentSha256)
        // Serialize the existing production policy as HOCON and PRIV1. This
        // does not equate Rust's auto multicast suggestion with that policy.
        assertEquals(normalizeHocon(profile), normalizeHocon(HoconSupport.parseValue(HoconSupport.render(profile))))
        val activeProfile = requireNotNull(Profile.fromValueMap(
            release = profile["release"].toString(),
            route = org.lsposed.lsprivilege.data.route.RouteKind.fromToken("select_stack"),
            fallbackTo = org.lsposed.lsprivilege.data.route.RouteKind.fromToken("none"),
        ) { path -> org.lsposed.lsprivilege.data.profile.ProfileResolver.nativeValue(profile, "select_stack", "none", path) })
        val decoded = requireNotNull(Profile.fromBinary(activeProfile.toBinary()))
        assertEquals("select_stack", decoded.route.token)
        assertEquals(-2, decoded.pselectWaiterShift?.toInt())
        assertNull(decoded.fallback)
        println("SONY_XPERIA5IV image=${result.imageSha256} uname_release=${rustJson["release"]} firmware_identity_to_PR578=UNVERIFIED PR578_numeric_symbols=${pr578Symbols.size} PR578_profile_matches=${pr578Symbols.size - profileSymbolMismatches.size} PR578_profile_mismatches=$profileSymbolMismatches raw_KSE_loggers_base=$rawKseLoggersBase PR578_loggers_slot=${pr578Symbols["rust.symbols.off_slide_loggers_0_1"]} caller_loggers_slot=$callerLoggerSlot caller_recipe=raw_plus_8 Rust_remote_main_automation_coverage=${rustAutomationFacts.size}/${pr578Symbols.size} Rust_remote_main_diagnostic_mismatches=$rustAutomationMismatches BTF_rows=${btfRows.size} BTF_numeric_expected=${expectedBtfNumbers.size} BTF_unavailable=${btfUnavailable.size} Rust_auto=multicast_waiter/medium GhostLock_profile=select_stack/-2 forced_routes=serialization_only active_HOCON=roundtrip active_PRIV1=roundtrip candidate_accepted=${result.accepted} physical_load=NOT_IMPLEMENTED device_support=NOT_ESTABLISHED")
    }

    private fun classifyInventoryRow(row: Map<*, *>): String {
        if (row["kind"] == "command" || row["kind"] == "line") return "DIAGNOSTIC"
        val path = row["path"].toString()
        val presence = row["presence"].toString()
        val mode = row["mode"].toString()
        val image = row["image"].toString()
        if (presence == "OMITTED") return "NOT_APPLICABLE"
        if (presence == "NULL") return "UNAVAILABLE"
        if (mode == "json") return when {
            path.startsWith("struct_fields.") -> "KSE_QUERY"
            path.startsWith("symbols.off_slide_loggers_0_1") -> "CALLER_DERIVED"
            path.startsWith("symbols.") -> "KSE_QUERY"
            path == "kimage_text_base" -> "KSE_QUERY"
            path == "kernel_phys_load" -> "NOT_IMPLEMENTED"
            path == "pselect_waiter_shift" -> "NOT_IMPLEMENTED"
            path == "compact_waiter" -> "FIXED_POLICY"
            path == "mm_struct_sz" -> "RUNTIME_REQUIRED"
            path == "btf_size" -> "UNAVAILABLE"
            path == "release" -> "FIXED_POLICY"
            else -> error("unclassified JSON inventory field: $row")
        }
        if (mode == "conf") return when {
            path == "offset.slide_loggers_0_1" -> "CALLER_DERIVED"
            path.startsWith("task_struct.") || path.startsWith("offset.") -> "KSE_QUERY"
            path == "route.multicast_waiter.task_offset" || path == "route.multicast_waiter.lock_offset" -> "KSE_QUERY"
            path.endsWith("waiter_off") || path.endsWith("waiter_shift") -> "NOT_IMPLEMENTED"
            path.endsWith("buffer_size") || path.endsWith("compact_waiter") -> "FIXED_POLICY"
            path == "cred.copy_size" -> if (image == "a301") "KSE_QUERY" else "FIXED_POLICY"
            path == "cred.usage_value" -> "FIXED_POLICY"
            path.startsWith("cred.") -> if (image == "a301") "CALLER_DERIVED" else "FIXED_POLICY"
            path == "kernel_phys_load" || path == "kernel_phys_offset" -> "RUNTIME_REQUIRED"
            path == "kernelsnitch.mm_struct_sz" -> "RUNTIME_REQUIRED"
            path.startsWith("kernelsnitch.") -> "FIXED_POLICY"
            path == "release" || path == "kernel_major" || path == "schema_version" ||
                path == "recommend_shizuku" || path == "fallback.to" -> "FIXED_POLICY"
            else -> error("unclassified CONF inventory field: $row")
        }
        error("inventory row has no classification rule: $row")
    }

    private fun assertInventoryFieldsReplayedFromSources(rows: List<Map<*, *>>, additional: Boolean) {
        rows.forEach { row ->
            val image = row["image"].toString()
            val mode = row["mode"].toString()
            val path = row["path"].toString()
            val source = inventoryFieldSource(row, additional)
            assertTrue("frozen field source missing for $image/$mode/$path: ${source.path}", source.isFile)
            val values = if (mode == "json") flattenInventoryAny(parse(source)) else parseRustConf(source)
            val (expectedPresence, expectedValue) = inventoryObservation(values, path)
            assertEquals("source-replayed presence $image/$mode/$path from ${source.name}",
                expectedPresence, row["presence"])
            assertEquals("source-replayed value $image/$mode/$path from ${source.name}",
                normalizeInventoryValue(expectedValue), normalizeInventoryValue(row["value"]))

            val ownership = classifyInventoryRow(row)
            val comparisonTerminal = when (ownership) {
                "KSE_QUERY", "CALLER_DERIVED" -> "SOURCE_ROW_REPLAY_ONLY"
                else -> "NO_EQUALITY_CLAIM"
            }
            assertEquals("inventory comparison terminal $image/$mode/$path",
                comparisonTerminal, inventoryComparisonTerminal(ownership))
        }
    }

    private fun inventoryComparisonTerminal(ownership: String): String = when (ownership) {
        "KSE_QUERY", "CALLER_DERIVED" -> "SOURCE_ROW_REPLAY_ONLY"
        else -> "NO_EQUALITY_CLAIM"
    }

    private fun assertAllAdditionalForcedRouteMatrices(rows: List<Map<*, *>>) {
        val routeFields = listOf(
            "select_stack.waiter_shift", "tcp_zerocopy.compact_waiter",
            "multicast_waiter.waiter_off", "multicast_waiter.buffer_size",
            "multicast_waiter.task_offset", "multicast_waiter.lock_offset",
            "multicast_waiter.compact_waiter",
        )
        val omitted = routeFields.associateWith { "OMITTED" to null }
        val expectations = mapOf(
            ("mondrian-5.10.252" to "select_stack") to ForcedRouteExpectation(
                omitted + ("select_stack.waiter_shift" to ("NULL" to null)), "select_stack.stdout"),
            ("mondrian-5.10.252" to "tcp_zerocopy") to ForcedRouteExpectation(
                omitted + ("tcp_zerocopy.compact_waiter" to ("NULL" to null)), "tcp_zerocopy.stdout"),
            ("mondrian-5.10.252" to "multicast_waiter") to ForcedRouteExpectation(omitted + mapOf(
                "multicast_waiter.waiter_off" to ("VALUE" to 96L),
                "multicast_waiter.buffer_size" to ("VALUE" to 264L),
                "multicast_waiter.task_offset" to ("NULL" to null),
                "multicast_waiter.lock_offset" to ("NULL" to null),
                "multicast_waiter.compact_waiter" to ("VALUE" to 1L),
            ), "multicast_waiter.stdout"),
            ("houji-os3.0.6.0-WNCMIXM" to "select_stack") to ForcedRouteExpectation(
                omitted + ("select_stack.waiter_shift" to ("VALUE" to 1L)), "rust-select_stack.conf"),
            ("houji-os3.0.6.0-WNCMIXM" to "tcp_zerocopy") to ForcedRouteExpectation(
                omitted + ("tcp_zerocopy.compact_waiter" to ("VALUE" to 1L)), "rust-tcp_zerocopy.conf"),
            ("houji-os3.0.6.0-WNCMIXM" to "multicast_waiter") to ForcedRouteExpectation(omitted + mapOf(
                "multicast_waiter.waiter_off" to ("NULL" to null),
                "multicast_waiter.buffer_size" to ("NULL" to null),
                "multicast_waiter.task_offset" to ("NULL" to null),
                "multicast_waiter.lock_offset" to ("NULL" to null),
                "multicast_waiter.compact_waiter" to ("NULL" to null),
            ), "rust-multicast_waiter.conf"),
            ("dada-os3.0.307.0-WOCCNXM" to "select_stack") to ForcedRouteExpectation(
                omitted + ("select_stack.waiter_shift" to ("VALUE" to -2L)), "rust-select_stack.conf"),
            ("dada-os3.0.307.0-WOCCNXM" to "tcp_zerocopy") to ForcedRouteExpectation(
                omitted + ("tcp_zerocopy.compact_waiter" to ("NULL" to null)), "rust-tcp_zerocopy.conf"),
            ("dada-os3.0.307.0-WOCCNXM" to "multicast_waiter") to ForcedRouteExpectation(omitted + mapOf(
                "multicast_waiter.waiter_off" to ("NULL" to null),
                "multicast_waiter.buffer_size" to ("NULL" to null),
                "multicast_waiter.task_offset" to ("NULL" to null),
                "multicast_waiter.lock_offset" to ("NULL" to null),
                "multicast_waiter.compact_waiter" to ("NULL" to null),
            ), "rust-multicast_waiter.conf"),
            ("muyu-os3.0.302.0-WOYCNXM" to "select_stack") to ForcedRouteExpectation(
                omitted + ("select_stack.waiter_shift" to ("VALUE" to 1L)), "select_stack-conf.stdout"),
            ("muyu-os3.0.302.0-WOYCNXM" to "tcp_zerocopy") to ForcedRouteExpectation(
                omitted + ("tcp_zerocopy.compact_waiter" to ("VALUE" to 1L)), "tcp_zerocopy-conf.stdout"),
            ("muyu-os3.0.302.0-WOYCNXM" to "multicast_waiter") to ForcedRouteExpectation(omitted + mapOf(
                "multicast_waiter.waiter_off" to ("NULL" to null),
                "multicast_waiter.buffer_size" to ("NULL" to null),
                "multicast_waiter.task_offset" to ("NULL" to null),
                "multicast_waiter.lock_offset" to ("NULL" to null),
                "multicast_waiter.compact_waiter" to ("NULL" to null),
            ), "multicast_waiter-conf.stdout"),
        )
        expectations.forEach { (key, expected) ->
            val image = key.first
            val route = key.second
            val fields = expected.fields
            val sourceName = expected.fileName
            val conf = parseRustConf(additionalForcedConfFile(image, sourceName))
            val observed = routeFields.associateWith { rustConfObservation(conf, "route.$it") }
            assertEquals("${image}/$route exact seven-field presence/value matrix from $sourceName", fields, observed)
            val ledgerRows = rows.filter {
                it["image"] == image && it["kind"] == "field" && it["mode"] == "conf" &&
                    it["invocation"] == "forced-route" && it["forced_route"] == route &&
                    it["path"].toString().startsWith("route.")
            }
            assertEquals("${image}/$route route field ledger has all seven canonical keys", 7, ledgerRows.size)
            ledgerRows.forEach { row ->
                val localPath = row["path"].toString().removePrefix("route.")
                assertEquals("${image}/$route/$localPath inventory presence", fields.getValue(localPath).first, row["presence"])
                assertEquals("${image}/$route/$localPath inventory value",
                    fields.getValue(localPath).second, normalizeInventoryValue(row["value"]))
            }
        }
    }

    private fun assertCanonicalRouteUniverse(raw: List<*>) {
        val expected = setOf(
            "route.select_stack.waiter_shift", "route.tcp_zerocopy.compact_waiter",
            "route.multicast_waiter.waiter_off", "route.multicast_waiter.buffer_size",
            "route.multicast_waiter.task_offset", "route.multicast_waiter.lock_offset",
            "route.multicast_waiter.compact_waiter",
        )
        assertEquals("inventory header uses canonical route paths", expected, raw.map { it.toString() }.toSet())
    }

    private fun assertNoUnprefixedRouteFields(rows: List<Map<*, *>>) {
        val unprefixed = setOf(
            "select_stack.waiter_shift", "tcp_zerocopy.compact_waiter",
            "multicast_waiter.waiter_off", "multicast_waiter.buffer_size",
            "multicast_waiter.task_offset", "multicast_waiter.lock_offset",
            "multicast_waiter.compact_waiter",
        )
        rows.filter { it["mode"] == "conf" }.forEach { row ->
            assertFalse("CONF ledger path lacks canonical route prefix: $row",
                row["path"].toString() in unprefixed)
        }
    }

    private fun assertForcedRouteInventoryRows(
        rows: List<Map<*, *>>,
        image: String,
        route: String,
        invocation: String,
        expected: Map<String, Pair<String, Any?>>,
    ) {
        val selected = rows.filter {
            it["kind"] == "field" && it["mode"] == "conf" && it["invocation"] == invocation &&
                it["image"] == image && it["forced_route"] == route && it["path"].toString().startsWith("route.")
        }
        assertEquals("$image/$route has exactly seven canonical route field rows", 7, selected.size)
        assertEquals("$image/$route route path set", expected.keys.map { "route.$it" }.toSet(),
            selected.map { it["path"].toString() }.toSet())
        selected.forEach { row ->
            val localPath = row["path"].toString().removePrefix("route.")
            assertEquals("$image/$route/$localPath presence", expected.getValue(localPath).first, row["presence"])
            assertEquals("$image/$route/$localPath value", expected.getValue(localPath).second,
                normalizeInventoryValue(row["value"]))
        }
    }

    private fun additionalForcedConfFile(image: String, filename: String): File {
        val directory = if (image.startsWith("muyu-")) "$image/rust-extractor-oracle" else image
        return File(fixtures, "$directory/$filename")
    }

    private fun inventoryFieldSource(row: Map<*, *>, additional: Boolean): File {
        val image = row["image"].toString()
        val mode = row["mode"].toString()
        val invocation = row["invocation"]?.toString()
        val forcedRoute = row["forced_route"]?.toString()
        if (!additional) {
            val expanded = invocation != null
            val directory = if (expanded) "caller-parity-oracle-expanded" else "caller-parity-oracle"
            val filename = when {
                mode == "json" && expanded -> "$image-json.stdout"
                mode == "json" -> "$image-json.stdout"
                forcedRoute != null -> "$image-$forcedRoute-conf.stdout"
                else -> "$image-conf.stdout"
            }
            return File(fixtures, "$directory/$filename")
        }
        val folder = when {
            image.startsWith("muyu-") -> File(fixtures, "$image/rust-extractor-oracle")
            else -> File(fixtures, image)
        }
        val filename = when {
            mode == "json" -> when (image) {
                "houji-os3.0.6.0-WNCMIXM" -> "rust.json"
                "dada-os3.0.307.0-WOCCNXM" -> "rust-json.stdout"
                else -> "json.stdout"
            }
            forcedRoute == null -> error("additional CONF row has no forced route: $row")
            image == "mondrian-5.10.252" -> "$forcedRoute.stdout"
            image == "houji-os3.0.6.0-WNCMIXM" -> "rust-$forcedRoute.conf"
            image == "dada-os3.0.307.0-WOCCNXM" -> "rust-$forcedRoute.conf"
            else -> "$forcedRoute-conf.stdout"
        }
        return File(folder, filename)
    }

    private fun inventoryObservation(values: Map<*, *>, path: String): Pair<String, Any?> = when {
        !values.containsKey(path) -> "OMITTED" to null
        values[path] == null -> "NULL" to null
        (values[path] as? Number)?.toLong() == 0L -> "ZERO" to normalizeInventoryValue(values[path])
        else -> "VALUE" to normalizeInventoryValue(values[path])
    }

    private fun normalizeInventoryValue(value: Any?): Any? = if (value is Number) value.toLong() else value

    private fun flattenInventoryAny(root: Map<*, *>, prefix: String = ""): Map<String, Any?> = buildMap {
        root.forEach { (key, value) ->
            val path = if (prefix.isEmpty()) key.toString() else "$prefix.$key"
            if (value is Map<*, *>) putAll(flattenInventoryAny(value, path)) else put(path, value)
        }
    }

    private fun dotted(root: Map<*, *>, path: String): Any? = path.split('.').fold(root as Any?) { value, key ->
        (value as? Map<*, *>)?.get(key)
    }

    private fun rustConfObservation(conf: Map<*, *>, path: String): Pair<String, Any?> = when {
        !conf.containsKey(path) -> "OMITTED" to null
        conf[path] == null -> "NULL" to null
        (conf[path] as? Number)?.toLong() == 0L -> "ZERO" to (conf[path] as Number).toLong()
        else -> "VALUE" to ((conf[path] as? Number)?.toLong() ?: conf[path])
    }

    private fun assertAcceptedActiveRouteProjection(
        result: GhostLockKseCallerSimulator.Result,
        route: String,
        independentRustConf: Map<*, *>,
        activePaths: List<String>,
    ) {
        assertTrue("$route candidate accepted", result.accepted)
        val hocon = HoconSupport.parseValue(requireNotNull(result.hocon)) as Map<*, *>
        assertEquals(route, ((hocon["route"] as Map<*, *>).keys.single()).toString())
        activePaths.forEach { path ->
            val expected = requireNotNull(independentValue(independentRustConf, path)) { "missing independent Rust field $path" }
            assertEquals("$path is emitted in candidate HOCON", "VALUE" to (expected as Number).toLong(),
                rustConfObservation(flattenHocon(hocon), path))
        }
        val bytes = requireNotNull(result.nativeDocumentBytes)
        assertEquals("stored PRIV1 hash", result.nativeDocumentSha256, sha256(bytes))
        val decoded = requireNotNull(Profile.fromBinary(bytes))
        assertEquals("PRIV1 active route", route, decoded.route.token)
        activePaths.forEach { path ->
            val expected = (independentValue(independentRustConf, path) as Number).toLong()
            val actual = when (path) {
                "route.multicast_waiter.waiter_off" -> decoded.multicast.waiterOff?.toLong()
                "route.multicast_waiter.buffer_size" -> decoded.multicast.bufferSize?.toLong()
                "route.multicast_waiter.task_offset" -> decoded.multicast.taskOffset?.toLong()
                "route.multicast_waiter.lock_offset" -> decoded.multicast.lockOffset?.toLong()
                "route.select_stack.waiter_shift" -> decoded.pselectWaiterShift?.toLong()
                "route.multicast_waiter.compact_waiter" -> if (decoded.compactWaiter) 1L else 0L
                "route.tcp_zerocopy.compact_waiter" -> if (decoded.compactWaiter) 1L else 0L
                else -> error("no PRIV1 assertion for active route field $path")
            }
            assertEquals("$path retains Rust expected value in PRIV1", expected, actual)
        }
    }

    private fun independentValue(source: Map<*, *>, path: String): Any? =
        if (source.containsKey(path)) source[path] else dotted(source, path)

    private fun flattenHocon(root: Map<*, *>): Map<String, Any?> {
        val result = linkedMapOf<String, Any?>()
        fun visit(value: Any?, prefix: String) {
            if (value is Map<*, *>) value.forEach { (key, child) ->
                visit(child, if (prefix.isEmpty()) key.toString() else "$prefix.${key.toString()}")
            } else result[prefix] = value
        }
        visit(root, "")
        return result
    }

    private fun parseRustConf(file: File): Map<*, *> {
        val values = linkedMapOf<String, Any?>()
        val stack = mutableListOf<String>()
        for (line in file.readLines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            if (trimmed == "}") {
                if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                continue
            }
            if (trimmed.endsWith("{")) {
                val name = trimmed.removeSuffix("{").trim()
                stack += name
                continue
            }
            val split = trimmed.split("=", limit = 2)
            if (split.size != 2) continue
            val key = split[0].trim()
            val raw = split[1].trim()
            val value: Any? = when {
                raw == "null" -> null
                raw.startsWith("\"") && raw.endsWith("\"") -> raw.substring(1, raw.length - 1)
                else -> raw.toLongOrNull() ?: raw
            }
            values[(stack + key).joinToString(".")] = value
        }
        return values
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    private fun identity(loader: ClassLoader, resource: String): Map<*, *> {
        val stream = requireNotNull(loader.getResourceAsStream(resource)) { "missing staged identity $resource" }
        return HoconSupport.parseValue(stream.bufferedReader().use { it.readText() }) as? Map<*, *>
            ?: error("identity is not an object: $resource")
    }

    private fun parse(file: File): Map<*, *> = HoconSupport.parseValue(file.readText()) as? Map<*, *>
        ?: error("could not parse ${file.absolutePath}")

    private fun loadProductionProfile(file: File): Map<*, *> {
        val expanded = AssetConfigLoader(context).load("kernel_profiles/${file.name}")
        return HoconSupport.parseValue(expanded) as? Map<*, *>
            ?: error("production profile did not resolve through AssetConfigLoader: ${file.absolutePath}")
    }

    private fun syntheticOutcome(
        request: AnalysisRequest,
        conflictOrIncompletePath: String?,
        specialState: FactState?,
        conflictingWaiterAliases: Boolean = false,
    ): ExtractionOutcome<CombinedFactReport> {
        val producer = ExtractorBuildIdentity(
            DistributionKind.LOCAL, "test:caller-parity", "0.1.0-test", null, SourceTreeState.UNKNOWN,
        )
        val queries = request.queries()
        val reports = listOf(ProviderKind.BTF, ProviderKind.SYMBOL, ProviderKind.STATIC_DATA).map { kind ->
            val attempt = ProviderAttempt(kind, ProviderTerminalState.COMPLETED,
                StableCode("fixture.${kind.name.lowercase()}.completed"), producer, emptyList())
            val sources = mutableListOf<SourceAttempt>()
            val entries = queries.map { query ->
                if (providerFor(query) != kind) {
                    @Suppress("UNCHECKED_CAST")
                    return@map FactEntry(query as FactQuery<FactValue>,
                        FactResult(FactState.UNSUPPORTED, false, emptyList(), emptyList(), emptyList()))
                }
                val path = (query as? FactQuery.MemberOffset)?.let { member ->
                    if (member.typeName() == "task_struct" && member.memberPath() == listOf("prio")) "task_struct.prio" else null
                }
                val special = path == conflictOrIncompletePath && specialState != null
                val result = if (special) {
                    val source = SourceAttempt(query.scope(), SourceKind.RAW_BTF, DetectedFormat.RAW_BTF,
                        SourceState.READY, StableCode("fixture.source.ready"), UInt64.fromBits(64), attempt)
                    sources += source
                    val evidence = CandidateEvidence(query.factKind(), EvidenceMethod.forQuery(kind, query), source,
                        EvidenceLocation.ArtifactByteRange(UInt64.fromBits(8), UInt64.fromBits(4)), emptyList())
                    @Suppress("UNCHECKED_CAST")
                    val values = if (specialState == FactState.CONFLICT) listOf(8L, 16L) else listOf(8L)
                    val candidates = values.map { bits ->
                        val value = FactValue.OffsetValue(UInt64.fromBits(bits), OffsetBase.STRUCT_MEMBER)
                        ValueCandidate(value, VerificationLevel.SINGLE_SOURCE, true, listOf(evidence))
                    }
                    FactResult(specialState!!, specialState != FactState.VALUE,
                        candidates, emptyList(), emptyList()) as FactResult<FactValue>
                } else {
                    val sourceKind = if (kind == ProviderKind.SYMBOL) SourceKind.SYSTEM_MAP else SourceKind.RAW_BTF
                    val format = if (kind == ProviderKind.SYMBOL) DetectedFormat.SYMBOL_TEXT else DetectedFormat.RAW_BTF
                    val source = SourceAttempt(query.scope(), sourceKind, format, SourceState.READY,
                        StableCode("fixture.source.ready"), UInt64.fromBits(64), attempt)
                    sources += source
                    val evidence = CandidateEvidence(query.factKind(), EvidenceMethod.forQuery(kind, query), source,
                        EvidenceLocation.ArtifactByteRange(UInt64.fromBits(8), UInt64.fromBits(4)), emptyList())
                    val value: FactValue = when (query) {
                        is FactQuery.SymbolLookup -> FactValue.AddressValue(UInt64.fromBits(1), query.addressSpace())
                        is FactQuery.MemberOffset -> FactValue.OffsetValue(UInt64.fromBits(
                            if (conflictingWaiterAliases && query.typeName() == "rt_mutex_waiter" &&
                                query.memberPath() in listOf(listOf("pi_tree"), listOf("pi_tree_entry"))) {
                                if (query.memberPath() == listOf("pi_tree")) 8 else 16
                            } else 1), OffsetBase.STRUCT_MEMBER)
                        is FactQuery.TypeSize -> FactValue.OffsetValue(UInt64.fromBits(1), OffsetBase.TYPE_SIZE)
                        else -> error("synthetic report does not implement ${query.factKind()}")
                    }
                    val candidate = ValueCandidate(value, VerificationLevel.SINGLE_SOURCE, true, listOf(evidence))
                    FactResult(FactState.VALUE, true, listOf(candidate), emptyList(), emptyList())
                }
                @Suppress("UNCHECKED_CAST")
                FactEntry(query as FactQuery<FactValue>, result as FactResult<FactValue>)
            }
            ProviderFactReport(request, producer, kind, entries, sources, attempt)
        }
        return ExtractionOutcome.Completed(CombinedFactReport.merge(request, producer, reports))
    }

    private fun providerFor(query: FactQuery<*>): ProviderKind = when (query.factKind()) {
        FactKind.SYMBOL_LOOKUP, FactKind.SYMBOL_NEIGHBOR -> ProviderKind.SYMBOL
        FactKind.INITIALIZED_OBJECT -> ProviderKind.STATIC_DATA
        else -> ProviderKind.BTF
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

    private fun rustValue(json: Map<*, *>, conf: Map<*, *>, path: String): Long? {
        val jsonPath = when (path) {
            "cred.copy_size" -> null
            "rust.struct_fields.cred_uid" -> "struct_fields.cred_uid"
            "rust.struct_fields.cred_securebits" -> "struct_fields.cred_securebits"
            "rust.struct_fields.cred_caps" -> "struct_fields.cred_caps"
            "rust.struct_fields.cred_security" -> "struct_fields.cred_security"
            "rust.struct_fields.seccomp_mode" -> "struct_fields.seccomp_mode"
            "rust.struct_fields.seccomp_filter_count" -> "struct_fields.seccomp_filter_count"
            "rust.struct_fields.seccomp_filter" -> "struct_fields.seccomp_filter"
            "rust.struct_fields.waiter_pi_tree" -> "struct_fields.waiter_pi_tree"
            "rust.struct_fields.waiter_tree" -> "struct_fields.waiter_tree"
            "rust.struct_fields.waiter_task" -> "struct_fields.waiter_task"
            "rust.struct_fields.waiter_lock" -> "struct_fields.waiter_lock"
            "rust.struct_fields.waiter_wake_state" -> "struct_fields.waiter_wake_state"
            "rust.struct_fields.waiter_ww_ctx" -> "struct_fields.waiter_ww_ctx"
            "rust.struct_fields.struct_page_size" -> "struct_fields.struct_page_size"
            "rust.struct_fields.struct_page_compound_head" -> "struct_fields.struct_page_compound_head"
            "rust.struct_fields.struct_page_type" -> "struct_fields.struct_page_type"
            "rust.struct_fields.struct_slab_cache" -> "struct_fields.struct_slab_cache"
            "rust.struct_fields.struct_mm_struct" -> "struct_fields.struct_mm_struct"
            "rust.symbols.off_slide_loggers_0_1" -> "symbols.off_slide_loggers_0_1"
            "rust.kimage_text_base" -> return unsignedBits(path(json, "kimage_text_base"))
            "task_struct.prio" -> "struct_fields.task_prio"
            "task_struct.normal_prio" -> "struct_fields.task_normal_prio"
            "task_struct.sched_task_group" -> "struct_fields.task_sched_task_group"
            "task_struct.pi_lock" -> "struct_fields.task_pi_lock"
            "task_struct.pi_waiters" -> "struct_fields.task_pi_waiters"
            "task_struct.pi_top_task" -> "struct_fields.task_pi_top_task"
            "task_struct.pi_blocked_on" -> "struct_fields.task_pi_blocked_on"
            "task_struct.pid" -> "struct_fields.task_pid"
            "task_struct.tgid" -> "struct_fields.task_tgid"
            "task_struct.atomic_flags" -> "struct_fields.task_atomic_flags"
            "task_struct.real_cred" -> "struct_fields.task_real_cred"
            "task_struct.cred" -> "struct_fields.task_cred"
            "task_struct.comm" -> "struct_fields.task_comm"
            "task_struct.tasks" -> "struct_fields.task_tasks"
            "task_struct.seccomp" -> "struct_fields.task_seccomp"
            "route.multicast_waiter.task_offset" -> "struct_fields.waiter_task"
            "route.multicast_waiter.lock_offset" -> "struct_fields.waiter_lock"
            "offset.init_task" -> "symbols.off_init_task"
            "offset.init_cred" -> "symbols.off_init_cred"
            "offset.empty_zero_page" -> "symbols.off_empty_zero_page"
            "offset.root_task_group" -> "symbols.off_root_task_group"
            "offset.selinux_enforcing" -> "symbols.off_selinux_enforcing"
            "offset.selinux_blob_sizes" -> "symbols.off_selinux_blob_sizes"
            "offset.security_hook_heads" -> "symbols.off_security_hook_heads"
            "offset.slide_nfulnl_logger" -> "symbols.off_slide_nfulnl_logger"
            "offset.slide_boot_id" -> "symbols.off_slide_boot_id"
            else -> null
        }
        if (jsonPath != null) {
            val value = path(json, jsonPath)
            if (value != null) return (value as Number).toLong()
            if (containsPath(json, jsonPath)) return null
        }
        val confPath = if (path == "cred.copy_size") "cred.copy_size" else path
        return ((conf[confPath] ?: path(conf, confPath)) as? Number)?.let { it.toLong() }
    }

    private fun path(root: Map<*, *>, dotted: String): Any? = dotted.split('.')
        .fold(root as Any?) { current, part -> (current as? Map<*, *>)?.get(part) }

    private fun containsPath(root: Map<*, *>, dotted: String): Boolean {
        var current: Any? = root
        for (part in dotted.split('.')) {
            val map = current as? Map<*, *> ?: return false
            if (!map.containsKey(part)) return false
            current = map[part]
        }
        return true
    }

    private fun unsignedBits(value: Any?): Long? {
        val parsed = value?.toString()?.toBigIntegerOrNull() ?: return null
        return parsed.mod(java.math.BigInteger.ONE.shiftLeft(64)).toLong()
    }
}
