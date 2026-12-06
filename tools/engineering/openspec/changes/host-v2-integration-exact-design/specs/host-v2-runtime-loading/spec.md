## ADDED Requirements

### Requirement: H5 mechanisms remain internal migration assets

Dependency closure, materializer, loaders, scoped services, internal Registry and finite run session MAY be reused. `PluginPaths` SHALL NOT remain a public SDK interface. These mechanisms SHALL NOT preserve Consumer/semantic-root/cleanup-fact contracts.

#### Scenario: H6 implementation starts

- **WHEN** Host adapts the runtime
- **THEN** typed Core/Generated SPI consume internal Registry/frozen resources without author imports

### Requirement: Runtime invokes one complete Q

Host SHALL invoke the selected root once with AttackRun's frozen complete Q. The Operation SHALL retain `method(Q): OperationOutcome<R>`; no parallel Payload/Finish input, second ref list or second Operation parameter exists.

#### Scenario: Worker hydrates Q

- **WHEN** every ref matches the frozen owner/type/revision/digest
- **THEN** Generated SPI hydrates once and dispatcher enters root once

### Requirement: One-shot worker owns JNA search-path setup

Only a worker process limited to one attempt/frozen set SHALL set process `jna.library.path` before plugin/JNA class loading, then terminate. APK/Host runtime SHALL omit JNA; App, long-lived Host and reusable RunHost SHALL NOT set the property. Its value SHALL contain only verified/materialized packaged-native directories from the actual closure, prioritized by ordinary JNA lookup without disabling fallback. Plugin-supplied JNA SHALL read it on uncached library lookup.

#### Scenario: Worker sets exact materialized all-name path

- **WHEN** native preparation succeeds for the actual materialized frozen closure
- **THEN** the worker calls `System.setProperty("jna.library.path", exactMaterializedDirsJoinedByFilePathSeparator)` with only unique verified/materialized packaged-native directories; standard JNA lookup remains able to fall back, and the process exits without restoring/reusing the value

#### Scenario: Native library is prepared

- **WHEN** a materialized PluginSet declares one verified path for a logicalName
- **THEN** the one-shot worker sets the exact materialized all-name path before plugin/JNA classes load; setting the property does not prove ELF/linker/symbol load success

#### Scenario: Packaged frozen set has ambiguous native logicalName

- **WHEN** two packaged materialized entries claim the same logicalName without a unique resolution
- **THEN** preparation fails before any plugin class, service, or operation executes

### Requirement: Preparation validates native package structure and closure

Before plugin/JNA code, worker SHALL validate packaged native entries: each exists and its SHA/target/ELF facts match, packaged logicalName/SONAME names are unique, and declared package-private `DT_NEEDED` closure is complete. Non-platform private dependencies SHALL exist uniquely in the same-target packaged closure and preferred directories. These checks SHALL NOT restrict other JNA lookup names or prove final resolved bytes.

#### Scenario: Declared dependency is missing or conflicts

- **WHEN** a packaged native entry's non-platform private `DT_NEEDED` is absent or ambiguous in its same-target packaged closure
- **THEN** preparation rejects before plugin class, service, or operation construction

### Requirement: Plugin performs native load and owns its failure

Plugin code SHALL call `Native.load(logicalName, Binding::class.java)`. Android JNA may internally fall back to `System.loadLibrary`, which cannot locate an arbitrary materialized directory and does not require plugin-authored fallback code. Actual linker, symbol or version errors may still occur at `Native.load` and SHALL follow existing Operation failure semantics. Host SHALL NOT bind symbols, retain pointers or return addresses.

#### Scenario: Real linker failure remains observable at load

- **WHEN** structural preparation passes but the actual linker cannot load the plugin library or a symbol/version
- **THEN** `Native.load` fails inside plugin execution and the existing Operation failure path reports it; preparation does not claim successful linking

#### Scenario: Android one-shot worker uses packaged preference and standard fallback

- **WHEN** a one-shot worker prepares an Android materialized target containing a primary library and its private dependency
- **THEN** the worker's property prioritizes the verified packaged directories and plugin code calls two-argument `Native.load(logicalName, Binding::class.java)`; standard JNA fallback remains possible, Host does not verify final resolved bytes, and Android behavior remains NOT_RUN until executed

#### Scenario: Same-name ambient fallback is allowed

- **WHEN** a trusted plugin's packaged main library fails to load but ordinary JNA resolution finds a compatible platform/system/classpath library with the requested name
- **THEN** execution follows standard JNA behavior without Host post-load path or byte-identity checks; if all resolution fails, the existing Operation failure path reports it

### Requirement: Host preserves a received OperationOutcome

Host SHALL not create AttackResult/projector or rewrite a valid received OperationOutcome because logger, decoder, service, file, workspace or PluginSet close fails. Such failures SHALL only be diagnostics.

#### Scenario: Service close throws

- **WHEN** OperationOutcome.Completed was already received
- **THEN** Completed remains the call outcome

### Requirement: Cleanup facts and verdicts are removed

RunCleanupFact, cleanup owner lists, cleanup wire/RPC/assertions, PluginRunVerdict and cleanup-success product cohorts SHALL NOT be runtime contracts. Host runtime close is best-effort internal work.

#### Scenario: Runtime closes multiple owners

- **WHEN** one close fails
- **THEN** Host continues closing reachable owners, logs failures and emits no cleanup fact list

### Requirement: Stop decision and progress map to high-level entries

Internal Session transport MAY carry cancellation, decision and progress, but author code SHALL receive only StopToken, Continue/Stop DecisionPort and ProgressSink. Unanswered decision SHALL resolve Stop.

#### Scenario: Host UI disappears

- **WHEN** worker waits on a decision
- **THEN** internal mapping resolves Stop without exposing transport to plugin UI

### Requirement: Registry routes only published operations

Internal Registry SHALL invoke only generated published descriptors, enforce domain and frozen-ref membership before provider entry, and make Advanced dynamic callers use the same path as typed clients.

#### Scenario: Custom requests private method

- **WHEN** no public descriptor exists
- **THEN** Registry refuses before service/native construction

### Requirement: Aggregate content identity is absent

Runtime identities, workspace descriptors, retention and RPC SHALL not contain semanticContentRoot or replacement aggregate content hash. Per-file sha256 SHALL remain available for materialization integrity.

#### Scenario: Workspace files are copied

- **WHEN** Host verifies them
- **THEN** each file hash is checked independently and no aggregate runtime identity is produced

### Requirement: Android Host loss targets worker self-exit

Android worker SHALL detect Host loss, resolve pending decision Stop, invoke reachable plugin safe stop/domain cleanup and exit. Host SHALL not recover/adopt/reconnect/replay the old Session. External death-owner/slot-fence/force-kill systems are out of scope; Desktop is deferred.

#### Scenario: Host process dies

- **WHEN** worker remains alive
- **THEN** worker follows its local stop/cleanup/exit target; support remains NOT_RUN until instrumentation/device proof

### Requirement: Diagnose remains behind atomic production gate

Until revised Android mapping, caller migration and applicable gates pass, diagnostic-v1 SHALL remain production. Diagnose v2 SHALL use the same ordinary AttackDefinition/Operation path and receive no special result/native/log route.

#### Scenario: Any Android gate remains NOT_RUN

- **WHEN** production cutover is evaluated
- **THEN** v1 stays authoritative
