package org.lsposed.lsprivilege.plugin.api

/** Marker implemented by durable, plugin-owned structured configuration types. */
interface ConfigurationDocument

interface RootRequestBinder<Q : Any> {
    fun encode(request: Q): EncodedOperationRequest
    fun hydrate(request: Q, resources: RunResources): Q
}
