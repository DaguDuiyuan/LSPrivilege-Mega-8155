package org.lsposed.lsprivilege.plugin.api.v2

/** Marks a contract class/interface or one function as an Operation contract. */
@MustBeDocumented
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class Operation(
    val id: String = "",
    val displayNameKey: String = "",
    val domains: Array<ExecutionDomain> = [],
)

/** Marks an implementation class, object or factory as the source of an Operation instance. */
@MustBeDocumented
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class Contribution

@MustBeDocumented
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.VALUE_PARAMETER)
annotation class RequestSlot(
    val id: String,
    val required: Boolean = true,
    val artifactKind: String = "",
)

@MustBeDocumented
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.VALUE_PARAMETER)
annotation class RunDocument(
    val fromRef: String,
)
