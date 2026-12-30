package com.example

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import com.example.vehicle.LogicRepository

/**
 * Minimal fake for the verified Logic source read/write protocol used by source-transition tests.
 * It deliberately reads the repository state so test-driven onSourceChanged events stay reflected
 * in the Binder read-back just as they do on the real head unit.
 */
internal fun installFakeLogicSourceBinder(repository: LogicRepository) {
    val fake = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            return when (code) {
                LogicRepository.TX_SET_CMD -> {
                    data.enforceInterface(LogicRepository.INTERFACE_DESCRIPTOR)
                    val command = data.readString().orEmpty()
                    val value = data.readString().orEmpty()
                    data.readString()
                    if (command == "setSourceId") {
                        val previous = repository.state.value.sourceId
                        repository.handleEvent("onSourceChanged", value, previous.toString())
                    }
                    reply?.writeNoException()
                    true
                }
                LogicRepository.TX_GET_VALUE -> {
                    data.enforceInterface(LogicRepository.INTERFACE_DESCRIPTOR)
                    val key = data.readString().orEmpty()
                    data.readString()
                    val state = repository.state.value
                    val value = when (key) {
                        "getSourceId" -> state.sourceId.toString()
                        "getThirdSourceId" -> state.thirdSourceId.toString()
                        "getFocusState" -> state.focusState.toString()
                        else -> ""
                    }
                    reply?.writeNoException()
                    reply?.writeString(value)
                    true
                }
                else -> super.onTransact(code, data, reply, flags)
            }
        }
    }
    val field = LogicRepository::class.java.getDeclaredField("logicBinder").apply { isAccessible = true }
    field.set(repository, fake)
}
