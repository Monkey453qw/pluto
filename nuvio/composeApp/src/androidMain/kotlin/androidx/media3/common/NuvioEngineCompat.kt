package androidx.media3.common

/**
 * Compatibility stub for the stock Media3 engine used inside Pluto.
 * Nuvio's patched engine tuning is not present here, so these modes are no-ops.
 */
object NuvioEngineConfig {
    fun nuvioMode(): NuvioEngineConfig = this
    fun stockMode(): NuvioEngineConfig = this
    fun set(config: NuvioEngineConfig) = Unit
}
