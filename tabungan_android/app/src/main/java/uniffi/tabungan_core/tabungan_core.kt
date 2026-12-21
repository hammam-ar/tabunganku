@file:Suppress("NAME_SHADOWING")

package uniffi.tabungan_core

import com.sun.jna.Library
import com.sun.jna.IntegerType
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.Callback
import com.sun.jna.ptr.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

@Structure.FieldOrder("capacity", "len", "data")
open class RustBuffer : Structure() {
    @JvmField var capacity: Long = 0
    @JvmField var len: Long = 0
    @JvmField var data: Pointer? = null

    class ByValue: RustBuffer(), Structure.ByValue
    class ByReference: RustBuffer(), Structure.ByReference

   internal fun setValue(other: RustBuffer) {
        capacity = other.capacity
        len = other.len
        data = other.data
    }

    companion object {
        internal fun alloc(size: ULong = 0UL) = uniffiRustCall() { status ->
            UniffiLib.INSTANCE.ffi_tabungan_core_rustbuffer_alloc(size.toLong(), status)
        }.also {
            if(it.data == null) {
               throw RuntimeException("RustBuffer.alloc() returned null data pointer (size=${size})")
           }
        }

        internal fun create(capacity: ULong, len: ULong, data: Pointer?): RustBuffer.ByValue {
            var buf = RustBuffer.ByValue()
            buf.capacity = capacity.toLong()
            buf.len = len.toLong()
            buf.data = data
            return buf
        }

        internal fun free(buf: RustBuffer.ByValue) = uniffiRustCall() { status ->
            UniffiLib.INSTANCE.ffi_tabungan_core_rustbuffer_free(buf, status)
        }
    }

    @Suppress("TooGenericExceptionThrown")
    fun asByteBuffer() =
        this.data?.getByteBuffer(0, this.len.toLong())?.also {
            it.order(ByteOrder.BIG_ENDIAN)
        }
}

class RustBufferByReference : ByReference(16) {
    fun setValue(value: RustBuffer.ByValue) {
        val pointer = getPointer()
        pointer.setLong(0, value.capacity)
        pointer.setLong(8, value.len)
        pointer.setPointer(16, value.data)
    }

    fun getValue(): RustBuffer.ByValue {
        val pointer = getPointer()
        val value = RustBuffer.ByValue()
        value.writeField("capacity", pointer.getLong(0))
        value.writeField("len", pointer.getLong(8))
        value.writeField("data", pointer.getLong(16))

        return value
    }
}

@Structure.FieldOrder("len", "data")
internal open class ForeignBytes : Structure() {
    @JvmField var len: Int = 0
    @JvmField var data: Pointer? = null

    class ByValue : ForeignBytes(), Structure.ByValue
}

public interface FfiConverter<KotlinType, FfiType> {
    fun lift(value: FfiType): KotlinType

    fun lower(value: KotlinType): FfiType

    fun read(buf: ByteBuffer): KotlinType

    fun allocationSize(value: KotlinType): ULong

    fun write(value: KotlinType, buf: ByteBuffer)

    fun lowerIntoRustBuffer(value: KotlinType): RustBuffer.ByValue {
        val rbuf = RustBuffer.alloc(allocationSize(value))
        try {
            val bbuf = rbuf.data!!.getByteBuffer(0, rbuf.capacity).also {
                it.order(ByteOrder.BIG_ENDIAN)
            }
            write(value, bbuf)
            rbuf.writeField("len", bbuf.position().toLong())
            return rbuf
        } catch (e: Throwable) {
            RustBuffer.free(rbuf)
            throw e
        }
    }

    fun liftFromRustBuffer(rbuf: RustBuffer.ByValue): KotlinType {
        val byteBuf = rbuf.asByteBuffer()!!
        try {
           val item = read(byteBuf)
           if (byteBuf.hasRemaining()) {
               throw RuntimeException("junk remaining in buffer after lifting, something is very wrong!!")
           }
           return item
        } finally {
            RustBuffer.free(rbuf)
        }
    }
}

public interface FfiConverterRustBuffer<KotlinType>: FfiConverter<KotlinType, RustBuffer.ByValue> {
    override fun lift(value: RustBuffer.ByValue) = liftFromRustBuffer(value)
    override fun lower(value: KotlinType) = lowerIntoRustBuffer(value)
}

internal const val UNIFFI_CALL_SUCCESS = 0.toByte()
internal const val UNIFFI_CALL_ERROR = 1.toByte()
internal const val UNIFFI_CALL_UNEXPECTED_ERROR = 2.toByte()

@Structure.FieldOrder("code", "error_buf")
internal open class UniffiRustCallStatus : Structure() {
    @JvmField var code: Byte = 0
    @JvmField var error_buf: RustBuffer.ByValue = RustBuffer.ByValue()

    class ByValue: UniffiRustCallStatus(), Structure.ByValue

    fun isSuccess(): Boolean {
        return code == UNIFFI_CALL_SUCCESS
    }

    fun isError(): Boolean {
        return code == UNIFFI_CALL_ERROR
    }

    fun isPanic(): Boolean {
        return code == UNIFFI_CALL_UNEXPECTED_ERROR
    }

    companion object {
        fun create(code: Byte, errorBuf: RustBuffer.ByValue): UniffiRustCallStatus.ByValue {
            val callStatus = UniffiRustCallStatus.ByValue()
            callStatus.code = code
            callStatus.error_buf = errorBuf
            return callStatus
        }
    }
}

class InternalException(message: String) : kotlin.Exception(message)

/**
 * Each top-level error class has a companion object that can lift the error from the call status's rust buffer
 *
 * @suppress
 */
interface UniffiRustCallStatusErrorHandler<E> {
    fun lift(error_buf: RustBuffer.ByValue): E;
}

private inline fun <U, E: kotlin.Exception> uniffiRustCallWithError(errorHandler: UniffiRustCallStatusErrorHandler<E>, callback: (UniffiRustCallStatus) -> U): U {
    var status = UniffiRustCallStatus()
    val return_value = callback(status)
    uniffiCheckCallStatus(errorHandler, status)
    return return_value
}

private fun<E: kotlin.Exception> uniffiCheckCallStatus(errorHandler: UniffiRustCallStatusErrorHandler<E>, status: UniffiRustCallStatus) {
    if (status.isSuccess()) {
        return
    } else if (status.isError()) {
        throw errorHandler.lift(status.error_buf)
    } else if (status.isPanic()) {
        if (status.error_buf.len > 0) {
            throw InternalException(FfiConverterString.lift(status.error_buf))
        } else {
            throw InternalException("Rust panic")
        }
    } else {
        throw InternalException("Unknown rust call status: $status.code")
    }
}

object UniffiNullRustCallStatusErrorHandler: UniffiRustCallStatusErrorHandler<InternalException> {
    override fun lift(error_buf: RustBuffer.ByValue): InternalException {
        RustBuffer.free(error_buf)
        return InternalException("Unexpected CALL_ERROR")
    }
}

private inline fun <U> uniffiRustCall(callback: (UniffiRustCallStatus) -> U): U {
    return uniffiRustCallWithError(UniffiNullRustCallStatusErrorHandler, callback)
}

internal inline fun<T> uniffiTraitInterfaceCall(
    callStatus: UniffiRustCallStatus,
    makeCall: () -> T,
    writeReturn: (T) -> Unit,
) {
    try {
        writeReturn(makeCall())
    } catch(e: kotlin.Exception) {
        callStatus.code = UNIFFI_CALL_UNEXPECTED_ERROR
        callStatus.error_buf = FfiConverterString.lower(e.toString())
    }
}

internal inline fun<T, reified E: Throwable> uniffiTraitInterfaceCallWithError(
    callStatus: UniffiRustCallStatus,
    makeCall: () -> T,
    writeReturn: (T) -> Unit,
    lowerError: (E) -> RustBuffer.ByValue
) {
    try {
        writeReturn(makeCall())
    } catch(e: kotlin.Exception) {
        if (e is E) {
            callStatus.code = UNIFFI_CALL_ERROR
            callStatus.error_buf = lowerError(e)
        } else {
            callStatus.code = UNIFFI_CALL_UNEXPECTED_ERROR
            callStatus.error_buf = FfiConverterString.lower(e.toString())
        }
    }
}

internal class UniffiHandleMap<T: Any> {
    private val map = ConcurrentHashMap<Long, T>()
    private val counter = java.util.concurrent.atomic.AtomicLong(0)

    val size: Int
        get() = map.size

    fun insert(obj: T): Long {
        val handle = counter.getAndAdd(1)
        map.put(handle, obj)
        return handle
    }

    fun get(handle: Long): T {
        return map.get(handle) ?: throw InternalException("UniffiHandleMap.get: Invalid handle")
    }

    fun remove(handle: Long): T {
        return map.remove(handle) ?: throw InternalException("UniffiHandleMap: Invalid handle")
    }
}

@Synchronized
private fun findLibraryName(componentName: String): String {
    val libOverride = System.getProperty("uniffi.component.$componentName.libraryOverride")
    if (libOverride != null) {
        return libOverride
    }
    return "tabungan_core"
}

private inline fun <reified Lib : Library> loadIndirect(
    componentName: String
): Lib {
    return Native.load<Lib>(findLibraryName(componentName), Lib::class.java)
}

internal interface UniffiRustFutureContinuationCallback : com.sun.jna.Callback {
    fun callback(`data`: Long,`pollResult`: Byte,)
}
internal interface UniffiForeignFutureFree : com.sun.jna.Callback {
    fun callback(`handle`: Long,)
}
internal interface UniffiCallbackInterfaceFree : com.sun.jna.Callback {
    fun callback(`handle`: Long,)
}
@Structure.FieldOrder("handle", "free")
internal open class UniffiForeignFuture(
    @JvmField internal var `handle`: Long = 0.toLong(),
    @JvmField internal var `free`: UniffiForeignFutureFree? = null,
) : Structure() {
    class UniffiByValue(
        `handle`: Long = 0.toLong(),
        `free`: UniffiForeignFutureFree? = null,
    ): UniffiForeignFuture(`handle`,`free`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFuture) {
        `handle` = other.`handle`
        `free` = other.`free`
    }

}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructU8(
    @JvmField internal var `returnValue`: Byte = 0.toByte(),
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Byte = 0.toByte(),
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructU8(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructU8) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteU8 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructU8.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructI8(
    @JvmField internal var `returnValue`: Byte = 0.toByte(),
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Byte = 0.toByte(),
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructI8(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructI8) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteI8 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructI8.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructU16(
    @JvmField internal var `returnValue`: Short = 0.toShort(),
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Short = 0.toShort(),
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructU16(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructU16) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteU16 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructU16.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructI16(
    @JvmField internal var `returnValue`: Short = 0.toShort(),
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Short = 0.toShort(),
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructI16(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructI16) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteI16 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructI16.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructU32(
    @JvmField internal var `returnValue`: Int = 0,
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Int = 0,
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructU32(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructU32) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteU32 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructU32.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructI32(
    @JvmField internal var `returnValue`: Int = 0,
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Int = 0,
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructI32(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructI32) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteI32 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructI32.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructU64(
    @JvmField internal var `returnValue`: Long = 0.toLong(),
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Long = 0.toLong(),
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructU64(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructU64) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteU64 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructU64.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructI64(
    @JvmField internal var `returnValue`: Long = 0.toLong(),
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Long = 0.toLong(),
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructI64(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructI64) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteI64 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructI64.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructF32(
    @JvmField internal var `returnValue`: Float = 0.0f,
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Float = 0.0f,
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructF32(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructF32) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteF32 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructF32.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructF64(
    @JvmField internal var `returnValue`: Double = 0.0,
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Double = 0.0,
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructF64(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructF64) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteF64 : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructF64.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructPointer(
    @JvmField internal var `returnValue`: Pointer = Pointer.NULL,
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: Pointer = Pointer.NULL,
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructPointer(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructPointer) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompletePointer : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructPointer.UniffiByValue,)
}
@Structure.FieldOrder("returnValue", "callStatus")
internal open class UniffiForeignFutureStructRustBuffer(
    @JvmField internal var `returnValue`: RustBuffer.ByValue = RustBuffer.ByValue(),
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `returnValue`: RustBuffer.ByValue = RustBuffer.ByValue(),
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructRustBuffer(`returnValue`,`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructRustBuffer) {
        `returnValue` = other.`returnValue`
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteRustBuffer : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructRustBuffer.UniffiByValue,)
}
@Structure.FieldOrder("callStatus")
internal open class UniffiForeignFutureStructVoid(
    @JvmField internal var `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
) : Structure() {
    class UniffiByValue(
        `callStatus`: UniffiRustCallStatus.ByValue = UniffiRustCallStatus.ByValue(),
    ): UniffiForeignFutureStructVoid(`callStatus`,), Structure.ByValue

   internal fun uniffiSetValue(other: UniffiForeignFutureStructVoid) {
        `callStatus` = other.`callStatus`
    }

}
internal interface UniffiForeignFutureCompleteVoid : com.sun.jna.Callback {
    fun callback(`callbackData`: Long,`result`: UniffiForeignFutureStructVoid.UniffiByValue,)
}

internal interface UniffiLib : Library {
    companion object {
        internal val INSTANCE: UniffiLib by lazy {
            loadIndirect<UniffiLib>(componentName = "tabungan_core")
            .also { lib: UniffiLib ->
                uniffiCheckContractApiVersion(lib)
                uniffiCheckApiChecksums(lib)
                }
        }
        
        internal val CLEANER: UniffiCleaner by lazy {
            UniffiCleaner.create()
        }
    }

    fun uniffi_tabungan_core_fn_clone_tabunganapp(`ptr`: Pointer,uniffi_out_err: UniffiRustCallStatus, 
    ): Pointer
    fun uniffi_tabungan_core_fn_free_tabunganapp(`ptr`: Pointer,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_constructor_tabunganapp_new(`dbPath`: RustBuffer.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): Pointer
    fun uniffi_tabungan_core_fn_method_tabunganapp_add_bill(`ptr`: Pointer,`name`: RustBuffer.ByValue,`amount`: Long,`dueDate`: Long,`isRecurring`: Byte,`categoryId`: RustBuffer.ByValue,`defaultWalletId`: RustBuffer.ByValue,`note`: RustBuffer.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): Long
    fun uniffi_tabungan_core_fn_method_tabunganapp_add_category(`ptr`: Pointer,`name`: RustBuffer.ByValue,`kind`: RustBuffer.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): Long
    fun uniffi_tabungan_core_fn_method_tabunganapp_add_transaction(`ptr`: Pointer,`kind`: RustBuffer.ByValue,`amount`: Long,`adminFee`: Long,`walletId`: Long,`toWalletId`: RustBuffer.ByValue,`categoryId`: RustBuffer.ByValue,`note`: RustBuffer.ByValue,`transactionDate`: Long,`createdAt`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Long
    fun uniffi_tabungan_core_fn_method_tabunganapp_add_wallet(`ptr`: Pointer,`name`: RustBuffer.ByValue,`walletType`: RustBuffer.ByValue,`initialBalance`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Long
    fun uniffi_tabungan_core_fn_method_tabunganapp_archive_category(`ptr`: Pointer,`id`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_archive_wallet(`ptr`: Pointer,`id`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_delete_bill(`ptr`: Pointer,`id`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_delete_category(`ptr`: Pointer,`id`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_delete_transaction(`ptr`: Pointer,`id`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_delete_wallet(`ptr`: Pointer,`id`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_get_bills(`ptr`: Pointer,`status`: RustBuffer.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun uniffi_tabungan_core_fn_method_tabunganapp_get_categories(`ptr`: Pointer,`kind`: RustBuffer.ByValue,`includeArchived`: Byte,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun uniffi_tabungan_core_fn_method_tabunganapp_get_transactions(`ptr`: Pointer,`limit`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun uniffi_tabungan_core_fn_method_tabunganapp_get_wallet_balance(`ptr`: Pointer,`walletId`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Long
    fun uniffi_tabungan_core_fn_method_tabunganapp_get_wallets(`ptr`: Pointer,`includeArchived`: Byte,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun uniffi_tabungan_core_fn_method_tabunganapp_pay_bill(`ptr`: Pointer,`billId`: Long,`walletId`: Long,`paidAt`: Long,`nextDueDate`: RustBuffer.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun uniffi_tabungan_core_fn_method_tabunganapp_unarchive_category(`ptr`: Pointer,`id`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_unarchive_wallet(`ptr`: Pointer,`id`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_update_bill(`ptr`: Pointer,`id`: Long,`name`: RustBuffer.ByValue,`amount`: Long,`dueDate`: Long,`isRecurring`: Byte,`defaultWalletId`: RustBuffer.ByValue,`note`: RustBuffer.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_update_category_name(`ptr`: Pointer,`id`: Long,`name`: RustBuffer.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_update_transaction(`ptr`: Pointer,`id`: Long,`kind`: RustBuffer.ByValue,`amount`: Long,`adminFee`: Long,`walletId`: Long,`toWalletId`: RustBuffer.ByValue,`categoryId`: RustBuffer.ByValue,`note`: RustBuffer.ByValue,`transactionDate`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_fn_method_tabunganapp_update_wallet(`ptr`: Pointer,`id`: Long,`name`: RustBuffer.ByValue,`walletType`: RustBuffer.ByValue,`initialBalance`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun ffi_tabungan_core_rustbuffer_alloc(`size`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun ffi_tabungan_core_rustbuffer_from_bytes(`bytes`: ForeignBytes.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun ffi_tabungan_core_rustbuffer_free(`buf`: RustBuffer.ByValue,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun ffi_tabungan_core_rustbuffer_reserve(`buf`: RustBuffer.ByValue,`additional`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun ffi_tabungan_core_rust_future_poll_u8(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_u8(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_u8(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_u8(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Byte
    fun ffi_tabungan_core_rust_future_poll_i8(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_i8(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_i8(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_i8(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Byte
    fun ffi_tabungan_core_rust_future_poll_u16(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_u16(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_u16(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_u16(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Short
    fun ffi_tabungan_core_rust_future_poll_i16(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_i16(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_i16(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_i16(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Short
    fun ffi_tabungan_core_rust_future_poll_u32(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_u32(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_u32(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_u32(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Int
    fun ffi_tabungan_core_rust_future_poll_i32(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_i32(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_i32(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_i32(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Int
    fun ffi_tabungan_core_rust_future_poll_u64(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_u64(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_u64(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_u64(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Long
    fun ffi_tabungan_core_rust_future_poll_i64(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_i64(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_i64(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_i64(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Long
    fun ffi_tabungan_core_rust_future_poll_f32(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_f32(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_f32(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_f32(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Float
    fun ffi_tabungan_core_rust_future_poll_f64(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_f64(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_f64(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_f64(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Double
    fun ffi_tabungan_core_rust_future_poll_pointer(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_pointer(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_pointer(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_pointer(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Pointer
    fun ffi_tabungan_core_rust_future_poll_rust_buffer(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_rust_buffer(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_rust_buffer(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_rust_buffer(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): RustBuffer.ByValue
    fun ffi_tabungan_core_rust_future_poll_void(`handle`: Long,`callback`: UniffiRustFutureContinuationCallback,`callbackData`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_cancel_void(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_free_void(`handle`: Long,
    ): Unit
    fun ffi_tabungan_core_rust_future_complete_void(`handle`: Long,uniffi_out_err: UniffiRustCallStatus, 
    ): Unit
    fun uniffi_tabungan_core_checksum_method_tabunganapp_add_bill(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_add_category(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_add_transaction(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_add_wallet(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_archive_category(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_archive_wallet(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_delete_bill(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_delete_category(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_delete_transaction(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_delete_wallet(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_get_bills(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_get_categories(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_get_transactions(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_get_wallet_balance(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_get_wallets(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_pay_bill(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_unarchive_category(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_unarchive_wallet(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_update_bill(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_update_category_name(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_update_transaction(
    ): Short
    fun uniffi_tabungan_core_checksum_method_tabunganapp_update_wallet(
    ): Short
    fun uniffi_tabungan_core_checksum_constructor_tabunganapp_new(
    ): Short
    fun ffi_tabungan_core_uniffi_contract_version(
    ): Int
    
}

private fun uniffiCheckContractApiVersion(lib: UniffiLib) {
    val bindings_contract_version = 26
    val scaffolding_contract_version = lib.ffi_tabungan_core_uniffi_contract_version()
    if (bindings_contract_version != scaffolding_contract_version) {
        throw RuntimeException("UniFFI contract version mismatch: try cleaning and rebuilding your project")
    }
}

@Suppress("UNUSED_PARAMETER")
private fun uniffiCheckApiChecksums(lib: UniffiLib) {
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_add_bill() != 39732.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_add_category() != 61903.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_add_transaction() != 25500.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_add_wallet() != 34067.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_archive_category() != 52010.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_archive_wallet() != 40950.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_delete_bill() != 17340.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_delete_category() != 10726.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_delete_transaction() != 26222.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_delete_wallet() != 5459.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_get_bills() != 14394.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_get_categories() != 6342.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_get_transactions() != 60345.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_get_wallet_balance() != 51692.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_get_wallets() != 8492.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_pay_bill() != 21228.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_unarchive_category() != 20233.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_unarchive_wallet() != 8906.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_update_bill() != 55476.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_update_category_name() != 53771.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_update_transaction() != 26704.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_method_tabunganapp_update_wallet() != 25846.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
    if (lib.uniffi_tabungan_core_checksum_constructor_tabunganapp_new() != 3834.toShort()) {
        throw RuntimeException("UniFFI API checksum mismatch: try cleaning and rebuilding your project")
    }
}

interface Disposable {
    fun destroy()
    companion object {
        fun destroy(vararg args: Any?) {
            args.filterIsInstance<Disposable>()
                .forEach(Disposable::destroy)
        }
    }
}

inline fun <T : Disposable?, R> T.use(block: (T) -> R) =
    try {
        block(this)
    } finally {
        try {
            this?.destroy()
        } catch (e: Throwable) {
            // swallow
        }
    }

object NoPointer

public object FfiConverterLong: FfiConverter<Long, Long> {
    override fun lift(value: Long): Long {
        return value
    }

    override fun read(buf: ByteBuffer): Long {
        return buf.getLong()
    }

    override fun lower(value: Long): Long {
        return value
    }

    override fun allocationSize(value: Long) = 8UL

    override fun write(value: Long, buf: ByteBuffer) {
        buf.putLong(value)
    }
}

public object FfiConverterBoolean: FfiConverter<Boolean, Byte> {
    override fun lift(value: Byte): Boolean {
        return value.toInt() != 0
    }

    override fun read(buf: ByteBuffer): Boolean {
        return lift(buf.get())
    }

    override fun lower(value: Boolean): Byte {
        return if (value) 1.toByte() else 0.toByte()
    }

    override fun allocationSize(value: Boolean) = 1UL

    override fun write(value: Boolean, buf: ByteBuffer) {
        buf.put(lower(value))
    }
}

public object FfiConverterString: FfiConverter<String, RustBuffer.ByValue> {
    override fun lift(value: RustBuffer.ByValue): String {
        try {
            val byteArr = ByteArray(value.len.toInt())
            value.asByteBuffer()!!.get(byteArr)
            return byteArr.toString(Charsets.UTF_8)
        } finally {
            RustBuffer.free(value)
        }
    }

    override fun read(buf: ByteBuffer): String {
        val len = buf.getInt()
        val byteArr = ByteArray(len)
        buf.get(byteArr)
        return byteArr.toString(Charsets.UTF_8)
    }

    fun toUtf8(value: String): ByteBuffer {
        return Charsets.UTF_8.newEncoder().run {
            onMalformedInput(CodingErrorAction.REPORT)
            encode(CharBuffer.wrap(value))
        }
    }

    override fun lower(value: String): RustBuffer.ByValue {
        val byteBuf = toUtf8(value)
        val rbuf = RustBuffer.alloc(byteBuf.limit().toULong())
        rbuf.asByteBuffer()!!.put(byteBuf)
        return rbuf
    }

    override fun allocationSize(value: String): ULong {
        val sizeForLength = 4UL
        val sizeForString = value.length.toULong() * 3UL
        return sizeForLength + sizeForString
    }

    override fun write(value: String, buf: ByteBuffer) {
        val byteBuf = toUtf8(value)
        buf.putInt(byteBuf.limit())
        buf.put(byteBuf)
    }
}

interface UniffiCleaner {
    interface Cleanable {
        fun clean()
    }

    fun register(value: Any, cleanUpTask: Runnable): UniffiCleaner.Cleanable

    companion object
}

private class UniffiJnaCleaner : UniffiCleaner {
    private val cleaner = com.sun.jna.internal.Cleaner.getCleaner()

    override fun register(value: Any, cleanUpTask: Runnable): UniffiCleaner.Cleanable =
        UniffiJnaCleanable(cleaner.register(value, cleanUpTask))
}

private class UniffiJnaCleanable(
    private val cleanable: com.sun.jna.internal.Cleaner.Cleanable,
) : UniffiCleaner.Cleanable {
    override fun clean() = cleanable.clean()
}

private fun UniffiCleaner.Companion.create(): UniffiCleaner =
    try {
        java.lang.Class.forName("java.lang.ref.Cleaner")
        JavaLangRefCleaner()
    } catch (e: ClassNotFoundException) {
        UniffiJnaCleaner()
    }

private class JavaLangRefCleaner : UniffiCleaner {
    val cleaner = java.lang.ref.Cleaner.create()

    override fun register(value: Any, cleanUpTask: Runnable): UniffiCleaner.Cleanable =
        JavaLangRefCleanable(cleaner.register(value, cleanUpTask))
}

private class JavaLangRefCleanable(
    val cleanable: java.lang.ref.Cleaner.Cleanable
) : UniffiCleaner.Cleanable {
    override fun clean() = cleanable.clean()
}
public interface TabunganAppInterface {
    
    fun `addBill`(`name`: kotlin.String, `amount`: kotlin.Long, `dueDate`: kotlin.Long, `isRecurring`: kotlin.Boolean, `categoryId`: kotlin.Long?, `defaultWalletId`: kotlin.Long?, `note`: kotlin.String?): kotlin.Long
    
    fun `addCategory`(`name`: kotlin.String, `kind`: kotlin.String): kotlin.Long
    
    fun `addTransaction`(`kind`: kotlin.String, `amount`: kotlin.Long, `adminFee`: kotlin.Long, `walletId`: kotlin.Long, `toWalletId`: kotlin.Long?, `categoryId`: kotlin.Long?, `note`: kotlin.String?, `transactionDate`: kotlin.Long, `createdAt`: kotlin.Long): kotlin.Long
    
    fun `addWallet`(`name`: kotlin.String, `walletType`: kotlin.String, `initialBalance`: kotlin.Long): kotlin.Long
    
    fun `archiveCategory`(`id`: kotlin.Long)
    
    fun `archiveWallet`(`id`: kotlin.Long)
    
    fun `deleteBill`(`id`: kotlin.Long)
    
    fun `deleteCategory`(`id`: kotlin.Long)
    
    fun `deleteTransaction`(`id`: kotlin.Long)
    
    fun `deleteWallet`(`id`: kotlin.Long)
    
    fun `getBills`(`status`: kotlin.String): List<Bill>
    
    fun `getCategories`(`kind`: kotlin.String, `includeArchived`: kotlin.Boolean): List<Category>
    
    fun `getTransactions`(`limit`: kotlin.Long): List<Transaction>
    
    fun `getWalletBalance`(`walletId`: kotlin.Long): kotlin.Long
    
    fun `getWallets`(`includeArchived`: kotlin.Boolean): List<Wallet>
    
    fun `payBill`(`billId`: kotlin.Long, `walletId`: kotlin.Long, `paidAt`: kotlin.Long, `nextDueDate`: kotlin.Long?): kotlin.Long?
    
    fun `unarchiveCategory`(`id`: kotlin.Long)
    
    fun `unarchiveWallet`(`id`: kotlin.Long)
    
    fun `updateBill`(`id`: kotlin.Long, `name`: kotlin.String, `amount`: kotlin.Long, `dueDate`: kotlin.Long, `isRecurring`: kotlin.Boolean, `defaultWalletId`: kotlin.Long?, `note`: kotlin.String?)
    
    fun `updateCategoryName`(`id`: kotlin.Long, `name`: kotlin.String)
    
    fun `updateTransaction`(`id`: kotlin.Long, `kind`: kotlin.String, `amount`: kotlin.Long, `adminFee`: kotlin.Long, `walletId`: kotlin.Long, `toWalletId`: kotlin.Long?, `categoryId`: kotlin.Long?, `note`: kotlin.String?, `transactionDate`: kotlin.Long)
    
    fun `updateWallet`(`id`: kotlin.Long, `name`: kotlin.String, `walletType`: kotlin.String, `initialBalance`: kotlin.Long)
    
    companion object
}

open class TabunganApp: Disposable, AutoCloseable, TabunganAppInterface {

    constructor(pointer: Pointer) {
        this.pointer = pointer
        this.cleanable = UniffiLib.CLEANER.register(this, UniffiCleanAction(pointer))
    }

    /**
     * This constructor can be used to instantiate a fake object. Only used for tests. Any
     * attempt to actually use an object constructed this way will fail as there is no
     * connected Rust object.
     */
    @Suppress("UNUSED_PARAMETER")
    constructor(noPointer: NoPointer) {
        this.pointer = null
        this.cleanable = UniffiLib.CLEANER.register(this, UniffiCleanAction(pointer))
    }
    constructor(`dbPath`: kotlin.String) :
        this(
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_constructor_tabunganapp_new(
        FfiConverterString.lower(`dbPath`),_status)
}
    )

    protected val pointer: Pointer?
    protected val cleanable: UniffiCleaner.Cleanable

    private val wasDestroyed = AtomicBoolean(false)
    private val callCounter = AtomicLong(1)

    override fun destroy() {
        if (this.wasDestroyed.compareAndSet(false, true)) {
            if (this.callCounter.decrementAndGet() == 0L) {
                cleanable.clean()
            }
        }
    }

    @Synchronized
    override fun close() {
        this.destroy()
    }

    internal inline fun <R> callWithPointer(block: (ptr: Pointer) -> R): R {
        do {
            val c = this.callCounter.get()
            if (c == 0L) {
                throw IllegalStateException("${this.javaClass.simpleName} object has already been destroyed")
            }
            if (c == Long.MAX_VALUE) {
                throw IllegalStateException("${this.javaClass.simpleName} call counter would overflow")
            }
        } while (! this.callCounter.compareAndSet(c, c + 1L))
        try {
            return block(this.uniffiClonePointer())
        } finally {
            // This decrement always matches the increment we performed above.
            if (this.callCounter.decrementAndGet() == 0L) {
                cleanable.clean()
            }
        }
    }

    private class UniffiCleanAction(private val pointer: Pointer?) : Runnable {
        override fun run() {
            pointer?.let { ptr ->
                uniffiRustCall { status ->
                    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_free_tabunganapp(ptr, status)
                }
            }
        }
    }

    fun uniffiClonePointer(): Pointer {
        return uniffiRustCall() { status ->
            UniffiLib.INSTANCE.uniffi_tabungan_core_fn_clone_tabunganapp(pointer!!, status)
        }
    }

    
    @Throws(AppException::class)override fun `addBill`(`name`: kotlin.String, `amount`: kotlin.Long, `dueDate`: kotlin.Long, `isRecurring`: kotlin.Boolean, `categoryId`: kotlin.Long?, `defaultWalletId`: kotlin.Long?, `note`: kotlin.String?): kotlin.Long {
            return FfiConverterLong.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_add_bill(
        it, FfiConverterString.lower(`name`),FfiConverterLong.lower(`amount`),FfiConverterLong.lower(`dueDate`),FfiConverterBoolean.lower(`isRecurring`),FfiConverterOptionalLong.lower(`categoryId`),FfiConverterOptionalLong.lower(`defaultWalletId`),FfiConverterOptionalString.lower(`note`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `addCategory`(`name`: kotlin.String, `kind`: kotlin.String): kotlin.Long {
            return FfiConverterLong.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_add_category(
        it, FfiConverterString.lower(`name`),FfiConverterString.lower(`kind`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `addTransaction`(`kind`: kotlin.String, `amount`: kotlin.Long, `adminFee`: kotlin.Long, `walletId`: kotlin.Long, `toWalletId`: kotlin.Long?, `categoryId`: kotlin.Long?, `note`: kotlin.String?, `transactionDate`: kotlin.Long, `createdAt`: kotlin.Long): kotlin.Long {
            return FfiConverterLong.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_add_transaction(
        it, FfiConverterString.lower(`kind`),FfiConverterLong.lower(`amount`),FfiConverterLong.lower(`adminFee`),FfiConverterLong.lower(`walletId`),FfiConverterOptionalLong.lower(`toWalletId`),FfiConverterOptionalLong.lower(`categoryId`),FfiConverterOptionalString.lower(`note`),FfiConverterLong.lower(`transactionDate`),FfiConverterLong.lower(`createdAt`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `addWallet`(`name`: kotlin.String, `walletType`: kotlin.String, `initialBalance`: kotlin.Long): kotlin.Long {
            return FfiConverterLong.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_add_wallet(
        it, FfiConverterString.lower(`name`),FfiConverterString.lower(`walletType`),FfiConverterLong.lower(`initialBalance`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `archiveCategory`(`id`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_archive_category(
        it, FfiConverterLong.lower(`id`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `archiveWallet`(`id`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_archive_wallet(
        it, FfiConverterLong.lower(`id`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `deleteBill`(`id`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_delete_bill(
        it, FfiConverterLong.lower(`id`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `deleteCategory`(`id`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_delete_category(
        it, FfiConverterLong.lower(`id`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `deleteTransaction`(`id`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_delete_transaction(
        it, FfiConverterLong.lower(`id`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `deleteWallet`(`id`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_delete_wallet(
        it, FfiConverterLong.lower(`id`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `getBills`(`status`: kotlin.String): List<Bill> {
            return FfiConverterSequenceTypeBill.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_get_bills(
        it, FfiConverterString.lower(`status`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `getCategories`(`kind`: kotlin.String, `includeArchived`: kotlin.Boolean): List<Category> {
            return FfiConverterSequenceTypeCategory.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_get_categories(
        it, FfiConverterString.lower(`kind`),FfiConverterBoolean.lower(`includeArchived`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `getTransactions`(`limit`: kotlin.Long): List<Transaction> {
            return FfiConverterSequenceTypeTransaction.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_get_transactions(
        it, FfiConverterLong.lower(`limit`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `getWalletBalance`(`walletId`: kotlin.Long): kotlin.Long {
            return FfiConverterLong.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_get_wallet_balance(
        it, FfiConverterLong.lower(`walletId`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `getWallets`(`includeArchived`: kotlin.Boolean): List<Wallet> {
            return FfiConverterSequenceTypeWallet.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_get_wallets(
        it, FfiConverterBoolean.lower(`includeArchived`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `payBill`(`billId`: kotlin.Long, `walletId`: kotlin.Long, `paidAt`: kotlin.Long, `nextDueDate`: kotlin.Long?): kotlin.Long? {
            return FfiConverterOptionalLong.lift(
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_pay_bill(
        it, FfiConverterLong.lower(`billId`),FfiConverterLong.lower(`walletId`),FfiConverterLong.lower(`paidAt`),FfiConverterOptionalLong.lower(`nextDueDate`),_status)
}
    }
    )
    }
    

    
    @Throws(AppException::class)override fun `unarchiveCategory`(`id`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_unarchive_category(
        it, FfiConverterLong.lower(`id`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `unarchiveWallet`(`id`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_unarchive_wallet(
        it, FfiConverterLong.lower(`id`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `updateBill`(`id`: kotlin.Long, `name`: kotlin.String, `amount`: kotlin.Long, `dueDate`: kotlin.Long, `isRecurring`: kotlin.Boolean, `defaultWalletId`: kotlin.Long?, `note`: kotlin.String?)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_update_bill(
        it, FfiConverterLong.lower(`id`),FfiConverterString.lower(`name`),FfiConverterLong.lower(`amount`),FfiConverterLong.lower(`dueDate`),FfiConverterBoolean.lower(`isRecurring`),FfiConverterOptionalLong.lower(`defaultWalletId`),FfiConverterOptionalString.lower(`note`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `updateCategoryName`(`id`: kotlin.Long, `name`: kotlin.String)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_update_category_name(
        it, FfiConverterLong.lower(`id`),FfiConverterString.lower(`name`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `updateTransaction`(`id`: kotlin.Long, `kind`: kotlin.String, `amount`: kotlin.Long, `adminFee`: kotlin.Long, `walletId`: kotlin.Long, `toWalletId`: kotlin.Long?, `categoryId`: kotlin.Long?, `note`: kotlin.String?, `transactionDate`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_update_transaction(
        it, FfiConverterLong.lower(`id`),FfiConverterString.lower(`kind`),FfiConverterLong.lower(`amount`),FfiConverterLong.lower(`adminFee`),FfiConverterLong.lower(`walletId`),FfiConverterOptionalLong.lower(`toWalletId`),FfiConverterOptionalLong.lower(`categoryId`),FfiConverterOptionalString.lower(`note`),FfiConverterLong.lower(`transactionDate`),_status)
}
    }
    
    

    
    @Throws(AppException::class)override fun `updateWallet`(`id`: kotlin.Long, `name`: kotlin.String, `walletType`: kotlin.String, `initialBalance`: kotlin.Long)
        = 
    callWithPointer {
    uniffiRustCallWithError(AppException) { _status ->
    UniffiLib.INSTANCE.uniffi_tabungan_core_fn_method_tabunganapp_update_wallet(
        it, FfiConverterLong.lower(`id`),FfiConverterString.lower(`name`),FfiConverterString.lower(`walletType`),FfiConverterLong.lower(`initialBalance`),_status)
}
    }
    
    

    

    
    
    companion object
    
}

public object FfiConverterTypeTabunganApp: FfiConverter<TabunganApp, Pointer> {

    override fun lower(value: TabunganApp): Pointer {
        return value.uniffiClonePointer()
    }

    override fun lift(value: Pointer): TabunganApp {
        return TabunganApp(value)
    }

    override fun read(buf: ByteBuffer): TabunganApp {
        return lift(Pointer(buf.getLong()))
    }

    override fun allocationSize(value: TabunganApp) = 8UL

    override fun write(value: TabunganApp, buf: ByteBuffer) {
        buf.putLong(Pointer.nativeValue(lower(value)))
    }
}



data class Bill (
    var `id`: kotlin.Long, 
    var `name`: kotlin.String, 
    var `amount`: kotlin.Long, 
    var `dueDate`: kotlin.Long, 
    var `isRecurring`: kotlin.Boolean, 
    var `categoryId`: kotlin.Long?, 
    var `defaultWalletId`: kotlin.Long?, 
    var `status`: kotlin.String, 
    var `transactionId`: kotlin.Long?, 
    var `note`: kotlin.String?
) {
    
    companion object
}

/**
 * @suppress
 */
public object FfiConverterTypeBill: FfiConverterRustBuffer<Bill> {
    override fun read(buf: ByteBuffer): Bill {
        return Bill(
            FfiConverterLong.read(buf),
            FfiConverterString.read(buf),
            FfiConverterLong.read(buf),
            FfiConverterLong.read(buf),
            FfiConverterBoolean.read(buf),
            FfiConverterOptionalLong.read(buf),
            FfiConverterOptionalLong.read(buf),
            FfiConverterString.read(buf),
            FfiConverterOptionalLong.read(buf),
            FfiConverterOptionalString.read(buf),
        )
    }

    override fun allocationSize(value: Bill) = (
            FfiConverterLong.allocationSize(value.`id`) +
            FfiConverterString.allocationSize(value.`name`) +
            FfiConverterLong.allocationSize(value.`amount`) +
            FfiConverterLong.allocationSize(value.`dueDate`) +
            FfiConverterBoolean.allocationSize(value.`isRecurring`) +
            FfiConverterOptionalLong.allocationSize(value.`categoryId`) +
            FfiConverterOptionalLong.allocationSize(value.`defaultWalletId`) +
            FfiConverterString.allocationSize(value.`status`) +
            FfiConverterOptionalLong.allocationSize(value.`transactionId`) +
            FfiConverterOptionalString.allocationSize(value.`note`)
    )

    override fun write(value: Bill, buf: ByteBuffer) {
            FfiConverterLong.write(value.`id`, buf)
            FfiConverterString.write(value.`name`, buf)
            FfiConverterLong.write(value.`amount`, buf)
            FfiConverterLong.write(value.`dueDate`, buf)
            FfiConverterBoolean.write(value.`isRecurring`, buf)
            FfiConverterOptionalLong.write(value.`categoryId`, buf)
            FfiConverterOptionalLong.write(value.`defaultWalletId`, buf)
            FfiConverterString.write(value.`status`, buf)
            FfiConverterOptionalLong.write(value.`transactionId`, buf)
            FfiConverterOptionalString.write(value.`note`, buf)
    }
}



data class Category (
    var `id`: kotlin.Long, 
    var `name`: kotlin.String, 
    var `kind`: kotlin.String, 
    var `isArchived`: kotlin.Boolean
) {
    
    companion object
}

/**
 * @suppress
 */
public object FfiConverterTypeCategory: FfiConverterRustBuffer<Category> {
    override fun read(buf: ByteBuffer): Category {
        return Category(
            FfiConverterLong.read(buf),
            FfiConverterString.read(buf),
            FfiConverterString.read(buf),
            FfiConverterBoolean.read(buf),
        )
    }

    override fun allocationSize(value: Category) = (
            FfiConverterLong.allocationSize(value.`id`) +
            FfiConverterString.allocationSize(value.`name`) +
            FfiConverterString.allocationSize(value.`kind`) +
            FfiConverterBoolean.allocationSize(value.`isArchived`)
    )

    override fun write(value: Category, buf: ByteBuffer) {
            FfiConverterLong.write(value.`id`, buf)
            FfiConverterString.write(value.`name`, buf)
            FfiConverterString.write(value.`kind`, buf)
            FfiConverterBoolean.write(value.`isArchived`, buf)
    }
}



data class Transaction (
    var `id`: kotlin.Long, 
    var `kind`: kotlin.String, 
    var `amount`: kotlin.Long, 
    var `adminFee`: kotlin.Long, 
    var `walletId`: kotlin.Long, 
    var `toWalletId`: kotlin.Long?, 
    var `categoryId`: kotlin.Long?, 
    var `note`: kotlin.String?, 
    var `transactionDate`: kotlin.Long, 
    var `createdAt`: kotlin.Long
) {
    
    companion object
}

/**
 * @suppress
 */
public object FfiConverterTypeTransaction: FfiConverterRustBuffer<Transaction> {
    override fun read(buf: ByteBuffer): Transaction {
        return Transaction(
            FfiConverterLong.read(buf),
            FfiConverterString.read(buf),
            FfiConverterLong.read(buf),
            FfiConverterLong.read(buf),
            FfiConverterLong.read(buf),
            FfiConverterOptionalLong.read(buf),
            FfiConverterOptionalLong.read(buf),
            FfiConverterOptionalString.read(buf),
            FfiConverterLong.read(buf),
            FfiConverterLong.read(buf),
        )
    }

    override fun allocationSize(value: Transaction) = (
            FfiConverterLong.allocationSize(value.`id`) +
            FfiConverterString.allocationSize(value.`kind`) +
            FfiConverterLong.allocationSize(value.`amount`) +
            FfiConverterLong.allocationSize(value.`adminFee`) +
            FfiConverterLong.allocationSize(value.`walletId`) +
            FfiConverterOptionalLong.allocationSize(value.`toWalletId`) +
            FfiConverterOptionalLong.allocationSize(value.`categoryId`) +
            FfiConverterOptionalString.allocationSize(value.`note`) +
            FfiConverterLong.allocationSize(value.`transactionDate`) +
            FfiConverterLong.allocationSize(value.`createdAt`)
    )

    override fun write(value: Transaction, buf: ByteBuffer) {
            FfiConverterLong.write(value.`id`, buf)
            FfiConverterString.write(value.`kind`, buf)
            FfiConverterLong.write(value.`amount`, buf)
            FfiConverterLong.write(value.`adminFee`, buf)
            FfiConverterLong.write(value.`walletId`, buf)
            FfiConverterOptionalLong.write(value.`toWalletId`, buf)
            FfiConverterOptionalLong.write(value.`categoryId`, buf)
            FfiConverterOptionalString.write(value.`note`, buf)
            FfiConverterLong.write(value.`transactionDate`, buf)
            FfiConverterLong.write(value.`createdAt`, buf)
    }
}



data class Wallet (
    var `id`: kotlin.Long, 
    var `name`: kotlin.String, 
    var `walletType`: kotlin.String, 
    var `initialBalance`: kotlin.Long, 
    var `isArchived`: kotlin.Boolean
) {
    
    companion object
}

/**
 * @suppress
 */
public object FfiConverterTypeWallet: FfiConverterRustBuffer<Wallet> {
    override fun read(buf: ByteBuffer): Wallet {
        return Wallet(
            FfiConverterLong.read(buf),
            FfiConverterString.read(buf),
            FfiConverterString.read(buf),
            FfiConverterLong.read(buf),
            FfiConverterBoolean.read(buf),
        )
    }

    override fun allocationSize(value: Wallet) = (
            FfiConverterLong.allocationSize(value.`id`) +
            FfiConverterString.allocationSize(value.`name`) +
            FfiConverterString.allocationSize(value.`walletType`) +
            FfiConverterLong.allocationSize(value.`initialBalance`) +
            FfiConverterBoolean.allocationSize(value.`isArchived`)
    )

    override fun write(value: Wallet, buf: ByteBuffer) {
            FfiConverterLong.write(value.`id`, buf)
            FfiConverterString.write(value.`name`, buf)
            FfiConverterString.write(value.`walletType`, buf)
            FfiConverterLong.write(value.`initialBalance`, buf)
            FfiConverterBoolean.write(value.`isArchived`, buf)
    }
}





sealed class AppException: kotlin.Exception() {
    
    class Database(
        
        val `msg`: kotlin.String
        ) : AppException() {
        override val message
            get() = "msg=${ `msg` }"
    }
    

    companion object ErrorHandler : UniffiRustCallStatusErrorHandler<AppException> {
        override fun lift(error_buf: RustBuffer.ByValue): AppException = FfiConverterTypeAppError.lift(error_buf)
    }

    
}

/**
 * @suppress
 */
public object FfiConverterTypeAppError : FfiConverterRustBuffer<AppException> {
    override fun read(buf: ByteBuffer): AppException {
        

        return when(buf.getInt()) {
            1 -> AppException.Database(
                FfiConverterString.read(buf),
                )
            else -> throw RuntimeException("invalid error enum value, something is very wrong!!")
        }
    }

    override fun allocationSize(value: AppException): ULong {
        return when(value) {
            is AppException.Database -> (
                4UL
                + FfiConverterString.allocationSize(value.`msg`)
            )
        }
    }

    override fun write(value: AppException, buf: ByteBuffer) {
        when(value) {
            is AppException.Database -> {
                buf.putInt(1)
                FfiConverterString.write(value.`msg`, buf)
                Unit
            }
        }.let { /* this makes the `when` an expression, which ensures it is exhaustive */ }
    }

}




/**
 * @suppress
 */
public object FfiConverterOptionalLong: FfiConverterRustBuffer<kotlin.Long?> {
    override fun read(buf: ByteBuffer): kotlin.Long? {
        if (buf.get().toInt() == 0) {
            return null
        }
        return FfiConverterLong.read(buf)
    }

    override fun allocationSize(value: kotlin.Long?): ULong {
        if (value == null) {
            return 1UL
        } else {
            return 1UL + FfiConverterLong.allocationSize(value)
        }
    }

    override fun write(value: kotlin.Long?, buf: ByteBuffer) {
        if (value == null) {
            buf.put(0)
        } else {
            buf.put(1)
            FfiConverterLong.write(value, buf)
        }
    }
}




/**
 * @suppress
 */
public object FfiConverterOptionalString: FfiConverterRustBuffer<kotlin.String?> {
    override fun read(buf: ByteBuffer): kotlin.String? {
        if (buf.get().toInt() == 0) {
            return null
        }
        return FfiConverterString.read(buf)
    }

    override fun allocationSize(value: kotlin.String?): ULong {
        if (value == null) {
            return 1UL
        } else {
            return 1UL + FfiConverterString.allocationSize(value)
        }
    }

    override fun write(value: kotlin.String?, buf: ByteBuffer) {
        if (value == null) {
            buf.put(0)
        } else {
            buf.put(1)
            FfiConverterString.write(value, buf)
        }
    }
}




/**
 * @suppress
 */
public object FfiConverterSequenceTypeBill: FfiConverterRustBuffer<List<Bill>> {
    override fun read(buf: ByteBuffer): List<Bill> {
        val len = buf.getInt()
        return List<Bill>(len) {
            FfiConverterTypeBill.read(buf)
        }
    }

    override fun allocationSize(value: List<Bill>): ULong {
        val sizeForLength = 4UL
        val sizeForItems = value.map { FfiConverterTypeBill.allocationSize(it) }.sum()
        return sizeForLength + sizeForItems
    }

    override fun write(value: List<Bill>, buf: ByteBuffer) {
        buf.putInt(value.size)
        value.iterator().forEach {
            FfiConverterTypeBill.write(it, buf)
        }
    }
}




/**
 * @suppress
 */
public object FfiConverterSequenceTypeCategory: FfiConverterRustBuffer<List<Category>> {
    override fun read(buf: ByteBuffer): List<Category> {
        val len = buf.getInt()
        return List<Category>(len) {
            FfiConverterTypeCategory.read(buf)
        }
    }

    override fun allocationSize(value: List<Category>): ULong {
        val sizeForLength = 4UL
        val sizeForItems = value.map { FfiConverterTypeCategory.allocationSize(it) }.sum()
        return sizeForLength + sizeForItems
    }

    override fun write(value: List<Category>, buf: ByteBuffer) {
        buf.putInt(value.size)
        value.iterator().forEach {
            FfiConverterTypeCategory.write(it, buf)
        }
    }
}




/**
 * @suppress
 */
public object FfiConverterSequenceTypeTransaction: FfiConverterRustBuffer<List<Transaction>> {
    override fun read(buf: ByteBuffer): List<Transaction> {
        val len = buf.getInt()
        return List<Transaction>(len) {
            FfiConverterTypeTransaction.read(buf)
        }
    }

    override fun allocationSize(value: List<Transaction>): ULong {
        val sizeForLength = 4UL
        val sizeForItems = value.map { FfiConverterTypeTransaction.allocationSize(it) }.sum()
        return sizeForLength + sizeForItems
    }

    override fun write(value: List<Transaction>, buf: ByteBuffer) {
        buf.putInt(value.size)
        value.iterator().forEach {
            FfiConverterTypeTransaction.write(it, buf)
        }
    }
}




/**
 * @suppress
 */
public object FfiConverterSequenceTypeWallet: FfiConverterRustBuffer<List<Wallet>> {
    override fun read(buf: ByteBuffer): List<Wallet> {
        val len = buf.getInt()
        return List<Wallet>(len) {
            FfiConverterTypeWallet.read(buf)
        }
    }

    override fun allocationSize(value: List<Wallet>): ULong {
        val sizeForLength = 4UL
        val sizeForItems = value.map { FfiConverterTypeWallet.allocationSize(it) }.sum()
        return sizeForLength + sizeForItems
    }

    override fun write(value: List<Wallet>, buf: ByteBuffer) {
        buf.putInt(value.size)
        value.iterator().forEach {
            FfiConverterTypeWallet.write(it, buf)
        }
    }
}

