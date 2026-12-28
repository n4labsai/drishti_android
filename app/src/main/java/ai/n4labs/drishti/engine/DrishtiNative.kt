package ai.n4labs.drishti.engine

object DrishtiNative {
    const val FLAG_ALL: Int = 1
    const val FLAG_NOTES: Int = 2
    const val FLAG_PLAIN: Int = 4

    fun depthFlag(depth: Int): Int = (depth.coerceIn(0, 255)) shl 8

    @Volatile
    private var loaded: Boolean = false

    fun ensureLoaded() {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    System.loadLibrary("drishti_core")
                    System.loadLibrary("drishti_jni")
                    loaded = true
                }
            }
        }
    }

    fun version(): String {
        ensureLoaded()
        return nativeVersion()
    }

    fun detectBytes(name: String, prefix: ByteArray): String {
        ensureLoaded()
        return nativeDetectBytes(name, prefix)
    }

    fun inspectDocument(
        name: String,
        data: ByteArray,
        partIndex: Int = 0,
        maxLines: Int = 2000,
        width: Int = 80,
        flags: Int = 0,
        entryPath: String = ""
    ): ByteArray? {
        ensureLoaded()
        return nativeInspectDocument(name, data, partIndex, maxLines, width, flags, entryPath)
    }

    fun decodeImage(
        name: String,
        data: ByteArray,
        entryPath: String = "",
        maxDim: Int = 2048,
        expectedBytes: Int = 0,
        outMeta: IntArray = IntArray(5)
    ): ByteArray? {
        ensureLoaded()
        return nativeDecodeImage(name, data, entryPath, maxDim, expectedBytes, outMeta)
    }

    fun extractZipEntry(
        name: String,
        data: ByteArray,
        entryPath: String
    ): ByteArray? {
        ensureLoaded()
        return nativeExtractZipEntry(name, data, entryPath)
    }

    fun processRssBytes(): Long {
        ensureLoaded()
        return nativeProcessRssBytes()
    }

    private external fun nativeVersion(): String
    private external fun nativeDetectBytes(name: String, prefix: ByteArray): String
    private external fun nativeInspectDocument(
        name: String,
        data: ByteArray,
        partIdx: Int,
        maxLines: Int,
        width: Int,
        flags: Int,
        entryPath: String
    ): ByteArray?

    private external fun nativeDecodeImage(
        name: String,
        data: ByteArray,
        entryPath: String,
        maxDim: Int,
        expectedBytes: Int,
        outMeta: IntArray
    ): ByteArray?

    private external fun nativeExtractZipEntry(
        name: String,
        data: ByteArray,
        entryPath: String
    ): ByteArray?

    private external fun nativeProcessRssBytes(): Long
}
