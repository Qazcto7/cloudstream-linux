package android.os

interface IBinder {
    fun isBinderAlive(): Boolean = false
    fun pingBinder(): Boolean = false
    fun getInterfaceDescriptor(): String? = null
}

interface IInterface {
    fun asBinder(): IBinder? = null
}

open class Binder : IBinder {
    private var owner: IInterface? = null
    private var descriptor: String? = null

    fun attachInterface(owner: IInterface?, descriptor: String?) {
        this.owner = owner
        this.descriptor = descriptor
    }

    fun queryLocalInterface(descriptor: String?): IInterface? =
        if (this.descriptor == descriptor) owner else null

    override fun getInterfaceDescriptor(): String? = descriptor
}
