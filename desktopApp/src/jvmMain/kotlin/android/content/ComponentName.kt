package android.content

open class ComponentName(private val packageName: String = "", private val className: String = "") {
    constructor(context: Context?, cls: Class<*>?) : this(
        context?.packageName ?: "",
        cls?.name ?: "",
    )

    fun getPackageName(): String = packageName
    fun getClassName(): String = className
    override fun toString(): String = "$packageName/$className"
}

open class Intent {
    private var action: String? = null
    private var data: android.net.Uri? = null
    private var packageName: String? = null
    private var component: ComponentName? = null
    private val extras = LinkedHashMap<String, Any?>()

    constructor()
    constructor(action: String?) { this.action = action }
    constructor(action: String?, uri: android.net.Uri?) {
        this.action = action
        this.data = uri
    }

    fun getAction(): String? = action
    fun setAction(action: String?) { this.action = action }
    fun getData(): android.net.Uri? = data
    fun setData(uri: android.net.Uri?) { this.data = uri }
    fun setPackage(packageName: String?) { this.packageName = packageName }
    fun getPackage(): String? = packageName
    fun setComponent(component: ComponentName?) { this.component = component }
    fun getComponent(): ComponentName? = component
    fun addFlags(flags: Int): Intent = this
    fun setFlags(flags: Int): Intent = this
    fun putExtra(name: String, value: String?): Intent { extras[name] = value; return this }
    fun putExtra(name: String, value: Boolean): Intent { extras[name] = value; return this }
    fun putExtra(name: String, value: Int): Intent { extras[name] = value; return this }
    fun putExtra(name: String, value: Long): Intent { extras[name] = value; return this }
    fun getStringExtra(name: String): String? = extras[name] as? String
    fun getBooleanExtra(name: String, defaultValue: Boolean): Boolean =
        (extras[name] as? Boolean) ?: defaultValue
    fun getIntExtra(name: String, defaultValue: Int): Int =
        (extras[name] as? Int) ?: defaultValue

    companion object {
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
        const val FLAG_ACTIVITY_CLEAR_TOP = 0x04000000
    }
}
