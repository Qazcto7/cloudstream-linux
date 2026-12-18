package android.util

open class Property<T, V> @JvmOverloads constructor(
    private val propertyName: String = "",
    private val propertyType: Class<V>? = null,
) {
    open fun get(instance: T): V? = null

    open fun set(instance: T, value: V?) = Unit

    open fun getName(): String = propertyName

    open fun getType(): Class<V>? = propertyType

    open fun isReadOnly(): Boolean = false

    companion object {
        @JvmStatic
        fun <T, V> of(type: Class<T>, valueType: Class<V>, name: String): Property<T, V> =
            Property(name, valueType)
    }
}
