# RunHost

The current RunHost boundary is the one-shot Android execution and logging carrier used by the App UID launcher. The
`IRunHost` Binder contract retains transaction 6 `requestClose`, transaction 7 `openKrpcEndpoint`, transaction 8
`prepareExecution`, and the fixed `destroy` transaction. The former callback, request, start, snapshot, cancel, and
their parcel codecs have been removed.

`AppUidRunHostService` remains the non-exported `:flowhost` entry. It delegates physical execution preparation to
`RunHostSession`, owns service/process exit, and closes decoded inputs on rejected calls. The App UID launcher supplies
one composite KRPC owner for logging and execution; cancellation travels as a cooperative KRPC command. The
Shizuku service remains a fail-closed seam and does not enable Shizuku plugin execution.

`RunHostBinderEndpoint` checks the actual Parcel size, requires read-only regular-file descriptors, duplicates each
descriptor before borrowing it, and closes both received and owned descriptors at their respective call boundaries.
The session verifies the physical descriptor, copies inputs into an owned workspace, and binds execution to the same
KRPC logging session. `requestClose` closes the execution workspace and logging transport, including when logging was
opened but physical preparation failed; framework destroy is authorized only after all preparation borrows, workspace
owners, and logging close work are quiescent.

`RunHostCode` and `RunHostIdentity` are the small shared wire primitives. Lifecycle reports, callback snapshots, the
former general-purpose controller, legacy request freezer, and v1 plugin loader are retired. Root-script plan preview
continues through `ProductRootScriptPlanMapper` and product-specific plan inputs.
